package cn.edu.hebeu.smbp.controller.m7;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.dto.m7.ReportRange;
import cn.edu.hebeu.smbp.dto.m7.ReviewRequest;
import cn.edu.hebeu.smbp.mapper.DepartmentMapper;
import cn.edu.hebeu.smbp.mapper.m7.AuditLockMapper;
import cn.edu.hebeu.smbp.mapper.m7.ReportMapper;
import cn.edu.hebeu.smbp.service.impl.m7.AuditAlertService;
import cn.edu.hebeu.smbp.vo.m7.ExportRow;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"smbp.scheduling.enabled=false", "spring.sql.init.mode=never"})
@AutoConfigureMockMvc
class M7ControllerTest {
    @MockBean DataSource dataSource;
    @MockBean StringRedisTemplate redis;
    @MockBean AuditAlertService audit;
    @Autowired MockMvc mvc;
    @Autowired SqlSessionFactory factory;
    @Autowired ReportController controller;
    @MockBean ReportMapper reports;
    @MockBean DepartmentMapper departments;

    private static final String REPORTS = "/api/v1/reports/";
    private static final String RANGE = "?startDate=2026-12-01&endDate=2026-12-16";
    private final ReportRange range = new ReportRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 16));

    private RequestPostProcessor login(String role) {
        var user = new LoginUser(1L, "test", role, 8L, null);
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @Test
    void reportRolesAndCashierScope() throws Exception {
        for (String path : List.of("cashier-daily", "cashier-export")) {
            mvc.perform(get(REPORTS + path + RANGE).with(login("ADMIN"))).andExpect(status().isForbidden());
        }
        for (String path : List.of("dashboard", "forecast", "admin-export")) {
            mvc.perform(get(REPORTS + path + RANGE).with(login("CASHIER"))).andExpect(status().isForbidden());
        }
        mvc.perform(get(REPORTS + "cashier-daily?date=2026-12-16&cashierId=27").with(login("CASHIER")))
                .andExpect(jsonPath("$.data.cashierId").value(8))
                .andExpect(jsonPath("$.data.date").value("2026-12-16"));
        verify(reports).revenue(new ReportRange(range.endDate(), range.endDate()).window(8L, false));
        when(dataSource.getConnection()).thenReturn(mock(Connection.class));
        mvc.perform(get(REPORTS + "dashboard" + RANGE).with(login("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.summary.payCount").value(0));
        verify(reports).revenue(range.window(null, false));
        mvc.perform(get(REPORTS + "forecast").with(login("ADMIN")))
                .andExpect(jsonPath("$.data.forecast.length()").value(7));
    }

    @Test
    void exportErrorsRemainJson() throws Exception {
        mvc.perform(get(REPORTS + "admin-export").with(login("ADMIN"))).andExpect(jsonPath("$.code").value(1001));
        mvc.perform(get(REPORTS + "cashier-export?startDate=2026-01-01&endDate=2026-04-01").with(login("CASHIER")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(2007))
                .andExpect(header().doesNotExist("Content-Disposition"));
        verifyNoInteractions(reports);
        when(reports.exportRows(range.window(null, true))).thenReturn(Collections.nCopies(10001, new ExportRow()));
        mvc.perform(get(REPORTS + "admin-export" + RANGE).with(login("ADMIN")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(2007))
                .andExpect(header().doesNotExist("Content-Disposition"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void noStreamBeforeValidation() {
        HttpServletResponse response = mock();
        when(reports.exportRows(any())).thenReturn(Collections.nCopies(10001, new ExportRow()));
        assertThrows(BizException.class, () -> controller.adminExport(range, response));
        verifyNoInteractions(response);
    }

    @Test
    void bothWorkbooksMaskSensitiveColumns() throws Exception {
        for (boolean personal : List.of(true, false)) {
            var row = new ExportRow();
            row.setFullName("张小明");
            row.setPhone("13812345678");
            row.setIdCard("110101199001011234");
            when(reports.exportRows(range.window(personal ? 8L : null, true))).thenReturn(List.of(row));
            String path = personal ? "cashier-export" : "admin-export";
            byte[] bytes = mvc.perform(get(REPORTS + path + RANGE + "&cashierId=27")
                            .with(login(personal ? "CASHIER" : "ADMIN")))
                    .andExpect(status().isOk()).andExpect(header().exists("Content-Disposition"))
                    .andReturn().getResponse().getContentAsByteArray();
            try (var book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
                var data = book.getSheetAt(0).getRow(1);
                assertEquals("张*明", data.getCell(9).getStringCellValue());
                assertEquals("138****5678", data.getCell(10).getStringCellValue());
                assertEquals("110***********1234", data.getCell(11).getStringCellValue());
            }
        }
    }

    @Test
    void boundSqlPreservesBothSidesOfCrossDayRefund() {
        var config = factory.getConfiguration();
        var lock = config.getMappedStatement(AuditLockMapper.class.getName() + ".lockPayment");
        assertTrue(lock.getBoundSql(7L).getSql().endsWith("WHERE pay_id = ? FOR UPDATE"));
        for (String name : List.of("revenue", "exportRows", "history")) {
            var statement = config.getMappedStatement(ReportMapper.class.getName() + "." + name);
            String sql = statement.getBoundSql(range.window(8L, false)).getSql();
            assertTrue(sql.contains("paid_at >= ? AND paid_at < ?") && sql.contains("cashier_id = ?"));
            assertTrue(sql.contains("refunded_at >= ? AND refunded_at < ?") && sql.contains("operator_id = ?"));
            assertTrue(sql.contains("UNION ALL"));
            assertFalse(sql.contains("status"));
            if ("exportRows".equals(name)) assertTrue(sql.contains("LIMIT 10001"));
            String hospital = statement.getBoundSql(range.window(null, false)).getSql();
            assertFalse(hospital.contains("cashier_id = ?") || hospital.contains("operator_id = ?"));
        }
    }

    private static final String ALERTS = "/api/v1/audit/alerts";
    private static final String REVIEW = "{\"auditStatus\":1,\"auditRemark\":\"通过\"}";

    @Test
    void onlyAdminCanReadAndReview() throws Exception {
        for (String path : List.of(ALERTS, ALERTS + "/2")) {
            mvc.perform(get(path).with(login("CASHIER"))).andExpect(status().isForbidden());
            mvc.perform(get(path).with(login("ADMIN"))).andExpect(jsonPath("$.code").value(0));
        }
        allowReviewSubmission();
        for (String role : List.of("DOCTOR", "ADMIN")) {
            mvc.perform(post(ALERTS + "/2/review").with(login(role)).contentType("application/json").content(REVIEW))
                    .andExpect(status().is(role.equals("ADMIN") ? 200 : 403));
        }
        verify(audit).review(2L, new ReviewRequest(1, "通过"), 8L);
    }

    private void allowReviewSubmission() {
        ValueOperations<String, String> values = mock();
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), eq("1"), any(java.time.Duration.class))).thenReturn(true);
    }

    @Test
    void blankRemarkReturnsBusinessError() throws Exception {
        allowReviewSubmission();
        doCallRealMethod().when(audit).review(eq(2L), any(ReviewRequest.class), eq(8L));
        for (String remark : List.of("null", "\"\"", "\"   \"")) {
            mvc.perform(post(ALERTS + "/2/review").with(login("ADMIN")).contentType("application/json")
                            .content(REVIEW.replace("\"通过\"", remark)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(2006))
                    .andExpect(jsonPath("$.message").value("审核备注不能为空"));
        }
    }

    @Test
    void rejectsInvalidFilterOrVerdict() throws Exception {
        for (String field : List.of("riskType", "auditStatus", "pageSize")) {
            mvc.perform(get(ALERTS).with(login("ADMIN")).param(field, "101"))
                    .andExpect(jsonPath("$.code").value(1001));
        }
        for (String body : List.of(REVIEW.replace("1", "3"), REVIEW.replace("1", "0"),
                REVIEW.replace("通过", "x".repeat(201)))) {
            mvc.perform(post(ALERTS + "/2/review").with(login("ADMIN")).contentType("application/json").content(body))
                    .andExpect(jsonPath("$.code").value(1001));
        }
        verifyNoInteractions(audit);
    }
}
