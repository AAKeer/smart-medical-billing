package cn.edu.hebeu.smbp.service.impl.m4;

import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.dto.m2.MedicalItemSnapshot;
import cn.edu.hebeu.smbp.dto.m3.RegistrationSnapshot;
import cn.edu.hebeu.smbp.dto.m4.ConsultForm.*;
import cn.edu.hebeu.smbp.service.m2.BaseDataQueryApi;
import cn.edu.hebeu.smbp.service.m3.RegistrationConsultApi;
import java.math.BigDecimal;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import cn.edu.hebeu.smbp.mapper.m4.ConsultReadMapper;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VisitServiceTest {
    RegistrationConsultApi registrations = mock();
    MedicalRecordMapper records = mock();
    ExamOrderMapper exams = mock();
    BaseDataQueryApi data = mock();
    MedicalRecordService service = new MedicalRecordService(registrations, records, exams, mock(), mock());
    ExamOrderService orders = new ExamOrderService(service, data, exams);

    MedicalRecord draft() {
        var reg = new RegistrationSnapshot();
        reg.setDoctorId(2L);
        reg.setPatientId(3L);
        reg.setFullName("王晓华");
        when(registrations.getRegBasic(1L)).thenReturn(reg);
        when(records.insert(any(MedicalRecord.class))).thenReturn(1);
        var record = service.startVisit(1L, 2L);
        record.setRecordId(9L);
        when(records.selectOne(any())).thenReturn(record);
        return record;
    }

    @Test
    void startOnceSaveThenFinish() {
        var record = draft();
        assertEquals("", record.getChiefComplaint());
        assertEquals("", record.getDiagnosis());
        assertEquals(0, record.getIsLocked());
        assertSame(record, service.startVisit(1L, 2L));
        verify(registrations).startVisit(1L, 2L);
        assertThrows(BizException.class, () -> service.finishVisit(1L, 2L));
        when(records.update(isNull(), any())).thenReturn(1);
        var form = new Draft("咳嗽", "感冒", "休息");
        service.saveMedicalRecord(1L, 2L, form);
        record.setChiefComplaint(form.chiefComplaint());
        record.setDiagnosis(form.diagnosis());
        service.finishVisit(1L, 2L);
        record.setIsLocked(1);
        assertThrows(BizException.class, () -> service.saveMedicalRecord(1L, 2L, form));
        verify(records, times(2)).update(isNull(), argThat(q -> q.getSqlSegment().contains("is_locked")));
    }

    @Test
    void ownershipAndMask() {
        draft();
        for (String role : List.of("DOCTOR", "PATIENT")) {
            var stranger = new LoginUser(7L, "test", role, 4L, 5L);
            assertEquals(2002, assertThrows(BizException.class,
                    () -> service.detail(1L, stranger)).getErrorCode().getCode());
        }
        assertEquals(2002, assertThrows(BizException.class, () -> service.finishVisit(1L, 4L)).getErrorCode().getCode());
        assertEquals("王*华", service.detail(1L, new LoginUser(7L, "p", "PATIENT", null, 3L)).maskedPatientName());
    }

    @Test
    void oneOrderPerItemAndOnlyPaidCanExecute() {
        draft();
        var snapshot = new MedicalItemSnapshot();
        snapshot.setUnitPrice(new BigDecimal("1.23"));
        when(data.getActiveItemSnapshot(anyLong())).thenReturn(snapshot);
        when(exams.insert(any(ExamOrder.class))).thenReturn(1);
        var result = orders.createExamOrders(new Exams(9L, List.of(new ExamItem(4L, 2), new ExamItem(5L, 1))), 2L);
        assertEquals(2, result.size());
        assertNotEquals(result.get(0).getExamNo(), result.get(1).getExamNo());
        assertEquals(new BigDecimal("2.46"), result.get(0).getTotalAmount());
        when(exams.selectById(6L)).thenReturn(result.get(0));
        var form = new ExamResult("正常");
        assertThrows(BizException.class, () -> orders.submitExamResult(6L, 2L, form));
        result.get(0).setStatus(1);
        when(exams.update(isNull(), any())).thenReturn(1);
        orders.submitExamResult(6L, 2L, form);
        verify(exams).update(isNull(), argThat(q -> q.getSqlSegment().contains("status")));
    }
}
