package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.security.JwtAuthenticationFilter;
import cn.edu.hebeu.smbp.common.security.JwtProperties;
import cn.edu.hebeu.smbp.common.security.JwtTokenUtil;
import cn.edu.hebeu.smbp.common.security.RestAccessDeniedHandler;
import cn.edu.hebeu.smbp.common.security.RestAuthenticationEntryPoint;
import cn.edu.hebeu.smbp.common.security.SecurityConfig;
import cn.edu.hebeu.smbp.mapper.EmployeeMapper;
import cn.edu.hebeu.smbp.mapper.PatientMapper;
import cn.edu.hebeu.smbp.mapper.SysRoleMapper;
import cn.edu.hebeu.smbp.mapper.SysUserMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = {
        SecurityConfigTest.TestConfig.class,
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class SecurityConfigTest {

    @Configuration
    @EnableWebMvc
    static class TestConfig {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter(ObjectMapper objectMapper) {
            JwtProperties props = new JwtProperties();
            props.setSecret("smbp-security-test-secret-key-2026-hebeu");
            return new JwtAuthenticationFilter(
                    new JwtTokenUtil(props),
                    mock(StringRedisTemplate.class),
                    objectMapper,
                    mock(SysUserMapper.class),
                    mock(SysRoleMapper.class),
                    mock(EmployeeMapper.class),
                    mock(PatientMapper.class)
            );
        }

        @Bean
        DummyEndpoints dummyEndpoints() {
            return new DummyEndpoints();
        }
    }

    @RestController
    static class DummyEndpoints {
        @PostMapping("/api/v1/auth/login")
        public String login() {
            return "login-ok";
        }

        @PostMapping("/api/v1/patients/register")
        public String register() {
            return "reg-ok";
        }

        @GetMapping("/api/v1/notices")
        public String notices() {
            return "notices-ok";
        }

        @GetMapping("/api/v1/admin/employees")
        @PreAuthorize("hasRole('ADMIN')")
        public String adminOnly() {
            return "admin-ok";
        }
    }

    @Autowired
    private WebApplicationContext wac;

    @Test
    void enforcesWhitelistAndJson401And403() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(wac)
                .apply(springSecurity())
                .build();

        mockMvc.perform(post("/api/v1/auth/login")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/patients/register")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/notices")).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/employees"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));

        mockMvc.perform(get("/api/v1/admin/employees").with(user("p1").roles("PATIENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
    }
}
