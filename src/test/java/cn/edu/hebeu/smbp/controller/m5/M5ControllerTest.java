package cn.edu.hebeu.smbp.controller.m5;

import cn.edu.hebeu.smbp.dto.m5.MedicineForm;
import cn.edu.hebeu.smbp.service.impl.m5.MedicineManageServiceImpl;
import cn.edu.hebeu.smbp.service.impl.m5.MedicineReadService;
import cn.edu.hebeu.smbp.service.impl.m5.PharmacyServiceImpl;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.exception.GlobalExceptionHandler;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class M5ControllerTest {
    @EnableMethodSecurity
    static class MethodSecurity {}

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final MedicineReadService read = mock(MedicineReadService.class);
    private final MedicineManageServiceImpl manage = mock(MedicineManageServiceImpl.class);
    private final PharmacyServiceImpl pharmacy = mock(PharmacyServiceImpl.class);
    private MedicineController medicines;
    private PharmacyController counter;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        context.register(MethodSecurity.class);
        context.registerBean(MedicineController.class, () -> new MedicineController(manage, read));
        context.registerBean(PharmacyController.class, () -> new PharmacyController(pharmacy));
        context.refresh();
        medicines = context.getBean(MedicineController.class);
        counter = context.getBean(PharmacyController.class);
        mvc = MockMvcBuilders.standaloneSetup(medicines, counter)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private void login(String role) {
        LoginUser user = new LoginUser(80L, "tester", role, 7L, null);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void doctorCanOnlySearchAndAdminCannotMaintain() throws Exception {
        login(RoleCode.DOCTOR);
        mvc.perform(get("/api/v1/medicines").param("drugName", "样品"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));
        verify(read).search(argThat(q -> "样品".equals(q.getDrugName())), eq(true));
        assertThrows(AccessDeniedException.class, medicines::warnings);
        assertThrows(AccessDeniedException.class, () -> counter.dispense(5L));
        login(RoleCode.ADMIN);
        assertThrows(AccessDeniedException.class, () -> medicines.update(2L, new MedicineForm()));
        verifyNoInteractions(manage, pharmacy);
    }

    @Test
    void rejectsInvalidBodiesBeforeCallingServices() throws Exception {
        login(RoleCode.PHARMACIST);
        for (String body : List.of("{}", "{\"reason\":\" \"}")) {
            assertInvalid("/api/v1/pharmacy/5/reject", body);
        }
        for (String body : List.of("{}", "{\"quantity\":0}", "{\"quantity\":-1}")) {
            assertInvalid("/api/v1/medicines/2/inbound", body);
        }
        for (String body : List.of("{}", "{\"targetStockQty\":-1}", "{\"deltaQty\":1}")) {
            assertInvalid("/api/v1/medicines/2/adjust", body);
        }
        mvc.perform(post("/api/v1/medicines").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"retailPrice\":-1}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(manage, pharmacy);
    }

    private void assertInvalid(String path, String body) throws Exception {
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void acceptsZeroTargetAndMapsDuplicateKeyTo1005() throws Exception {
        login(RoleCode.PHARMACIST);
        mvc.perform(post("/api/v1/medicines/2/adjust").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStockQty\":0}"))
                .andExpect(status().isOk());
        verify(manage).adjust(2L, new MedicineForm.Adjust(0, null), 7L);

        when(manage.create(any(), eq(7L))).thenThrow(new DuplicateKeyException("uk_drug_code"));
        mvc.perform(post("/api/v1/medicines").contentType(MediaType.APPLICATION_JSON).content("""
                {"drugCode":"A01","drugName":"样品","category":"分类","spec":"10片","unit":"盒",
                 "supplierName":"供应商","purchasePrice":1,"retailPrice":2,"expiryDate":"2030-01-01"}
                """))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(1005));
    }

    @Test
    void usesEmployeeId() throws Exception {
        login(RoleCode.PHARMACIST);
        mvc.perform(post("/api/v1/pharmacy/5/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"需重开\"}"))
                .andExpect(status().isOk());
        verify(pharmacy).reject(5L, 7L, "需重开");
        mvc.perform(post("/api/v1/pharmacy/6/dispense")).andExpect(status().isOk());
        verify(pharmacy).dispense(6L, 7L);
    }

    @Test
    void allSixWritesHaveStableRepeatKeys() {
        int count = 0;
        for (var controller : List.of(MedicineController.class, PharmacyController.class)) {
            for (var method : controller.getDeclaredMethods()) {
                if (method.isAnnotationPresent(PostMapping.class) || method.isAnnotationPresent(PutMapping.class)) {
                    var guard = method.getAnnotation(AntiRepeat.class);
                    assertNotNull(guard);
                    assertTrue(method.getParameters()[0].isNamePresent());
                    if (controller == PharmacyController.class) {
                        assertEquals("pharmacy_" + method.getName(), guard.biz());
                        assertEquals("#rxId", guard.key());
                    } else {
                        assertEquals(method.getName().equals("create") ? "#form.drugCode" : "#drugId", guard.key());
                    }
                    count++;
                }
            }
        }
        assertEquals(6, count);
    }
}
