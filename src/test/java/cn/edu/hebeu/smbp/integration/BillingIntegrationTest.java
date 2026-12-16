package cn.edu.hebeu.smbp.integration;

import cn.edu.hebeu.smbp.event.PaymentCompletedEvent;
import cn.edu.hebeu.smbp.mapper.RegistrationMapper;
import cn.edu.hebeu.smbp.service.impl.m3.RegistrationTimeoutService;
import cn.edu.hebeu.smbp.task.PrescriptionExpireTask;
import cn.edu.hebeu.smbp.task.RegistrationTimeoutTask;
import com.alibaba.excel.EasyExcel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"smbp.scheduling.enabled=false", "spring.data.redis.database=15",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=6379"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@EnabledIfSystemProperty(named = "smbp.it.enabled", matches = "true")
@ExtendWith(OutputCaptureExtension.class)
class BillingIntegrationTest extends HospitalFixture {
    @Autowired RegistrationMapper registrations;
    @Autowired RegistrationTimeoutService timeouts;
    @Autowired PrescriptionExpireTask expiry;
    @Autowired ApplicationEventPublisher events;

    @Test
    void passwordAndCache() throws Exception {
        call(null, "/admin/employees", null, 1002);
        getData(admin, "/admin/employees");
        String key = "smbp:auth:user:" + sql("select user_id from sys_user where username='admin'");
        assertThat(redis.getExpire(key)).isPositive();
        postData(admin, "PUT /auth/password", Map.of("oldPassword", "admin123", "newPassword", PASSWORD));
        assertThat(redis.hasKey(key)).isFalse();
        var changed = login("admin", PASSWORD);
        getData(changed.required("token").asText(), "/admin/employees");
        assertThat(redis.getExpire(key)).isPositive();
    }

    @Test
    void dictionaryAndSchedules() throws Exception {
        String key = "smbp:base:depts";
        assertThat(getData(admin, "/departments").size()).isEqualTo(5);
        assertThat(redis.getExpire(key)).isPositive();
        clinic();
        assertThat(redis.hasKey(key)).isFalse();
        assertThat(getData(patient, "/departments").toString()).contains("测试门诊");
        assertThat(redis.getExpire(key)).isPositive();
        var notice = Map.of("title", "门诊通知", "content", "测试公告");
        long id = postData(admin, "/admin/notices", notice).asLong();
        call(admin, "/admin/notices", notice, 1005);
        assertThat(redis.keys("smbp:lock:notice-create:*")).hasSize(1);
        assertThat(sql("select count(*) from notice")).isOne();
        postData(admin, "PUT /admin/notices/" + id + "/status", Map.of("status", 1));
        assertThat(getData(patient, "/notices").toString()).contains("测试公告");
        long schedule = slot(doc, 1, 1);
        String path = "/schedules/available?doctorId=" + doc;
        assertThat(getData(patient, path).get(0).required("remainingSlots").asInt()).isOne();
        postData(admin, "PUT /admin/schedules/" + schedule, Map.of("totalSlots", 3));
        assertThat(getData(patient, path).get(0).required("remainingSlots").asInt()).isEqualTo(3);
    }

    private long reg, recordId, exam, rx;
    private List<Map<String, Object>> drugs;

    private Map<String, Object> drug(String code) {
        var form = new java.util.HashMap<String, Object>();
        form.putAll(Map.of("drugCode", code, "drugName", "测试药品" + code, "category", "测试",
                "spec", "一盒", "unit", "盒", "supplierName", "测试供应商", "purchasePrice", 100,
                "retailPrice", 250, "minStock", 1, "maxStock", 100));
        form.putAll(Map.of("expiryDate", today.plusYears(1), "isReimbursable", 1,
                "reimburseRatio", "0.80", "status", 1, "stockQty", 20));
        return form;
    }

    private void visit() throws Exception {
        clinic();
        pharmacist = staff("pharmacy", "PHARMACIST");
        fund();
        long item = postData(admin, "/admin/medical-items", Map.of("itemCode", "ITM", "itemName", "测试检查",
                "category", 2, "deptId", dept, "unitPrice", 1000, "isReimbursable", 1,
                "reimburseRatio", "0.80", "status", 1)).asLong();
        call(admin, "/medicines", drug("DENIED"), 1003);
        long a = postData(pharmacist, "/medicines", drug("A")).asLong();
        long b = postData(pharmacist, "/medicines", drug("B")).asLong();
        drugs = List.of(Map.of("drugId", b, "quantity", 2, "dosageUsage", "测试乙"),
                Map.of("drugId", a, "quantity", 2, "dosageUsage", "测试甲"));
        reg = book(patient, slot(doc, 1, 2));
        long target = slot(doc, 2, 2);
        postData(patient, move(reg), Map.of("targetScheduleId", target));
        assertThat(sql("select schedule_id from registration")).isEqualTo(target);
        pay(1, reg);
        assertThat(sql("select count(*) from insurance_audit_alert")).isZero();
        String path = "/visits/" + reg;
        recordId = postData(doctor, path + "/start", Map.of()).required("recordId").asLong();
        postData(doctor, path + "/record", Map.of("chiefComplaint", "测试主诉", "diagnosis", "测试诊断",
                "treatmentPlan", "测试方案"));
        exam = postData(doctor, "/exam-orders", Map.of("recordId", recordId, "items",
                List.of(Map.of("itemId", item, "quantity", 1)))).get(0).required("examId").asLong();
        rx = postData(doctor, "/prescriptions", Map.of("recordId", recordId, "items", drugs)).required("rxId").asLong();
        postData(doctor, path + "/finish", Map.of());
        assertThat(sql("select is_locked from medical_record where diagnosis='测试诊断'")).isOne();
        assertThat(sql("select status from registration")).isEqualTo(2);
        assertThat(sql("select count(*) from medicine_stock_log where change_type=2 and change_qty=-2")).isEqualTo(2);
        stock(18);
    }

    private void stock(int expected) {
        assertThat(sql("select count(*) from medicine where stock_qty=?", expected)).isEqualTo(2);
    }

    private void review(long payId, int decision) throws Exception {
        long alert = sql("select alert_id from insurance_audit_alert where pay_id=? and risk_type=3", payId);
        String path = "/audit/alerts/" + alert;
        var detail = getData(admin, path).required("consult");
        assertThat(detail.required("maskedPatientName").asText()).isEqualTo("测*明");
        if (decision == 1) {
            assertThat(detail.required("examItemName").asText()).isEqualTo("测试检查");
            assertThat(detail.required("examResultContent").asText()).isEqualTo("测试结果");
            call(admin, path + "/review", Map.of("auditStatus", decision, "auditRemark", "  "), 2006);
            assertThat(sql("select audit_status from insurance_audit_alert where alert_id=?", alert)).isZero();
            // 等待真实防重窗口结束后再提交有效备注。
            var locks = redis.keys("smbp:lock:audit_review:*");
            assertThat(locks).hasSize(1);
            String lock = locks.iterator().next();
            long ttl = redis.getExpire(lock, TimeUnit.MILLISECONDS);
            assertThat(ttl).isBetween(1L, 5000L);
            Thread.sleep(ttl + 50);
            assertThat(redis.hasKey(lock)).isFalse();
        } else {
            assertThat(detail.required("rxItems").size()).isEqualTo(2);
        }
        postData(admin, path + "/review", Map.of("auditStatus", decision, "auditRemark", "已核对"));
        assertThat(sql("""
                select count(*) from insurance_audit_alert where alert_id=? and auditor_id=?
                and audited_at is not null and audit_status=? and audit_remark='已核对'
                """, alert, adminId, decision)).isOne();
    }

    @Test
    void outpatientAndAudit(CapturedOutput output) throws Exception {
        visit();
        long examPay = pay(3, exam);
        long rxPay = pay(2, rx);
        assertThat(sql("select balance from medical_card")).isEqualTo(1780);
        postData(doctor, "PUT /exam-orders/" + exam + "/result", Map.of("resultContent", "测试结果"));
        assertThat(sql("select status from exam_order")).isEqualTo(2);
        postData(pharmacist, "/pharmacy/" + rx + "/dispense", Map.of());
        assertThat(sql("select status from prescription")).isEqualTo(2);
        stock(18);
        review(examPay, 1);
        review(rxPay, 2);
        assertThat(output.getAll()).doesNotContain("测小明", "13987654321", "130100199901011231", PASSWORD);
    }

    @Test
    void reportsAndExcel() throws Exception {
        visit();
        pay(3, exam);
        pay(2, rx);
        String range = "?startDate=" + today + "&endDate=" + today;
        var board = getData(admin, "/reports/dashboard" + range);
        assertThat(board.required("summary").required("netIncome").decimalValue()).isEqualByComparingTo("2020");
        var rowForDept = java.util.stream.StreamSupport.stream(board.required("departments").spliterator(), false)
                .filter(n -> n.required("deptId").asLong() == dept).findFirst().orElseThrow();
        assertThat(rowForDept.required("visits").asInt()).isOne();
        var forecast = getData(admin, "/reports/forecast").required("forecast");
        assertThat(forecast.size()).isEqualTo(7);
        for (int i = 0; i < 7; i++) {
            assertThat(forecast.get(i).required("date").asText()).isEqualTo(today.plusDays(i + 1).toString());
        }
        assertThat(forecast.get(0).required("netIncome").decimalValue()).isEqualByComparingTo("1154.29");
        assertThat(forecast.get(6).required("netIncome").decimalValue()).isEqualByComparingTo("2452.86");
        call(admin, "/reports/admin-export?startDate=" + today.minusDays(90) + "&endDate=" + today, null, 2007);
        var bytes = request(admin, "/reports/admin-export" + range, null).getContentAsByteArray();
        List<Map<Integer, String>> rows = EasyExcel.read(new ByteArrayInputStream(bytes)).sheet().doReadSync();
        assertThat(rows).hasSize(3);
        for (var row : rows) {
            assertThat(row).containsEntry(9, "测*明").containsEntry(10, "139****4321")
                    .containsEntry(11, "130***********1231");
            assertThat(row.toString()).doesNotContain("测小明", "13987654321", "130100199901011231");
        }
    }

    private long deadlocks() {
        return sql("select count from information_schema.innodb_metrics where name='lock_deadlocks' and status='enabled'");
    }

    @SafeVarargs
    private final List<Integer> race(Callable<Integer>... tasks) throws Exception {
        long before = deadlocks();
        var pool = Executors.newFixedThreadPool(tasks.length);
        var gate = new CyclicBarrier(tasks.length);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (var task : tasks) {
                futures.add(pool.submit(() -> {
                    gate.await(10, TimeUnit.SECONDS);
                    return task.call();
                }));
            }
            List<Integer> codes = new ArrayList<>();
            for (var future : futures) codes.add(future.get(60, TimeUnit.SECONDS));
            long delta = deadlocks() - before;
            System.out.println("race " + codes + " deadlocks=" + delta);
            assertThat(delta).isZero();
            return codes;
        } finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        }
    }

    private Callable<Integer> booking(String token, long schedule) {
        return () -> code(token, "/registrations/online", Map.of("scheduleId", schedule));
    }

    @Test
    void lastSlot() throws Exception {
        clinic();
        long s = slot(doc, 1, 1);
        assertThat(race(booking(patient, s), booking(register(2), s), booking(register(3), s),
                booking(register(4), s))).containsExactlyInAnyOrder(0, 2005, 2005, 2005);
        assertThat(sql("select remaining_slots from doctor_schedule")).isZero();
        assertThat(sql("select queue_no from registration")).isOne();
    }

    @Test
    void samePatientSameSlot() throws Exception {
        clinic();
        staff("doctor2", "DOCTOR");
        long second = sql("select emp_id from employee where emp_no='ITdoctor2'");
        assertThat(race(booking(patient, slot(doc, 1, 2)), booking(patient, slot(second, 1, 2))))
                .containsExactlyInAnyOrder(0, 2003);
        assertThat(sql("select count(*) from registration")).isOne();
        assertThat(sql("select sum(remaining_slots) from doctor_schedule")).isEqualTo(3);
    }

    @Test
    void oneCard() throws Exception {
        clinic();
        String other = staff("cashier2", "CASHIER");
        var data = Map.of("patientId", pid);
        assertThat(race(() -> code(cashier, "/cards", data), () -> code(other, "/cards", data)))
                .containsExactlyInAnyOrder(0, 2003);
        assertThat(sql("select count(*) from medical_card where patient_id=? and status=1", pid)).isOne();
    }

    @Test
    void settleAndMove() throws Exception {
        clinic();
        fund();
        long id = book(patient, slot(doc, 1, 2));
        long target = slot(doc, 2, 2);
        assertThat(race(() -> code(patient, move(id), Map.of("targetScheduleId", target)),
                () -> code(cashier, "/billing/settle", bill(1, id)))).containsExactly(0, 0);
        assertThat(sql("""
                select count(*) from registration r join payment_order p using(reg_id)
                where r.status=1 and r.schedule_id=? and p.total_amount=r.reg_fee
                """, target)).isOne();
        assertThat(sql("select sum(remaining_slots) from doctor_schedule")).isEqualTo(3);
    }

    @Test
    void paidSwap() throws Exception {
        clinic();
        String other = register(2);
        long a = slot(doc, 1, 2), b = slot(doc, 2, 2);
        long first = book(patient, a), second = book(other, b);
        for (long id : List.of(first, second)) {
            postData(cashier, "/billing/settle", Map.of("bizType", 1, "bizId", id, "payMethod", 2));
        }
        db.update("update registration set pay_expire_at=now()-interval 1 minute");
        assertThat(race(() -> code(patient, move(first), Map.of("targetScheduleId", b)),
                () -> code(other, move(second), Map.of("targetScheduleId", a)))).containsExactly(0, 0);
        assertThat(sql("select count(*) from doctor_schedule where remaining_slots=1")).isEqualTo(2);
        assertThat(sql("select schedule_id from registration where reg_id=?", first)).isEqualTo(b);
        assertThat(sql("select schedule_id from registration where reg_id=?", second)).isEqualTo(a);
        assertThat(sql("select count(*) from registration where status=1")).isEqualTo(2);
    }

    @Test
    void dispenseOrRefund() throws Exception {
        visit();
        long pay = pay(2, rx);
        var codes = race(() -> code(pharmacist, "/pharmacy/" + rx + "/dispense", Map.of()),
                () -> code(cashier, "/billing/refund", refund(pay)));
        assertThat(codes).containsExactlyInAnyOrder(0, 2004);
        boolean dispensed = codes.get(0) == 0;
        assertThat(sql("select status from prescription")).isEqualTo(dispensed ? 2 : 4);
        assertThat(sql("select count(*) from refund_record")).isEqualTo(dispensed ? 0 : 1);
        assertThat(sql("select count(*) from medicine_stock_log where change_type=3")).isEqualTo(dispensed ? 0 : 2);
        assertThat(sql("select balance from medical_card")).isEqualTo(dispensed ? 1880 : 1980);
        stock(dispensed ? 18 : 20);
    }

    @Test
    void concurrentAudit(CapturedOutput output) throws Exception {
        visit();
        long pay = pay(2, rx);
        var event = new PaymentCompletedEvent(pay, pid, 2);
        assertThat(db.update("delete from insurance_audit_alert where pay_id=?", pay)).isOne();
        tx.executeWithoutResult(status -> {
            events.publishEvent(event);
            status.setRollbackOnly();
        });
        assertThat(sql("select count(*) from insurance_audit_alert")).isZero();
        Callable<Integer> publish = () -> {
            tx.executeWithoutResult(status -> events.publishEvent(event));
            return 0;
        };
        race(publish, publish, publish, publish);
        publish.call();
        assertThat(sql("select count(*) from insurance_audit_alert where pay_id=?", pay)).isOne();
        assertThat(output.getAll()).doesNotContain("医保审核失败");
    }

    @Test
    void timeoutCompensation() throws Exception {
        visit();
        long schedule = slot(doc, 3, 1);
        long id = book(patient, schedule);
        db.update("update registration set pay_expire_at=now()-interval 1 minute where reg_id=?", id);
        db.update("update prescription set expire_at=now()-interval 1 minute where rx_id=?", rx);
        var task = new RegistrationTimeoutTask(registrations, timeouts);
        for (int i = 0; i < 2; i++) {
            task.scan();
            expiry.recycle();
        }
        assertThat(sql("select status from registration where reg_id=?", id)).isEqualTo(4);
        assertThat(sql("select remaining_slots from doctor_schedule where schedule_id=?", schedule)).isOne();
        assertThat(sql("select status from prescription")).isEqualTo(4);
        assertThat(sql("""
                select count(*) from medicine_stock_log where rx_id=? and change_type=3
                and operator_id is null and change_qty=2
                """, rx)).isEqualTo(2);
        stock(20);
    }

    @Test
    void rejectRefundReissue() throws Exception {
        visit();
        long payment = pay(2, rx);
        assertThat(sql("select status from prescription")).isOne();
        postData(pharmacist, "/pharmacy/" + rx + "/reject", Map.of("reason", "请重开"));
        assertThat(sql("select status from prescription")).isEqualTo(3);
        stock(18);
        postData(cashier, "/billing/refund", refund(payment));
        assertThat(sql("select status from prescription")).isEqualTo(4);
        assertThat(sql("select count(*) from medicine_stock_log where change_type=3 and change_qty=2")).isEqualTo(2);
        stock(20);
        long next = postData(doctor, "/prescriptions/" + rx + "/reissue",
                Map.of("items", drugs)).required("rxId").asLong();
        assertThat(next).isNotEqualTo(rx);
        stock(18);
        pay(2, next);
        postData(pharmacist, "/pharmacy/" + next + "/dispense", Map.of());
        assertThat(sql("select status from prescription where rx_id=?", next)).isEqualTo(2);
        stock(18);
    }

    private void daily(String who, int offset, int paid, int refunded) throws Exception {
        var summary = getData(who, "/reports/cashier-daily?date=" + today.plusDays(offset)).required("summary");
        assertThat(summary.required("payCount").asInt()).isEqualTo(paid);
        assertThat(summary.required("refundCount").asInt()).isEqualTo(refunded);
        assertThat(summary.required("netIncome").decimalValue()).isEqualByComparingTo(
                Integer.toString((paid - refunded) * 20));
    }

    @Test
    void midnightRefund() throws Exception {
        clinic();
        fund();
        String other = staff("cashier2", "CASHIER");
        long id = book(patient, slot(doc, 1, 1));
        long pay = postData(cashier, "/billing/settle", bill(1, id)).required("payId").asLong();
        db.update("update payment_order set paid_at=curdate()-interval 1 second");
        assertThat(sql("select status from registration")).isOne();
        postData(patient, "/registrations/" + id + "/cancel", Map.of());
        assertThat(sql("select status from registration")).isEqualTo(3);
        assertThat(sql("select remaining_slots from doctor_schedule")).isOne();
        postData(other, "/billing/refund", refund(pay));
        db.update("update refund_record set refunded_at=curdate()");
        assertThat(sql("select status from registration")).isEqualTo(4);
        assertThat(sql("select balance from medical_card")).isEqualTo(2000);
        assertThat(sql("select count(*) from medical_card_txn where pay_id=? and card_id=? and txn_type=3 and amount=20",
                pay, card)).isOne();
        daily(cashier, -1, 1, 0);
        daily(cashier, 0, 0, 0);
        daily(other, -1, 0, 0);
        daily(other, 0, 0, 1);
    }

    @Test
    void patientScopeAndWindow(CapturedOutput output) throws Exception {
        clinic();
        fund();
        long second = postData(cashier, "/patients", Map.of("fullName", "窗小乙", "gender", 1,
                "phone", "13876541234", "idCard", "130100199901012345")).asLong();
        postData(cashier, "/patients/" + second + "/bind-account", Map.of("username", "window", "password", PASSWORD));
        var identity = login("window", PASSWORD);
        assertThat(identity.required("patientId").asLong()).isEqualTo(second);
        String other = identity.required("token").asText();
        var profile = getData(cashier, "/patients/" + pid);
        assertThat(profile.required("fullName").asText()).isEqualTo("测*明");
        assertThat(profile.required("phone").asText()).isEqualTo("139****4321");
        assertThat(profile.required("idCard").asText()).isEqualTo("130***********1231");
        call(other, "/billing/my?patientId=" + pid, null, 2002);
        call(other, "/billing/pending?patientId=" + pid, null, 2002);
        call(other, "/cards/" + card + "/loss", Map.of(), 1003);
        call(other, "/admin/employees", null, 1003);
        long paid = book(patient, slot(doc, 1, 1));
        pay(1, paid);
        long expired = book(patient, slot(doc, 2, 1));
        db.update("update registration set pay_expire_at=now()-interval 1 minute where reg_id=?", expired);
        long target = slot(doc, 3, 2);
        for (long id : List.of(paid, expired)) {
            call(other, move(id), Map.of("targetScheduleId", target), 2002);
            call(other, "/registrations/" + id + "/cancel", Map.of(), 2002);
            call(other, "/billing/preview", Map.of("bizType", 1, "bizId", id), 2002);
            call(other, "/billing/settle", bill(1, id), 2002);
        }
        call(other, "/billing/settle", bill(1, book(other, target)), 2002);
        assertThat(sql("select balance from medical_card")).isEqualTo(1980);
        assertThat(sql("select count(*) from payment_order")).isOne();
        assertThat(output.getAll()).doesNotContain("窗小乙", "13876541234", "130100199901012345",
                "测小明", "13987654321", "130100199901011231", PASSWORD);
    }

    @Test
    void refundBeforeDispense() throws Exception {
        visit();
        long pay = pay(2, rx);
        postData(cashier, "/billing/refund", refund(pay));
        call(pharmacist, "/pharmacy/" + rx + "/dispense", Map.of(), 2004);
        assertThat(sql("select status from prescription")).isEqualTo(4);
        assertThat(sql("select balance from medical_card")).isEqualTo(1980);
        assertThat(sql("select count(*) from medicine_stock_log where change_type=3 and rx_id=?", rx)).isEqualTo(2);
        stock(20);
    }

    @Test
    void parallelQueueNumbers() throws Exception {
        clinic();
        long s = slot(doc, 1, 4);
        assertThat(race(booking(patient, s), booking(register(2), s), booking(register(3), s),
                booking(register(4), s))).containsExactly(0, 0, 0, 0);
        assertThat(db.queryForList("select queue_no from registration order by queue_no", Integer.class))
                .containsExactly(1, 2, 3, 4);
        assertThat(sql("select remaining_slots from doctor_schedule")).isZero();
    }
}
