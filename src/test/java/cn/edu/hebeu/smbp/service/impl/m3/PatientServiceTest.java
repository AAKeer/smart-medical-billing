package cn.edu.hebeu.smbp.service.impl.m3;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.dto.m3.PatientQuery;
import cn.edu.hebeu.smbp.dto.m3.PatientRequests.*;
import cn.edu.hebeu.smbp.entity.Patient;
import cn.edu.hebeu.smbp.mapper.PatientMapper;
import cn.edu.hebeu.smbp.service.m1.AccountProvisionApi;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PatientServiceTest {
    final PatientMapper mapper = mock(PatientMapper.class);
    final AccountProvisionApi accounts = mock(AccountProvisionApi.class);
    final PatientService service = new PatientService(mapper, accounts);

    @Test
    void registerAndWindowSharePhoneButOnlyRegisterCreatesAccount() {
        Register req = new Register();
        req.setUsername("test");
        req.setPassword("secret");
        req.setPhone("13800001111");
        when(accounts.createPatientAccount("test", "secret")).thenReturn(8L);
        service.register(req);
        service.create(req);
        verify(mapper).insert(argThat((Patient p) -> Long.valueOf(8).equals(p.getUserId())));
        verify(mapper).insert(argThat((Patient p) -> p.getUserId() == null));
        verify(accounts).createPatientAccount("test", "secret");
        verifyNoMoreInteractions(mapper, accounts);
    }

    @Test
    void lockBeforeBindingAndRejectRebind() {
        Patient patient = new Patient();
        when(mapper.selectOne(any())).thenReturn(patient);
        when(mapper.updateById(any(Patient.class))).thenReturn(1);
        Account account = new Account("test", "secret");
        when(accounts.createPatientAccount("test", "secret")).thenReturn(7L);
        service.bind(1L, account);
        verify(mapper).updateById(argThat((Patient p) -> p.getPatientId() == 1 && p.getUserId() == 7));
        patient.setUserId(7L);
        assertThrows(BizException.class, () -> service.bind(1L, account));
        verify(accounts).createPatientAccount("test", "secret");
    }

    @Test
    void maskBothDetailAndSearch() {
        Patient patient = new Patient();
        patient.setFullName("张小明");
        patient.setPhone("13800001111");
        patient.setIdCard("110000200001011234");
        when(mapper.selectById(1L)).thenReturn(patient);
        Page<Patient> page = new Page<>(1, 10, 1);
        page.setRecords(List.of(patient));
        when(mapper.selectPage(any(Page.class), any())).thenReturn(page);
        var detail = service.detail(1L);
        assertEquals("张*明", detail.fullName());
        assertEquals("138****1111", detail.phone());
        assertEquals("110***********1234", detail.idCard());
        assertEquals(detail, service.search(new PatientQuery()).getRecords().get(0));
        assertThrows(BizException.class, () -> service.detail(2L));
    }

    @Test
    void insuranceUpdateLeavesOriginalNameAndPhoneOutOfSetClause() {
        Profile req = new Profile();
        req.setInsuranceType(2);
        when(mapper.update(isNull(), any())).thenAnswer(inv -> {
            UpdateWrapper<Patient> changes = inv.getArgument(1);
            assertTrue(changes.getSqlSegment().contains("patient_id"));
            assertTrue(changes.getParamNameValuePairs().containsValue(7L));
            assertTrue(changes.getParamNameValuePairs().containsValue(2));
            assertTrue(changes.getSqlSet().startsWith("insurance_type="));
            assertFalse(changes.getSqlSet().contains(","));
            return 1;
        });
        service.update(7L, req);
        verify(mapper).update(isNull(), any());
    }

    @Test
    void emptyUpdatePreservesExistingRecordAndChecksPatientExists() {
        when(mapper.selectById(7L)).thenReturn(new Patient());
        service.update(7L, new Profile());
        assertThrows(BizException.class, () -> service.update(8L, new Profile()));
        verify(mapper, never()).update(isNull(), any());
    }

    @Test
    void contactOnlyWritesPhone() {
        when(mapper.updateById(any(Patient.class))).thenReturn(1);
        service.contact(2L, "13800001111");
        verify(mapper).updateById(argThat((Patient p) -> p.getPatientId() == 2 && p.getInsuranceType() == null
                && p.getUserId() == null && p.getIdCard() == null && "13800001111".equals(p.getPhone())));
    }
}
