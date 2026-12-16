package cn.edu.hebeu.smbp.service.impl.m4;

import cn.edu.hebeu.smbp.dto.m4.*;
import cn.edu.hebeu.smbp.vo.m4.*;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDateTime;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import cn.edu.hebeu.smbp.mapper.m4.ConsultReadMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ConsultContractsTest {
    PrescriptionMapper rx = mock();
    ConsultReadMapper reads = mock();
    ExamOrderMapper exams = mock();
    PrescriptionPharmacyFacadeImpl pharmacy = new PrescriptionPharmacyFacadeImpl(rx, reads);
    ConsultBillingService billing = new ConsultBillingService(rx, exams, reads);

    @Test
    void lockBeforeReviewAndRefund() {
        var row = new Prescription();
        row.setStatus(1);
        when(rx.selectOne(argThat(q -> q.getSqlSegment().endsWith("FOR UPDATE")))).thenReturn(row);
        when(rx.update(isNull(), any())).thenReturn(1);
        var items = List.of(new RxItemSnapshotDTO());
        when(reads.items(7L)).thenReturn(items);
        assertEquals(items, pharmacy.getRxForPharmacy(7L).getItems());
        pharmacy.rejectRxForModify(7L, 2L, "剂量过大");
        row.setStatus(3);
        assertEquals(items, billing.markRxRefunded(7L).getRestoreItems());
        var order = inOrder(rx, reads);
        order.verify(rx).selectOne(any());
        order.verify(reads).items(7L);
        order.verify(rx).selectOne(any());
        order.verify(rx).update(isNull(), any());
        order.verify(rx).selectOne(any());
        order.verify(rx).update(isNull(), any());
        order.verify(reads).items(7L);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void rejectionLogsOnlyBusinessIds(CapturedOutput output) {
        var row = new Prescription();
        row.setStatus(1);
        when(rx.selectOne(any())).thenReturn(row);
        when(rx.update(isNull(), any())).thenReturn(1);
        pharmacy.rejectRxForModify(7L, 2L, "privateReviewText");
        assertTrue(output.getAll().contains("rxId=7 pharmacistEmpId=2"));
        assertFalse(output.getAll().contains("privateReviewText"));
    }

    @Test
    void rejectionStillRequiresReasonBeforeLocking() {
        for (String reason : new String[]{null, "", "  "}) {
            var error = assertThrows(BizException.class, () -> pharmacy.rejectRxForModify(7L, 2L, reason));
            assertEquals(1001, error.getErrorCode().getCode());
        }
        verifyNoInteractions(rx);
    }

    @Test
    void dispensedCannotBeRejectedOrRefunded() {
        var row = new Prescription();
        row.setStatus(2);
        when(rx.selectOne(any())).thenReturn(row);
        assertThrows(BizException.class, () -> pharmacy.rejectRxForModify(7L, 2L, "退回"));
        assertThrows(BizException.class, () -> billing.markRxRefunded(7L));
        verify(rx, never()).update(isNull(), any());
    }

    @Test
    void expiredCannotSettleAndLostUpdatesConflict() {
        var snapshot = new PrescriptionBillingSnapshot();
        snapshot.setStatus(0);
        snapshot.setExpireAt(LocalDateTime.now().minusMinutes(1));
        when(reads.rxBilling(5L)).thenReturn(snapshot);
        assertEquals(2004, assertThrows(BizException.class,
                () -> billing.getUnpaidRxForBilling(5L)).getErrorCode().getCode());
        assertEquals(1006, assertThrows(BizException.class, () -> billing.markRxPaid(5L)).getErrorCode().getCode());
        verify(rx).update(isNull(), argThat(q -> q.getSqlSegment().contains("expire_at > NOW()")));
        assertThrows(BizException.class, () -> billing.markExamRefunded(3L));
        assertThrows(BizException.class, () -> pharmacy.markRxDispensed(7L, 2L));
    }

    @Test
    void queueMasksNames() {
        var row = new PaidPrescriptionVO();
        row.setFullName("张小明");
        row.setDoctorName("王五");
        var page = new Page<PaidPrescriptionVO>(1, 10, 1);
        page.setRecords(List.of(row));
        when(reads.pending(any(), isNull())).thenReturn(page);
        assertEquals(1, pharmacy.listPaidRxForDispense(1, 10, null).getTotal());
        assertEquals("张*明", row.getFullName());
        assertEquals("王*", row.getDoctorName());
    }

    @Test
    void auditMasksPrescriptionAndExamDetails() {
        var audit = new ConsultAuditReadService(reads);
        for (int type : List.of(2, 3)) {
            var detail = new ReadonlyConsultDetailVO();
            detail.setMaskedPatientName("张小明");
            when(reads.audit(type, 6L)).thenReturn(detail);
            assertEquals("张*明", audit.getReadonlyConsultDetail(type, 6L).getMaskedPatientName());
            assertEquals(type, detail.getBizType());
        }
        verify(reads).items(6L);
    }

    @Test
    void registrationAndUnknownTypesAreRejectedBeforeQuery() {
        var audit = new ConsultAuditReadService(reads);
        for (int type : List.of(1, 0, -1, 4)) {
            var error = assertThrows(BizException.class, () -> audit.getReadonlyConsultDetail(type, 6L));
            assertEquals(1001, error.getErrorCode().getCode());
        }
        verifyNoInteractions(reads);
    }
}
