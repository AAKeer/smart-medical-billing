package cn.edu.hebeu.smbp.service.impl.m2;

import cn.edu.hebeu.smbp.mapper.m2.ScheduleReadMapper;
import cn.edu.hebeu.smbp.service.m3.RegistrationConsultApi;
import cn.edu.hebeu.smbp.service.m4.PrescriptionPharmacyApi;
import cn.edu.hebeu.smbp.common.constant.RedisKeys;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"smbp.scheduling.enabled=false", "spring.sql.init.mode=never"})
@AutoConfigureMockMvc
class ModuleContextTest {
    @MockBean DataSource dataSource;
    @MockBean StringRedisTemplate redis;
    @MockBean private PrescriptionPharmacyApi prescriptions;
    @MockBean private RegistrationConsultApi registrationConsultApi;
    @Autowired MockMvc mvc;
    @Autowired SqlSessionFactory factory;

    @Test
    @WithMockUser(roles = "ADMIN")
    void employeeCreationStillRequiresProfileAndAccountFields() throws Exception {
        mvc.perform(post("/api/v1/admin/employees").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("fullName")))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("username")));
    }

    @Test
    void scheduleXmlIsBoundWithOptionalFilters() {
        var config = factory.getConfiguration();
        assertTrue(config.hasMapper(ScheduleReadMapper.class));
        String namespace = ScheduleReadMapper.class.getName() + ".";
        for (String name : new String[]{"snapshot", "activeDoctor", "hasPending", "available"}) {
            assertTrue(config.hasStatement(namespace + name));
        }
        var query = config.getMappedStatement(namespace + "available");
        String sql = query.getBoundSql(Map.of("deptId", 2L, "doctorId", 3L)).getSql();
        assertTrue(sql.contains("s.dept_id = ?"));
        assertTrue(sql.contains("s.doctor_id = ?"));
        assertTrue(sql.contains("s.remaining_slots > 0"));
        assertFalse(sql.contains("s.work_date = ?"));
    }

    @Test
    void publicNoticesAndProtectedDepartments() throws Exception {
        ValueOperations<String, String> values = mock();
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(RedisKeys.BASE_NOTICES)).thenReturn("[]");
        mvc.perform(get("/api/v1/notices")).andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));
        mvc.perform(get("/api/v1/departments")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "PHARMACIST")
    void pharmacistCannotReadSchedulesOrStaff() throws Exception {
        for (String path : new String[]{"schedules/available", "schedules/my", "admin/employees", "admin/notices"}) {
            mvc.perform(get("/api/v1/" + path)).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(1003));
        }
    }
}
