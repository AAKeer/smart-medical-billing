package cn.edu.hebeu.smbp.controller.m7;

import cn.edu.hebeu.smbp.dto.m7.ReviewRequest;
import cn.edu.hebeu.smbp.service.impl.m7.AuditAlertService;
import org.springframework.data.redis.core.ValueOperations;

import cn.edu.hebeu.smbp.common.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import javax.sql.DataSource;
import java.util.List;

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

    private RequestPostProcessor login(String role) {
        var user = new LoginUser(1L, "test", role, 8L, null);
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private static final String ALERTS = "/api/v1/audit/alerts";
    private static final String REVIEW = "{\"auditStatus\":1,\"auditRemark\":\"通过\"}";

    @Test
    void onlyAdminCanReadAndReview() throws Exception {
        for (String path : List.of(ALERTS, ALERTS + "/2")) {
            mvc.perform(get(path).with(login("CASHIER"))).andExpect(status().isForbidden());
            mvc.perform(get(path).with(login("ADMIN"))).andExpect(jsonPath("$.code").value(0));
        }
        ValueOperations<String, String> values = mock();
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), eq("1"), any(java.time.Duration.class))).thenReturn(true);
        for (String role : List.of("DOCTOR", "ADMIN")) {
            mvc.perform(post(ALERTS + "/2/review").with(login(role)).contentType("application/json").content(REVIEW))
                    .andExpect(status().is(role.equals("ADMIN") ? 200 : 403));
        }
        verify(audit).review(2L, new ReviewRequest(1, "通过"), 8L);
    }

    @Test
    void rejectsInvalidFilterOrVerdict() throws Exception {
        for (String field : List.of("riskType", "auditStatus", "pageSize")) {
            mvc.perform(get(ALERTS).with(login("ADMIN")).param(field, "101"))
                    .andExpect(jsonPath("$.code").value(1001));
        }
        for (String body : List.of(REVIEW.replace("通过", " "), REVIEW.replace("1", "0"),
                REVIEW.replace("通过", "x".repeat(201)))) {
            mvc.perform(post(ALERTS + "/2/review").with(login("ADMIN")).contentType("application/json").content(body))
                    .andExpect(jsonPath("$.code").value(1001));
        }
        verifyNoInteractions(audit);
    }
}
