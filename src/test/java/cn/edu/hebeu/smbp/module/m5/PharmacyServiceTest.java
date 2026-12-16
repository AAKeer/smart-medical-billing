package cn.edu.hebeu.smbp.module.m5;

import cn.edu.hebeu.smbp.api.m4.PaidPrescriptionVO;
import cn.edu.hebeu.smbp.api.m4.PrescriptionDispenseSnapshot;
import cn.edu.hebeu.smbp.api.m4.PrescriptionPharmacyApi;
import cn.edu.hebeu.smbp.api.m4.RxItemSnapshotDTO;
import cn.edu.hebeu.smbp.common.constant.BizStatus;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.result.PageQuery;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.mapper.MedicineMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.RxStatus.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.module.m5.MedicineStockServiceTest.drug;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PharmacyServiceTest {
    private final PrescriptionPharmacyApi rx = mock(PrescriptionPharmacyApi.class);
    private final MedicineMapper drugs = mock(MedicineMapper.class);
    private final PharmacyServiceImpl service = new PharmacyServiceImpl(rx, drugs);

    private PrescriptionDispenseSnapshot paid() {
        var snapshot = new PrescriptionDispenseSnapshot();
        snapshot.setStatus(PAID_WAIT_DISPENSE);
        snapshot.setRxId(5L);
        var first = new RxItemSnapshotDTO();
        first.setDrugId(9L);
        var second = new RxItemSnapshotDTO();
        second.setDrugId(2L);
        snapshot.setItems(List.of(first, second));
        when(rx.getRxForPharmacy(5L)).thenReturn(snapshot);
        return snapshot;
    }

    @Test
    void masksPendingNamesAndForwardsPage() {
        var row = new PaidPrescriptionVO();
        row.setFullName("张小明");
        row.setDoctorName("李华");
        when(rx.listPaidRxForDispense(2, 10, "RX")).thenReturn(PageResult.of(List.of(row), 11, 2, 10));
        PageQuery query = new PageQuery();
        query.setPageNum(2);
        var result = service.pending(query, "RX");
        assertEquals(11, result.getTotal());
        assertEquals("张*明", result.getRecords().get(0).getFullName());
        assertEquals("李*", result.getRecords().get(0).getDoctorName());
    }

    @Test
    void checksEveryMedicineAndOnlyMarksDispensed() {
        paid();
        when(drugs.selectOne(any())).thenReturn(drug(2, 0), drug(9, 0));
        service.dispense(5L, 7L);
        var order = inOrder(rx, drugs);
        order.verify(rx).getRxForPharmacy(5L);
        order.verify(drugs, times(2)).selectOne(any());
        order.verify(rx).markRxDispensed(5L, 7L);
        verifyNoMoreInteractions(drugs, rx);
    }

    @Test
    void rejectsExpiredOrDisabledEvenOnLastItem() {
        paid();
        var expired = drug(9, 1);
        expired.setExpiryDate(LocalDate.now().minusDays(1));
        var disabled = drug(9, 1);
        disabled.setStatus(BizStatus.DISABLE);
        when(drugs.selectOne(any())).thenReturn(drug(2, 1), expired, drug(2, 1), disabled);
        for (int i = 0; i < 2; i++) {
            assertEquals(BIZ_STATUS_INVALID, assertThrows(BizException.class,
                    () -> service.dispense(5L, 7L)).getErrorCode());
        }
        verify(rx, never()).markRxDispensed(any(), any());
    }

    @Test
    void rejectsWrongStatusAndEmptyItems() {
        var snapshot = paid();
        for (int status : List.of(UNPAID, DISPENSED, REJECTED_WAIT_REFUND, REFUNDED_OR_VOID)) {
            snapshot.setStatus(status);
            assertEquals(BIZ_STATUS_INVALID, assertThrows(BizException.class,
                    () -> service.dispense(5L, 7L)).getErrorCode());
        }
        snapshot.setStatus(PAID_WAIT_DISPENSE);
        snapshot.setItems(List.of());
        assertThrows(BizException.class, () -> service.dispense(5L, 7L));
        verifyNoInteractions(drugs);
        verify(rx, never()).markRxDispensed(any(), any());
    }

    @Test
    void onlyForwardsNonblankRejectionAndLeavesRestorationToRefund() {
        assertThrows(BizException.class, () -> service.reject(5L, 7L, "  "));
        verifyNoInteractions(rx);
        service.reject(5L, 7L, "用法需核实");
        verify(rx).rejectRxForModify(5L, 7L, "用法需核实");
        verifyNoMoreInteractions(rx);
        verifyNoInteractions(drugs);
    }
}
