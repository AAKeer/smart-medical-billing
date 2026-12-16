package cn.edu.hebeu.smbp.service.impl.m5;

import cn.edu.hebeu.smbp.dto.m5.MedicineSearchQuery;
import cn.edu.hebeu.smbp.task.MedicineWarningTask;

import cn.edu.hebeu.smbp.entity.Medicine;
import cn.edu.hebeu.smbp.mapper.MedicineMapper;
import cn.edu.hebeu.smbp.mapper.MedicineStockLogMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MedicineReadServiceTest {
    private final MedicineMapper drugs = mock(MedicineMapper.class);
    private final MedicineReadService read = new MedicineReadService(drugs, mock(MedicineStockLogMapper.class));

    @Test
    void doctorOnlySeesAvailableDrugs() {
        when(drugs.selectPage(any(), any())).thenReturn(new Page<Medicine>(1, 10));
        var query = new MedicineSearchQuery();
        query.setDrugName("样品");
        assertEquals(10, read.search(query, true).getPageSize());
        var filter = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(drugs).selectPage(any(), filter.capture());
        String sql = filter.getValue().getSqlSegment();
        assertTrue(sql.contains("drug_name LIKE") && sql.contains("status =")
                && sql.contains("expiry_date >= CURDATE()") && sql.contains("stock_qty >"));
        assertFalse(filter.getValue().getSqlSelect().contains("purchase_price"));
    }

    @Test
    void scanUsesAllThreeWarningConditions() {
        new MedicineWarningTask(read).scan();
        var filters = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(drugs, times(3)).selectList(filters.capture());
        assertTrue(filters.getAllValues().get(0).getSqlSegment().contains("stock_qty < min_stock"));
        assertTrue(filters.getAllValues().get(1).getSqlSegment().contains("stock_qty > max_stock"));
        assertTrue(filters.getValue().getSqlSegment().contains("expiry_date <= DATE_ADD(CURDATE(), INTERVAL 30 DAY)"));
        verifyNoMoreInteractions(drugs);
    }

    @Test
    void failedScanDoesNotPreventNextRun() {
        when(drugs.selectList(any())).thenThrow(new IllegalStateException()).thenReturn(java.util.List.of());
        var task = new MedicineWarningTask(read);
        assertDoesNotThrow(task::scan);
        task.scan();
        verify(drugs, times(4)).selectList(any());
    }
}
