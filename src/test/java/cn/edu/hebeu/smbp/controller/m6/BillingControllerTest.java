package cn.edu.hebeu.smbp.controller.m6;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.dto.m3.RegistrationBillingSnapshot;
import cn.edu.hebeu.smbp.dto.m6.BillingQuery;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import cn.edu.hebeu.smbp.mapper.m3.RegistrationReadMapper;
import cn.edu.hebeu.smbp.mapper.m6.*;
import cn.edu.hebeu.smbp.service.m6.BillingAuditReadApi;
import cn.edu.hebeu.smbp.vo.m6.*;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.PostMapping;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"smbp.scheduling.enabled=false", "spring.sql.init.mode=never"})
@AutoConfigureMockMvc
class BillingControllerTest {
    private static final String BASE = "/api/v1/billing/";
    private static final String CARDS = "/api/v1/cards";
    @Autowired MockMvc mvc;
    @Autowired SqlSessionFactory factory;
    @Autowired BillingAuditReadApi audit;
    @MockBean DataSource source;
    @MockBean StringRedisTemplate redis;
    @MockBean BillingReadMapper reads;
    @MockBean PatientBillingDetailViewMapper details;
    @MockBean RefundRecordMapper refunds;
    @MockBean RegistrationReadMapper registrationReads;
    @MockBean RegistrationMapper registrations;
    @MockBean MedicalCardMapper cards;
    @MockBean MedicalCardTxnMapper txns;
    @MockBean PaymentOrderMapper orders;
    final Connection connection = mock();
    final ValueOperations<String, String> values = mock();

    private RequestPostProcessor login(String role) {
        var user = new LoginUser(1L, "test", role, 8L, 9L);
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @BeforeEach
    void setup() throws Exception {
        when(source.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(true);
    }

    @Test
    void enforceRolesAndValidation() throws Exception {
        mvc.perform(get(BASE + "my")).andExpect(status().isUnauthorized());
        for (String path : List.of(CARDS, BASE + "orders")) {
            mvc.perform(get(path).with(login("PATIENT"))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(1003));
        }
        for (String path : List.of(CARDS + "/me", BASE + "my")) {
            mvc.perform(get(path).with(login("CASHIER"))).andExpect(status().isForbidden());
        }
        mvc.perform(post(CARDS + "/2/loss").with(login("PATIENT"))).andExpect(status().isForbidden());
        mvc.perform(post(BASE + "refund").with(login("PATIENT")).contentType(APPLICATION_JSON)
                .content("{\"payId\":1,\"reason\":\"test\"}")).andExpect(status().isForbidden());
        mvc.perform(post(BASE + "refund").with(login("CASHIER")).contentType(APPLICATION_JSON)
                .content("{\"payId\":1,\"reason\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(post(CARDS + "/2/recharge").with(login("CASHIER")).contentType(APPLICATION_JSON)
                .content("{\"amount\":0.001}")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "pending").with(login("DOCTOR"))).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "pending?pageSize=101").with(login("PATIENT"))).andExpect(status().isBadRequest());
        mvc.perform(get(CARDS + "/me").with(login("PATIENT"))).andExpect(status().isOk());
    }

    @Test
    void pendingChecksOwnerAndMasksBothNames() throws Exception {
        for (String path : List.of("pending", "my")) {
            mvc.perform(get(BASE + path + "?patientId=10").with(login("PATIENT")))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(2002));
        }
        verifyNoInteractions(details, reads);
        var row = new PendingBillVO();
        row.setFullName("张小明");
        row.setDoctorName("李医生");
        when(reads.pending(any(), eq(9L), isNull())).thenReturn(new Page<PendingBillVO>(1, 10, 1).setRecords(List.of(row)));
        mvc.perform(get(BASE + "pending").with(login("PATIENT"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].fullName").value("张*明"))
                .andExpect(jsonPath("$.data.records[0].doctorName").value("李*生"));
    }

    @Test
    void historyIncludesRefundAndWindowBusinessStatus() throws Exception {
        var view = new PatientBillingDetailView();
        view.setPayId(4L);
        view.setPatientName("张三");
        view.setStatus(2);
        var refund = new RefundRecord();
        refund.setPayId(4L);
        refund.setRefundNo("REF1");
        refund.setReason("private");
        when(refunds.selectList(any())).thenReturn(List.of(refund));
        doReturn(new Page<PatientBillingDetailView>(1, 10, 1).setRecords(List.of(view)))
                .when(details).selectPage(any(), any());
        mvc.perform(get(BASE + "my?status=2").with(login("PATIENT"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].patientName").value("张*"))
                .andExpect(jsonPath("$.data.records[0].refundNo").value("REF1"))
                .andExpect(jsonPath("$.data.records[0].reason").doesNotExist());
        var row = new BillingOrderVO();
        row.setPatientName("李四");
        row.setBizStatus(3);
        when(reads.orders(any(), any())).thenReturn(new Page<BillingOrderVO>(1, 10, 1).setRecords(List.of(row)));
        mvc.perform(get(BASE + "orders").with(login("CASHIER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].patientName").value("李*"))
                .andExpect(jsonPath("$.data.records[0].bizStatus").value(3));
    }

    @Test
    void otherPatientsBillsAlwaysReturn2002() throws Exception {
        when(reads.billOwner(anyInt(), eq(7L))).thenReturn(10L);
        when(reads.lockRegistrationPatient(7L)).thenReturn(10L);
        for (int type : List.of(1, 2, 3)) {
            for (String path : List.of("preview", "settle")) {
                mvc.perform(post(BASE + path).with(login("PATIENT")).contentType(APPLICATION_JSON)
                        .content("{\"bizId\":7,\"bizType\":" + type + "}"))
                        .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(2002));
            }
        }
        verifyNoInteractions(registrationReads, orders, cards);
    }

    @Test
    void failedRegistrationUpdateRollsBackPaymentAndCardDebit() throws Exception {
        when(reads.lockRegistrationPatient(7L)).thenReturn(9L);
        when(registrationReads.billing(7L)).thenReturn(new RegistrationBillingSnapshot(7L, "R", 9L, 1,
                BigDecimal.TEN, 0, LocalDateTime.now().plusMinutes(2)));
        when(registrations.update(isNull(), any())).thenReturn(0);
        when(orders.insert(any(PaymentOrder.class))).thenAnswer(call -> {
            call.getArgument(0, PaymentOrder.class).setPayId(44L);
            return 1;
        });
        var card = new MedicalCard();
        card.setCardId(2L);
        card.setPatientId(9L);
        card.setStatus(1);
        card.setBalance(BigDecimal.TEN);
        when(cards.selectOne(any())).thenReturn(card);
        when(cards.update(isNull(), any())).thenReturn(1);
        mvc.perform(post(BASE + "settle").with(login("PATIENT")).contentType(APPLICATION_JSON)
                .content("{\"bizId\":7,\"bizType\":1,\"cardId\":2,\"payMethod\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(2004));
        var seq = inOrder(registrations, orders, cards, txns, connection);
        seq.verify(cards).selectOne(any());
        seq.verify(orders).insert(any(PaymentOrder.class));
        seq.verify(cards).update(isNull(), any());
        seq.verify(txns).insert(argThat((MedicalCardTxn t) -> t.getPayId() == 44L && t.getTxnType() == 2));
        seq.verify(registrations).update(isNull(), any());
        seq.verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void failedRegistrationRefundRollsBackRefundAndCardCredit() throws Exception {
        var order = new PaymentOrder();
        order.setPayId(44L);
        order.setRegId(7L);
        order.setBizType(1);
        order.setPatientId(9L);
        order.setStatus(1);
        order.setPayMethod(1);
        order.setTotalAmount(BigDecimal.TEN);
        order.setSelfPayAmount(BigDecimal.TEN);
        when(orders.selectOne(any())).thenReturn(order);
        when(reads.businessStatus(44L)).thenReturn(3);
        when(orders.update(isNull(), any())).thenReturn(1);
        var debit = new MedicalCardTxn();
        debit.setCardId(2L);
        debit.setAmount(BigDecimal.TEN);
        when(txns.selectOne(any())).thenReturn(debit);
        var card = new MedicalCard();
        card.setCardId(2L);
        card.setPatientId(9L);
        card.setStatus(1);
        card.setBalance(BigDecimal.ZERO);
        when(cards.selectOne(any())).thenReturn(card);
        when(cards.update(isNull(), any())).thenReturn(1);
        when(registrations.update(isNull(), any())).thenReturn(0);
        mvc.perform(post(BASE + "refund").with(login("CASHIER")).contentType(APPLICATION_JSON)
                .content("{\"payId\":44,\"reason\":\"test\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(2004));
        var seq = inOrder(orders, reads, refunds, cards, txns, registrations, connection);
        seq.verify(orders).selectOne(any());
        seq.verify(reads).businessStatus(44L);
        seq.verify(refunds).insert(any(RefundRecord.class));
        seq.verify(orders).update(isNull(), any());
        seq.verify(cards).update(isNull(), any());
        seq.verify(txns).insert(argThat((MedicalCardTxn t) -> t.getPayId() == 44L && t.getTxnType() == 3));
        seq.verify(registrations).update(isNull(), any());
        seq.verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void writesHaveRepeatProtection() throws Exception {
        for (var type : List.of(BillingController.class, MedicalCardController.class)) {
            for (var method : type.getDeclaredMethods()) {
                if (method.isAnnotationPresent(PostMapping.class) && !method.getName().equals("preview")) {
                    assertNotNull(method.getAnnotation(AntiRepeat.class));
                }
            }
        }
        when(values.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(false);
        mvc.perform(post(BASE + "settle").with(login("CASHIER")).contentType(APPLICATION_JSON)
                .content("{\"bizId\":7,\"bizType\":1,\"payMethod\":2}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(1005));
        verifyNoInteractions(reads, orders);
    }

    @Test
    void auditReturnsAggregatesAndRejectsMissingPayment() {
        assertEquals(ErrorCode.PARAM_INVALID, assertThrows(BizException.class,
                () -> audit.loadAuditBillingContext(null)).getErrorCode());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> audit.loadAuditBillingContext(2L)).getErrorCode());
        var context = new AuditBillingContextVO();
        context.setDistinctDeptCount24h(3);
        context.setRecent24hPayCount(4);
        context.setDuplicateItemHit(true);
        when(reads.audit(3L)).thenReturn(context);
        assertSame(context, audit.loadAuditBillingContext(3L));
    }

    @Test
    void sqlBindingsAndTimeWindows() {
        var config = factory.getConfiguration();
        for (var mapper : List.of(BillingReadMapper.class, CardReadMapper.class)) {
            for (var method : mapper.getDeclaredMethods()) {
                assertTrue(config.hasStatement(mapper.getName() + "." + method.getName()));
            }
        }
        String ns = BillingReadMapper.class.getName() + ".";
        for (int type : List.of(1, 2, 3)) {
            var owner = config.getMappedStatement(ns + "billOwner").getBoundSql(Map.of("bizType", type, "bizId", 7L)).getSql();
            assertTrue(owner.contains(List.of("r.reg_id", "x.rx_id", "e.exam_id").get(type - 1) + " = ?"));
            assertFalse(owner.contains("status") || owner.contains("expire_at"));
        }
        var sql = config.getMappedStatement(ns + "audit").getBoundSql(1L).getSql();
        assertTrue(sql.contains("COUNT(DISTINCT s.dept_id)"));
        assertTrue(sql.contains("INTERVAL 24 HOUR"));
        assertTrue(sql.contains("other.pay_id != p.pay_id"));
        assertTrue(sql.contains("DATE(p.paid_at)"));
        assertTrue(sql.contains("b.item_id = a.item_id") && sql.contains("b.drug_id = a.drug_id"));
        for (var statement : List.of(ns + "lockRegistrationPatient", CardReadMapper.class.getName() + ".lockPatient")) {
            assertTrue(config.getMappedStatement(statement).getBoundSql(1L).getSql().contains("FOR UPDATE"));
        }
        var pending = config.getMappedStatement(ns + "pending").getBoundSql(Map.of("patientId", 1L, "bizType", 2)).getSql();
        assertTrue(pending.contains("r.patient_id = ?") && pending.contains("pay_expire_at > NOW()"));
        var query = new BillingQuery();
        query.setStatus(2);
        assertTrue(config.getMappedStatement(ns + "orders").getBoundSql(Map.of("q", query)).getSql().contains("p.status = ?"));
    }
}
