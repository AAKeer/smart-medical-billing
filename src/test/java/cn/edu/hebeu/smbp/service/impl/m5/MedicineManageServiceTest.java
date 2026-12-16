package cn.edu.hebeu.smbp.service.impl.m5;

import cn.edu.hebeu.smbp.dto.m5.MedicineForm;

import cn.edu.hebeu.smbp.service.m4.PrescriptionPharmacyApi;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.Medicine;
import cn.edu.hebeu.smbp.entity.MedicineStockLog;
import cn.edu.hebeu.smbp.mapper.MedicineMapper;
import cn.edu.hebeu.smbp.mapper.MedicineStockLogMapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.StockChangeType.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.service.impl.m5.MedicineStockServiceTest.drug;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MedicineManageServiceTest {
    private final MedicineMapper drugs = mock(MedicineMapper.class);
    private final MedicineStockLogMapper logs = mock(MedicineStockLogMapper.class);
    private final PrescriptionPharmacyApi rx = mock(PrescriptionPharmacyApi.class);
    private final MedicineManageServiceImpl service = new MedicineManageServiceImpl(drugs, logs, rx);
    private final LocalDate tomorrow = LocalDate.now().plusDays(1);

    private MedicineForm.Create form() {
        MedicineForm.Create form = new MedicineForm.Create();
        form.setDrugCode("A01");
        form.setDrugName("样品");
        form.setUnit("盒");
        form.setCategory("分类");
        form.setSpec("10片");
        form.setSupplierName("供应商");
        form.setExpiryDate(tomorrow);
        form.setPurchasePrice(BigDecimal.ONE);
        form.setRetailPrice(new BigDecimal("1.005"));
        form.setStockQty(3);
        return form;
    }

    private MedicineStockLog logged() {
        var captor = ArgumentCaptor.forClass(MedicineStockLog.class);
        verify(logs).insert(captor.capture());
        MedicineStockLog log = captor.getValue();
        assertNull(log.getRxId());
        assertEquals(7L, log.getOperatorId());
        assertEquals(2L, log.getDrugId());
        return log;
    }

    @Test
    void initialStockAndRounding() {
        when(drugs.insert(any(Medicine.class))).thenAnswer(call -> {
            Medicine drug = call.getArgument(0);
            assertEquals(new BigDecimal("1.01"), drug.getRetailPrice());
            drug.setDrugId(2L);
            return 1;
        });
        when(logs.insert(any(MedicineStockLog.class))).thenReturn(1);
        assertEquals(2L, service.create(form(), 7L));
        var log = logged();
        assertEquals(INBOUND, log.getChangeType());
        assertEquals(3, log.getChangeQty());
        assertEquals(3, log.getStockAfter());
    }

    @Test
    void rejectsInvalidLimits() {
        var invalid = form();
        invalid.setMaxStock(0);
        assertEquals(BIZ_RULE_INVALID, assertThrows(BizException.class,
                () -> service.create(invalid, 7L)).getErrorCode());
        verify(drugs, never()).insert(any(Medicine.class));
    }

    @Test
    void duplicateCodePropagatesWithoutPrecheck() {
        var conflict = new DuplicateKeyException("uk_drug_code");
        when(drugs.insert(any(Medicine.class))).thenThrow(conflict);
        when(drugs.selectOne(any())).thenReturn(drug(2, 0));
        when(drugs.updateById(any(Medicine.class))).thenThrow(conflict);

        assertSame(conflict, assertThrows(DuplicateKeyException.class, () -> service.create(form(), 7L)));
        assertSame(conflict, assertThrows(DuplicateKeyException.class, () -> service.update(2L, form())));
        verify(drugs, never()).selectCount(any());
        verifyNoInteractions(logs);
    }

    @Test
    void expiryBlockedForBothOperationsWithStockOrUnfinishedRx() {
        when(drugs.selectOne(any())).thenReturn(drug(2, 1), drug(2, 1), drug(2, 0), drug(2, 0));
        when(rx.hasUnfinishedRxForDrug(2L)).thenReturn(true);
        var inbound = new MedicineForm.Inbound(1, tomorrow, null, null, null);
        for (int i = 0; i < 2; i++) {
            assertEquals(BIZ_RULE_INVALID, assertThrows(BizException.class,
                    () -> service.update(2L, form())).getErrorCode());
            assertEquals(BIZ_RULE_INVALID, assertThrows(BizException.class,
                    () -> service.inbound(2L, inbound, 7L)).getErrorCode());
        }
        verify(rx, times(2)).hasUnfinishedRxForDrug(2L);
        verify(drugs, never()).updateById(any(Medicine.class));
        verify(drugs, never()).update(isNull(), any());
        verifyNoInteractions(logs);
    }

    @Test
    void emptyAndFinishedAllowsNewExpiryWithoutOverwritingStock() {
        when(drugs.selectOne(any())).thenReturn(drug(2, 0));
        when(drugs.updateById(any(Medicine.class))).thenReturn(1);
        service.update(2L, form());
        verify(rx).hasUnfinishedRxForDrug(2L);
        var saved = ArgumentCaptor.forClass(Medicine.class);
        verify(drugs).updateById(saved.capture());
        assertEquals(tomorrow, saved.getValue().getExpiryDate());
        assertNull(saved.getValue().getStockQty());
    }

    @Test
    void inboundResetsEmptyBatch() {
        when(drugs.selectOne(any())).thenReturn(drug(2, 0));
        when(drugs.update(isNull(), any())).thenReturn(1);
        when(logs.insert(any(MedicineStockLog.class))).thenReturn(1);
        service.inbound(2L, new MedicineForm.Inbound(4, tomorrow, BigDecimal.TEN, "供应商", "入库"), 7L);
        verify(rx).hasUnfinishedRxForDrug(2L);
        var update = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(drugs).update(isNull(), update.capture());
        assertTrue(update.getValue().getSqlSet().contains("expiry_date"));
        var log = logged();
        assertEquals(INBOUND, log.getChangeType());
        assertEquals(4, log.getStockAfter());
    }

    @Test
    void sameBatchPermitsRestock() {
        when(drugs.selectOne(any())).thenReturn(drug(2, 1));
        when(drugs.update(isNull(), any())).thenReturn(1);
        when(logs.insert(any(MedicineStockLog.class))).thenReturn(1);
        service.inbound(2L, new MedicineForm.Inbound(4, LocalDate.now(), null, null, null), 7L);
        verifyNoInteractions(rx);
        assertEquals(5, logged().getStockAfter());
    }

    @Test
    void rejectsUnchangedStock() {
        when(drugs.selectOne(any())).thenReturn(drug(2, 3));
        var adjust = new MedicineForm.Adjust(3, null);
        assertEquals(BIZ_RULE_INVALID, assertThrows(BizException.class,
                () -> service.adjust(2L, adjust, 7L)).getErrorCode());
        verify(drugs, never()).update(isNull(), any());
        verifyNoInteractions(logs);
    }

    @Test
    void stocktakeChecksRowsBeforeLogging() {
        when(drugs.selectOne(any())).thenReturn(drug(2, 3));
        when(drugs.update(isNull(), any())).thenReturn(0, 1);
        when(logs.insert(any(MedicineStockLog.class))).thenReturn(1);
        var adjust = new MedicineForm.Adjust(1, "盘亏");
        assertEquals(CONCURRENT_CONFLICT, assertThrows(BizException.class,
                () -> service.adjust(2L, adjust, 7L)).getErrorCode());
        verifyNoInteractions(logs);
        service.adjust(2L, adjust, 7L);
        var log = logged();
        assertEquals(STOCKTAKE, log.getChangeType());
        assertEquals(-2, log.getChangeQty());
        assertEquals(1, log.getStockAfter());
    }
}
