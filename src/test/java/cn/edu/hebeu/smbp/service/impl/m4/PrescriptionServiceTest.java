package cn.edu.hebeu.smbp.service.impl.m4;

import cn.edu.hebeu.smbp.dto.m4.ConsultForm.*;
import cn.edu.hebeu.smbp.dto.m5.*;
import cn.edu.hebeu.smbp.service.m5.*;
import cn.edu.hebeu.smbp.task.PrescriptionExpireTask;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import cn.edu.hebeu.smbp.mapper.m4.ConsultReadMapper;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PrescriptionServiceTest {
    MedicalRecordService records = mock();
    PrescriptionMapper rx = mock();
    PrescriptionItemMapper items = mock();
    MedicineQueryApi medicines = mock();
    MedicineStockApi stock = mock();
    PrescriptionService service = new PrescriptionService(records, rx, items, medicines, stock);
    List<Drug> drugs = List.of(new Drug(5L, 2, "每日一次"), new Drug(2L, 1, "每日两次"));

    MedicineSnapshot available() {
        var med = new MedicineSnapshot();
        med.setStatus(1);
        med.setStockQty(5);
        med.setExpiryDate(LocalDate.now());
        med.setRetailPrice(new BigDecimal("3.15"));
        when(medicines.getMedicineSnapshot(anyLong())).thenReturn(med);
        when(rx.insert(any(Prescription.class))).thenAnswer(call -> {
            call.<Prescription>getArgument(0).setRxId(33L);
            return 1;
        });
        when(items.insert(any(PrescriptionItem.class))).thenReturn(1);
        return med;
    }

    @Test
    void sortedQuoteThenHeaderAndLinesBeforeStock() {
        available();
        var record = new MedicalRecord();
        record.setIsLocked(0);
        when(records.lockOwned(4L, 8L)).thenReturn(record);
        var result = service.createPrescription(new Rx(4L, drugs), 8L);
        assertEquals(new BigDecimal("9.45"), result.getTotalAmount());
        assertTrue(result.getExpireAt().isAfter(LocalDateTime.now().plusHours(23)));
        assertTrue(result.getRxNo().startsWith("RX"));
        var order = inOrder(medicines, rx, items, stock);
        order.verify(medicines).getMedicineSnapshot(2L);
        order.verify(medicines).getMedicineSnapshot(5L);
        order.verify(rx).insert(result);
        order.verify(items).insert(argThat((PrescriptionItem i) -> i.getRxId() == 33 && i.getDrugId() == 2));
        order.verify(items).insert(argThat((PrescriptionItem i) -> i.getRxId() == 33 && i.getDrugId() == 5));
        order.verify(stock).deductStockForRx(33L,
                List.of(new StockChangeItemDTO(2L, 1), new StockChangeItemDTO(5L, 2)), 8L);
    }

    @Test
    void rejectedNeedsRefundBeforeReissueOnLockedRecord() {
        available();
        var old = new Prescription();
        old.setRecordId(4L);
        old.setStatus(3);
        when(rx.selectOne(any())).thenReturn(old);
        var record = new MedicalRecord();
        record.setIsLocked(1);
        when(records.lockOwned(4L, 8L)).thenReturn(record);
        assertThrows(BizException.class, () -> service.createPrescription(new Rx(4L, drugs), 8L));
        assertThrows(BizException.class, () -> service.reissuePrescription(9L, new Reissue(drugs), 8L));
        verifyNoInteractions(stock);
        old.setStatus(4);
        assertEquals(4L, service.reissuePrescription(9L, new Reissue(drugs), 8L).getRecordId());
        verify(stock).deductStockForRx(eq(33L), anyList(), eq(8L));
        verifyNoMoreInteractions(stock);
    }

    @Test
    void expiredMedicineStopsBeforeInsert() {
        available().setExpiryDate(LocalDate.now().minusDays(1));
        var record = new MedicalRecord();
        record.setIsLocked(0);
        when(records.lockOwned(4L, 8L)).thenReturn(record);
        assertThrows(BizException.class, () -> service.createPrescription(new Rx(4L, drugs), 8L));
        verifyNoInteractions(rx, items, stock);
    }

    @Test
    void onlySuccessfulExpiryRestoresWithNullOperator() {
        when(rx.update(isNull(), any())).thenReturn(1, 0);
        var item = new PrescriptionItem();
        item.setDrugId(3L);
        item.setQuantity(2);
        when(items.selectList(any())).thenReturn(List.of(item));
        service.expire(7L);
        service.expire(7L);
        var order = inOrder(rx, items, stock);
        order.verify(rx).update(isNull(), argThat(q -> q.getSqlSegment().contains("expire_at < NOW()")));
        order.verify(items).selectList(argThat(q -> q.getSqlSegment().contains("ORDER BY drug_id ASC")));
        order.verify(stock).restoreStockForRx(eq(7L), eq(List.of(new StockChangeItemDTO(3L, 2))), isNull(), anyString());
        verifyNoMoreInteractions(stock);
    }

    @Test
    void doctorVoidLocksThenRestoresWithEmployee() {
        var row = new Prescription();
        row.setStatus(0);
        row.setRecordId(4L);
        when(rx.selectOne(any())).thenReturn(row);
        when(rx.update(isNull(), any())).thenReturn(1);
        service.voidUnpaidRx(7L, 8L);
        var order = inOrder(rx, records, stock);
        order.verify(rx).selectOne(argThat(q -> q.getSqlSegment().contains("FOR UPDATE")));
        order.verify(records).lockOwned(4L, 8L);
        order.verify(rx).update(isNull(), any());
        order.verify(stock).restoreStockForRx(eq(7L), any(), eq(8L), anyString());
    }

    @Test
    void failedRowDoesNotStopTask() {
        PrescriptionService proxy = mock();
        when(proxy.expiredIds()).thenReturn(List.of(2L, 3L));
        doThrow(IllegalStateException.class).when(proxy).expire(2L);
        new PrescriptionExpireTask(proxy).recycle();
        verify(proxy).expire(3L);
    }
}
