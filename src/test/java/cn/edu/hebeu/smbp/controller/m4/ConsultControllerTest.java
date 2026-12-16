package cn.edu.hebeu.smbp.controller.m4;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.dto.m4.ConsultForm.*;
import cn.edu.hebeu.smbp.mapper.m4.ConsultReadMapper;
import cn.edu.hebeu.smbp.service.impl.m4.*;
import cn.edu.hebeu.smbp.service.m3.RegistrationConsultApi;
import cn.edu.hebeu.smbp.service.m4.PrescriptionPharmacyApi;
import cn.edu.hebeu.smbp.service.impl.m5.PharmacyServiceImpl;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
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
import org.springframework.web.bind.annotation.PutMapping;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"smbp.scheduling.enabled=false", "spring.sql.init.mode=never"})
@AutoConfigureMockMvc
class ConsultControllerTest {
    @MockBean DataSource dataSource;
    @MockBean StringRedisTemplate redis;
    @MockBean RegistrationConsultApi registrations;
    @MockBean MedicalRecordService records;
    @MockBean ExamOrderService exams;
    @MockBean PrescriptionService prescriptions;
    @Autowired PrescriptionPharmacyApi facade;
    @Autowired PharmacyServiceImpl pharmacy;
    @Autowired SqlSessionFactory factory;
    @Autowired MockMvc mvc;

    private RequestPostProcessor login(String role) {
        var user = new LoginUser(1L, "test", role, 8L, 9L);
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @Test
    void realPharmacyBeansAndSqlBindings() {
        assertNotNull(pharmacy);
        assertInstanceOf(PrescriptionPharmacyFacadeImpl.class, facade);
        var config = factory.getConfiguration();
        String ns = ConsultReadMapper.class.getName() + ".";
        for (var method : ConsultReadMapper.class.getDeclaredMethods()) {
            assertTrue(config.hasStatement(ns + method.getName()));
        }
        var audit = config.getMappedStatement(ns + "audit");
        for (int type : List.of(2, 3)) {
            var sql = audit.getBoundSql(Map.of("bizType", type, "bizId", 1L)).getSql();
            assertTrue(sql.contains(type == 2 ? "FROM prescription" : "FROM exam_order"));
            assertTrue(sql.contains(type == 2 ? "x.rx_id" : "a.exam_id"));
            assertFalse(sql.contains("r.reg_fee"));
        }
        assertTrue(config.getMappedStatement(ns + "items").getBoundSql(1L).getSql().contains("ORDER BY i.drug_id"));
    }

    @Test
    void doctorCanUseAllWritesWithEmployeeIdentity() throws Exception {
        ValueOperations<String, String> values = mock();
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), eq("1"), any(java.time.Duration.class))).thenReturn(true);
        var doctor = login("DOCTOR");
        String visit = "/api/v1/visits/1/";
        mvc.perform(post(visit + "start").with(doctor)).andExpect(status().isOk());
        mvc.perform(post(visit + "record").with(doctor).contentType(APPLICATION_JSON)
                .content("{\"diagnosis\":\"感冒\"}")).andExpect(status().isOk());
        mvc.perform(post(visit + "finish").with(doctor)).andExpect(status().isOk());
        verify(records).startVisit(1L, 8L);
        verify(records).saveMedicalRecord(1L, 8L, new Draft(null, "感冒", null));
        verify(records).finishVisit(1L, 8L);
        mvc.perform(post("/api/v1/exam-orders").with(doctor).contentType(APPLICATION_JSON).content("""
                {"recordId":2,"items":[{"itemId":3,"quantity":1}]}
                """)).andExpect(status().isOk());
        mvc.perform(put("/api/v1/exam-orders/6/result").with(doctor).contentType(APPLICATION_JSON)
                .content("{\"resultContent\":\"正常\"}")).andExpect(status().isOk());
        verify(exams).createExamOrders(new Exams(2L, List.of(new ExamItem(3L, 1))), 8L);
        verify(exams).submitExamResult(6L, 8L, new ExamResult("正常"));
        String rx = "/api/v1/prescriptions";
        String body = """
                {"recordId":2,"items":[{"drugId":4,"quantity":1,"dosageUsage":"每日一次"}]}
                """;
        mvc.perform(post(rx).with(doctor).contentType(APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mvc.perform(post(rx + "/7/reissue").with(doctor).contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(post(rx + "/7/void").with(doctor)).andExpect(jsonPath("$.code").value(0));
        verify(prescriptions).createPrescription(any(), eq(8L));
        verify(prescriptions).reissuePrescription(eq(7L), any(), eq(8L));
        verify(prescriptions).voidUnpaidRx(7L, 8L);
    }

    @Test
    void repeatedSubmissionNeverReachesService() throws Exception {
        ValueOperations<String, String> values = mock();
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), eq("1"), any(java.time.Duration.class))).thenReturn(false);
        mvc.perform(post("/api/v1/visits/1/start").with(login("DOCTOR")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(1005));
        verifyNoInteractions(records);
    }

    @Test
    void invalidLineFailsBeforeService() throws Exception {
        mvc.perform(post("/api/v1/prescriptions").with(login("DOCTOR")).contentType(APPLICATION_JSON).content("""
                {"recordId":2,"items":[{"drugId":4,"quantity":0,"dosageUsage":" "}]}
                """)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(1001));
        verifyNoInteractions(prescriptions);
    }

    @Test
    void distinguishRoleDenialFromOwnershipDenial() throws Exception {
        String detail = "/api/v1/visits/1/detail";
        mvc.perform(get(detail).with(login("PATIENT"))).andExpect(status().isOk());
        mvc.perform(get(detail).with(login("DOCTOR"))).andExpect(status().isOk());
        mvc.perform(get(detail).with(login("PHARMACIST"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
        mvc.perform(post("/api/v1/prescriptions/7/void").with(login("PATIENT")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(1003));
        when(records.detail(eq(1L), any())).thenThrow(new BizException(ErrorCode.ACCOUNT_DISABLED_OR_FORBIDDEN));
        mvc.perform(get(detail).with(login("PATIENT"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2002));
    }

    @Test
    void eightWriteMethodsHaveRepeatKeys() {
        int count = 0;
        for (var method : ConsultController.class.getDeclaredMethods()) {
            if (method.isAnnotationPresent(PostMapping.class) || method.isAnnotationPresent(PutMapping.class)) {
                assertTrue(method.getAnnotation(AntiRepeat.class).key().startsWith("#"));
                count++;
            }
        }
        assertEquals(8, count);
    }
}
