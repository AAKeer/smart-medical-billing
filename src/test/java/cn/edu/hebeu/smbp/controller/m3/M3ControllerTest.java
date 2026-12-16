package cn.edu.hebeu.smbp.controller.m3;

import cn.edu.hebeu.smbp.common.exception.GlobalExceptionHandler;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.dto.m3.PatientRequests;
import cn.edu.hebeu.smbp.entity.Patient;
import cn.edu.hebeu.smbp.mapper.PatientMapper;
import cn.edu.hebeu.smbp.service.impl.m3.PatientService;
import cn.edu.hebeu.smbp.service.impl.m3.RegistrationService;
import cn.edu.hebeu.smbp.service.m1.AccountProvisionApi;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class M3ControllerTest {
    @EnableMethodSecurity
    static class Security {}

    static final String PAT = "/api/v1/patients";
    static final String REG = "/api/v1/registrations";
    final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    final PatientMapper mapper = mock(PatientMapper.class);
    final PatientService patients = spy(new PatientService(mapper, mock(AccountProvisionApi.class)));
    final RegistrationService registrations = mock(RegistrationService.class);
    MockMvc mvc;

    @BeforeEach
    void setup() {
        context.register(Security.class);
        context.registerBean(PatientController.class, () -> new PatientController(patients));
        context.registerBean(RegistrationController.class, () -> new RegistrationController(registrations));
        context.refresh();
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(PatientController.class),
                context.getBean(RegistrationController.class)).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    void login(String role) {
        LoginUser user = new LoginUser(1L, "tester", role, 8L, 2L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void publicRegistrationValidatesAndTranslatesDuplicate() throws Exception {
        mvc.perform(post(PAT + "/register").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(1001));
        doThrow(new DuplicateKeyException("duplicate")).when(patients).register(any());
        mvc.perform(post(PAT + "/register").contentType(APPLICATION_JSON).content("""
                {"username":"test","password":"secret","fullName":"张三","phone":"13800001111","idCard":"110000200001011234"}
                """)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(1005));
    }

    @Test
    void meMasksAllIdentifiersAndUpdatesOnlyOwnPhone() throws Exception {
        login("PATIENT");
        Patient patient = new Patient();
        patient.setFullName("张三");
        patient.setIdCard("110000200001011234");
        patient.setPhone("13800001111");
        when(mapper.selectById(2L)).thenReturn(patient);
        mvc.perform(get(PAT + "/me")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("张*"))
                .andExpect(jsonPath("$.data.phone").value("138****1111"))
                .andExpect(jsonPath("$.data.idCard").value("110***********1234"));
        when(mapper.updateById(any(Patient.class))).thenReturn(1);
        mvc.perform(put(PAT + "/me").contentType(APPLICATION_JSON).content("""
                {"phone":"13800002222","patientId":5,"insuranceType":1}
                """)).andExpect(status().isOk());
        verify(patients).contact(2L, "13800002222");
        mvc.perform(get(PAT + "/5")).andExpect(status().isForbidden());
        mvc.perform(get(PAT)).andExpect(status().isForbidden());
    }

    @Test
    void patientCanOnlyUseSelfServiceRoutes() throws Exception {
        login("PATIENT");
        mvc.perform(post(REG + "/online").contentType(APPLICATION_JSON).content("""
                {"patientId":88,"scheduleId":4}
                """)).andExpect(status().isOk());
        verify(registrations).book(2L, 4L, null);
        mvc.perform(get(REG + "/my")).andExpect(status().isOk());
        mvc.perform(get(REG)).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(1003));
        mvc.perform(post(REG + "/1/cancel")).andExpect(status().isOk());
        mvc.perform(post(REG + "/1/reschedule").contentType(APPLICATION_JSON).content("""
                {"targetScheduleId":9}
                """)).andExpect(status().isOk());
        verify(registrations).reschedule(1L, 9L);
        mvc.perform(post(REG + "/1/no-show")).andExpect(status().isForbidden());
    }

    @Test
    void windowUsesAuthenticatedEmployeeAndValidatesPageAndBody() throws Exception {
        login("CASHIER");
        mvc.perform(post(REG + "/window").contentType(APPLICATION_JSON).content("""
                {"patientId":44,"scheduleId":4}
                """)).andExpect(status().isOk());
        verify(registrations).book(44L, 4L, 8L);
        mvc.perform(post(REG + "/window").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(REG).param("pageSize", "101")).andExpect(status().isBadRequest());
        mvc.perform(post(REG + "/1/no-show")).andExpect(status().isOk());
        mvc.perform(post(REG + "/1/cancel")).andExpect(status().isOk());
        mvc.perform(get(REG + "/my")).andExpect(status().isForbidden());
        doNothing().when(patients).bind(eq(4L), any());
        mvc.perform(post(PAT + "/4/bind-account").contentType(APPLICATION_JSON).content("""
                {"username":"test","password":"secret"}
                """)).andExpect(status().isOk());
        verify(patients).bind(4L, new PatientRequests.Account("test", "secret"));
    }

    @Test
    void cashierCreatesSearchesReadsAndMaintainsProfileWithoutBindingAnAccount() throws Exception {
        login("CASHIER");
        String body = """
                {"fullName":"张三","phone":"13800001111","idCard":"110000200001011234","insuranceType":2,"userId":99}
                """;
        Patient patient = new Patient();
        patient.setPatientId(7L);
        patient.setFullName("张三");
        var page = new com.baomidou.mybatisplus.extension.plugins.pagination.Page<Patient>(1, 10, 1);
        page.setRecords(List.of(patient));
        when(mapper.selectPage(any(), any())).thenReturn(page);
        when(mapper.selectById(7L)).thenReturn(patient);
        when(mapper.update(isNull(), any())).thenReturn(1);
        mvc.perform(post(PAT).contentType(APPLICATION_JSON).content(body)).andExpect(status().isOk());
        verify(mapper).insert(argThat((Patient p) -> p.getUserId() == null && p.getInsuranceType() == 2));
        mvc.perform(get(PAT).param("patientId", "7")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].fullName").value("张*"));
        mvc.perform(get(PAT + "/7")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("张*"));
        mvc.perform(put(PAT + "/7").contentType(APPLICATION_JSON).content(body)).andExpect(status().isOk());
        verify(mapper).update(isNull(), argThat(w -> w.getSqlSegment().contains("patient_id")
                && w.getSqlSet().contains("full_name") && w.getSqlSet().contains("phone")
                && w.getSqlSet().contains("insurance_type") && !w.getSqlSet().contains("user_id")
                && !w.getSqlSet().contains("id_card")));
    }

    @Test
    void insuranceOnlyAllowsOmittedAndExplicitlyNullContactFields() throws Exception {
        login("CASHIER");
        when(mapper.update(isNull(), any())).thenReturn(1);
        mvc.perform(put(PAT + "/7").contentType(APPLICATION_JSON).content("""
                {"insuranceType":2}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));
        mvc.perform(put(PAT + "/7").contentType(APPLICATION_JSON).content("""
                {"insuranceType":1,"fullName":null,"phone":null,"gender":null,"birthDate":null}
                """)).andExpect(status().isOk());
        verify(mapper, times(2)).update(isNull(), argThat(w ->
                w.getSqlSet().startsWith("insurance_type=") && !w.getSqlSet().contains(",")));
    }

    @Test
    void invalidOrMaskedNameCannotBeWrittenBack() throws Exception {
        login("CASHIER");
        for (String name : List.of("张*明", "李＊", "陈●", "  ")) {
            mvc.perform(put(PAT + "/7").contentType(APPLICATION_JSON).content("""
                    {"fullName":"%s","insuranceType":2}
                    """.formatted(name))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(1001));
        }
        verifyNoInteractions(mapper);
    }

    @Test
    void bothCreationRoutesStillRequireNameAndPhone() throws Exception {
        login("CASHIER");
        for (String url : List.of(PAT, PAT + "/register")) {
            for (String field : List.of("\"fullName\":\"张三\"", "\"phone\":\"13800001111\"")) {
                mvc.perform(post(url).contentType(APPLICATION_JSON).content("""
                        {"username":"test","password":"secret","idCard":"110000200001011234",%s}
                        """.formatted(field))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(1001));
            }
        }
        verifyNoInteractions(mapper);
    }

    @Test
    void doctorAndAdminCanQueryButCannotCancelOrMarkNoShow() throws Exception {
        for (String role : List.of("DOCTOR", "ADMIN")) {
            login(role);
            mvc.perform(get(REG)).andExpect(status().isOk());
            mvc.perform(post(REG + "/1/cancel")).andExpect(status().isForbidden());
            mvc.perform(post(REG + "/1/no-show")).andExpect(status().isForbidden());
        }
        login("PHARMACIST");
        mvc.perform(get(REG)).andExpect(status().isForbidden());
    }
}
