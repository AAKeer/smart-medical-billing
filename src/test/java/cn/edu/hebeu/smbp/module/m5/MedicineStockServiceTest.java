package cn.edu.hebeu.smbp.module.m5;

import cn.edu.hebeu.smbp.api.m5.StockChangeItemDTO;
import cn.edu.hebeu.smbp.common.constant.BizStatus;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.Medicine;
import cn.edu.hebeu.smbp.entity.MedicineStockLog;
import cn.edu.hebeu.smbp.mapper.MedicineMapper;
import cn.edu.hebeu.smbp.mapper.MedicineStockLogMapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.StockChangeType.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MedicineStockServiceTest {
    private final MedicineMapper drugs = mock(MedicineMapper.class);
    private final MedicineStockLogMapper logs = mock(MedicineStockLogMapper.class);
    private final MedicineStockServiceImpl service = new MedicineStockServiceImpl(drugs, logs);
    private final List<StockChangeItemDTO> items = List.of(new StockChangeItemDTO(2L, 3));

    static Medicine drug(long id, int stock) {
        Medicine drug = new Medicine();
        drug.setDrugId(id);
        drug.setStockQty(stock);
        drug.setStatus(BizStatus.ENABLE);
        drug.setExpiryDate(LocalDate.now());
        return drug;
    }

    @Test
    void deductsInOrderAndMergesDuplicates() {
        when(drugs.selectOne(any())).thenReturn(drug(2, 6), drug(9, 8));
        when(drugs.update(isNull(), any())).thenReturn(1);
        when(drugs.selectById(2L)).thenReturn(drug(2, 3));
        when(drugs.selectById(9L)).thenReturn(drug(9, 2));
        when(logs.insert(any(MedicineStockLog.class))).thenReturn(1);
        service.deductStockForRx(5L, List.of(new StockChangeItemDTO(9L, 2),
                items.get(0), new StockChangeItemDTO(9L, 4)), 7L);

        var changes = ArgumentCaptor.forClass(MedicineStockLog.class);
        verify(logs, times(2)).insert(changes.capture());
        var first = changes.getAllValues().get(0);
        assertEquals(2L, first.getDrugId());
        assertEquals(-3, first.getChangeQty());
        assertEquals(3, first.getStockAfter());
        assertEquals(RX_DEDUCT, first.getChangeType());
        assertEquals(5L, first.getRxId());
        assertEquals(7L, first.getOperatorId());
        assertEquals(9L, changes.getValue().getDrugId());
        assertEquals(-6, changes.getValue().getChangeQty());
    }

    @Test
    void zeroRowsMeansInsufficientAndNoLog() {
        when(drugs.selectOne(any())).thenReturn(drug(2, 2));
        assertEquals(RESOURCE_INSUFFICIENT, assertThrows(BizException.class,
                () -> service.deductStockForRx(5L, items, 7L)).getErrorCode());
        var update = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(drugs).update(isNull(), update.capture());
        String sql = update.getValue().getSqlSegment();
        assertTrue(sql.contains("status =") && sql.contains("expiry_date >= CURDATE()")
                && sql.contains("stock_qty >=") && sql.contains("drug_id ="));
        assertTrue(update.getValue().getSqlSet().contains("stock_qty -"));
        verifyNoInteractions(logs);
    }

    @Test
    void rejectsUnavailableOrMissingBeforeUpdate() {
        Medicine expired = drug(2, 10);
        expired.setExpiryDate(LocalDate.now().minusDays(1));
        Medicine disabled = drug(2, 10);
        disabled.setStatus(BizStatus.DISABLE);
        when(drugs.selectOne(any())).thenReturn(expired, disabled, null);
        for (var code : List.of(BIZ_STATUS_INVALID, BIZ_STATUS_INVALID, NOT_FOUND)) {
            assertEquals(code, assertThrows(BizException.class,
                    () -> service.deductStockForRx(5L, items, 7L)).getErrorCode());
        }
        verify(drugs, never()).update(isNull(), any());
        verifyNoInteractions(logs);
    }

    @Test
    void restoresWithSystemOperator() {
        when(drugs.update(isNull(), any())).thenReturn(1);
        when(drugs.selectById(2L)).thenReturn(drug(2, 8));
        when(logs.insert(any(MedicineStockLog.class))).thenReturn(1);
        service.restoreStockForRx(5L, items, null, "超时");
        var change = ArgumentCaptor.forClass(MedicineStockLog.class);
        verify(logs).insert(change.capture());
        var log = change.getValue();
        assertEquals(RX_RESTORE, log.getChangeType());
        assertEquals(3, log.getChangeQty());
        assertEquals(8, log.getStockAfter());
        assertEquals(5L, log.getRxId());
        assertNull(log.getOperatorId());
        assertEquals("超时", log.getRemark());
    }

    @Test
    void rejectsInvalidOrderBeforeWriting() {
        assertThrows(BizException.class, () -> service.restoreStockForRx(null, items, null, null));
        assertThrows(BizException.class, () -> service.deductStockForRx(5L, List.of(), 7L));
        assertThrows(BizException.class, () -> service.restoreStockForRx(5L,
                List.of(items.get(0), new StockChangeItemDTO(9L, 0)), null, null));
        verifyNoInteractions(drugs, logs);
    }

    @Test
    void snapshotAndMissingRestore() {
        when(drugs.selectById(2L)).thenReturn(drug(2, 8));
        assertEquals(8, service.getMedicineSnapshot(2L).getStockQty());
        assertEquals(NOT_FOUND, assertThrows(BizException.class,
                () -> service.getMedicineSnapshot(9L)).getErrorCode());
        assertEquals(NOT_FOUND, assertThrows(BizException.class,
                () -> service.restoreStockForRx(5L, items, null, null)).getErrorCode());
        verifyNoInteractions(logs);
    }
}
