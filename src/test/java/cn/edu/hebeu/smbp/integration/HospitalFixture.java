package cn.edu.hebeu.smbp.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

abstract class HospitalFixture {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired StringRedisTemplate redis;
    @Autowired TransactionTemplate tx;

    static final String PASSWORD = "Test4567";
    final LocalDate today = LocalDate.now();
    String admin, doctor, cashier, patient, pharmacist;
    long dept, doc, pid, card, adminId;
    boolean local;

    @BeforeEach
    void prepare(TestInfo test) throws Exception {
        try (var c = db.getDataSource().getConnection()) {
            assertThat(c.getMetaData().getURL()).startsWith("jdbc:mysql://127.0.0.1:3306/smart_medical_billing?");
            assertThat(c.getCatalog()).isEqualTo("smart_medical_billing");
            System.out.println(test.getDisplayName() + " MySQL " + c.getMetaData().getDatabaseProductVersion());
        }
        try (var c = redis.getConnectionFactory().getConnection()) {
            assertThat(c.ping()).isEqualTo("PONG");
            System.out.println("Redis " + c.serverCommands().info("server").getProperty("redis_version"));
        }
        local = true;
        reset();
        var login = login("admin", "admin123");
        admin = login.required("token").asText();
        adminId = login.required("empId").asLong();
    }

    // 仅限独占本地测试库。按外键逆序清理，种子脚本与删除共享事务。
    @AfterEach
    void reset() {
        if (!local) return;
        tx.executeWithoutResult(status -> {
            for (String table : """
                    insurance_audit_alert refund_record medical_card_txn payment_order medicine_stock_log
                    prescription_item prescription medicine exam_order medical_record medical_item
                    registration doctor_schedule medical_card patient notice employee department sys_user sys_role
                    """.strip().split("\\s+")) {
                db.update("delete from " + table);
            }
            new ResourceDatabasePopulator(new ClassPathResource("db/init.sql")).execute(db.getDataSource());
        });
        redis.delete(redis.keys("smbp:*"));
        assertThat(redis.keys("smbp:*")).isEmpty();
    }

    long sql(String query, Object... args) {
        return db.queryForObject(query, Long.class, args);
    }

    MockHttpServletResponse request(String token, String path, Object body) throws Exception {
        String url = "/api/v1" + path.replaceFirst("^PUT ", "");
        var req = path.startsWith("PUT ") ? put(url) : body == null ? get(url) : post(url);
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType("application/json").content(json.writeValueAsBytes(body));
        return mvc.perform(req).andReturn().getResponse();
    }

    JsonNode call(String token, String path, Object body, int expected) throws Exception {
        var response = request(token, path, body);
        var result = json.readTree(response.getContentAsByteArray());
        assertThat(result.required("code").isIntegralNumber()).isTrue();
        assertThat(result.required("code").intValue()).as("%s HTTP %d %s", path,
                response.getStatus(), result.path("message")).isEqualTo(expected);
        return result.path("data");
    }

    JsonNode getData(String token, String path) throws Exception {
        return call(token, path, null, 0);
    }

    JsonNode postData(String token, String path, Object body) throws Exception {
        return call(token, path, body, 0);
    }

    int code(String token, String path, Object body) throws Exception {
        return json.readTree(request(token, path, body).getContentAsByteArray()).required("code").intValue();
    }

    JsonNode login(String username, String password) throws Exception {
        return postData(null, "/auth/login", Map.of("username", username, "password", password));
    }

    String staff(String name, String role) throws Exception {
        var employee = postData(admin, "/admin/employees", Map.of("username", name, "password", PASSWORD,
                "empNo", "IT" + name, "roleCode", role, "fullName", "测试员工",
                "gender", 1, "phone", "13900001234", "deptId", dept));
        var identity = login(name, PASSWORD);
        assertThat(identity.required("empId")).isEqualTo(employee.required("empId"));
        assertThat(identity.required("roleCode").asText()).isEqualTo(role);
        return identity.required("token").asText();
    }

    String register(int i) throws Exception {
        String name = "patient" + i;
        long id = postData(null, "/patients/register", Map.of("username", name, "password", PASSWORD,
                "fullName", "测小明", "gender", 1, "phone", "1398765432" + i,
                "idCard", "13010019990101123" + i, "insuranceType", 1)).asLong();
        var identity = login(name, PASSWORD);
        assertThat(identity.required("patientId").asLong()).isEqualTo(id);
        if (i == 1) pid = id;
        return identity.required("token").asText();
    }

    void clinic() throws Exception {
        dept = postData(admin, "/admin/departments",
                Map.of("deptCode", "IT", "deptName", "测试门诊", "deptType", 1, "status", 1)).asLong();
        doctor = staff("doctor1", "DOCTOR");
        doc = sql("select emp_id from employee where emp_no='ITdoctor1'");
        cashier = staff("cashier1", "CASHIER");
        patient = register(1);
    }

    long slot(long doctorId, int day, int capacity) throws Exception {
        return postData(admin, "/admin/schedules", Map.of("doctorId", doctorId, "deptId", dept,
                "workDate", today.plusDays(day), "timeSlot", 1, "regFee", 20, "totalSlots", capacity)).asLong();
    }

    long book(String who, long slot) throws Exception {
        return postData(who, "/registrations/online", Map.of("scheduleId", slot)).asLong();
    }

    void fund() throws Exception {
        card = postData(cashier, "/cards", Map.of("patientId", pid)).required("cardId").asLong();
        postData(cashier, "/cards/" + card + "/recharge", Map.of("amount", 2000));
    }

    Map<String, Object> bill(int type, long id) {
        return Map.of("bizType", type, "bizId", id, "payMethod", 1, "cardId", card);
    }

    long pay(int type, long id) throws Exception {
        var order = postData(patient, "/billing/settle", bill(type, id));
        int[] amounts = type == 1 ? new int[]{0, 0, 20} : new int[]{800, 100, 100};
        int i = 0;
        for (String field : new String[]{"insuranceAmount", "personalAccountAmount", "selfPayAmount"}) {
            assertThat(order.required(field).decimalValue()).isEqualByComparingTo(String.valueOf(amounts[i++]));
        }
        long pay = order.required("payId").asLong();
        assertThat(sql("select count(*) from medical_card_txn where pay_id=? and card_id=? and txn_type=2 and amount=?",
                pay, card, amounts[2])).isOne();
        return pay;
    }

    String move(long reg) {
        return "/registrations/" + reg + "/reschedule";
    }

    Map<String, Object> refund(long pay) {
        return Map.of("payId", pay, "reason", "测试退费");
    }
}
