package cn.edu.hebeu.smbp.service.impl.m7;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.dto.m7.AlertQuery;
import cn.edu.hebeu.smbp.dto.m7.ReviewRequest;
import cn.edu.hebeu.smbp.entity.InsuranceAuditAlert;
import cn.edu.hebeu.smbp.mapper.InsuranceAuditAlertMapper;
import cn.edu.hebeu.smbp.service.m4.ConsultAuditReadApi;
import cn.edu.hebeu.smbp.service.m6.BillingAuditReadApi;
import cn.edu.hebeu.smbp.vo.m4.ReadonlyConsultDetailVO;
import cn.edu.hebeu.smbp.vo.m6.AuditBillingContextVO;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuditAlertServiceTest {
    final InsuranceAuditAlertMapper alerts = mock();
    final BillingAuditReadApi billing = mock();
    final ConsultAuditReadApi consult = mock();
    final AuditAlertService service = new AuditAlertService(alerts, billing, consult);

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void consultOnlyForRxOrExam(int type) {
        var alert = new InsuranceAuditAlert();
        alert.setPayId(7L);
        when(alerts.selectById(5L)).thenReturn(alert);
        var context = new AuditBillingContextVO();
        context.setBizType(type);
        context.setBizId(13L);
        when(billing.loadAuditBillingContext(7L)).thenReturn(context);
        var detail = new ReadonlyConsultDetailVO();
        if (type != 1) {
            when(consult.getReadonlyConsultDetail(type, 13L)).thenReturn(detail);
        }
        var result = service.detail(5L);
        assertSame(context, result.billing());
        if (type == 1) {
            verifyNoInteractions(consult);
            assertNull(result.consult());
        } else {
            assertSame(detail, result.consult());
        }
    }

    @Test
    void pageFilters() {
        var query = new AlertQuery();
        query.setPayId(6L);
        query.setRiskType(4);
        query.setAuditStatus(0);
        when(alerts.selectPage(any(Page.class), any())).thenAnswer(call -> {
            String sql = call.getArgument(1, Wrapper.class).getSqlSegment();
            assertTrue(sql.contains("risk_type") && sql.contains("audit_status") && sql.contains("pay_id"));
            return call.getArgument(0);
        });
        assertEquals(10, service.page(query).getPageSize());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void blankRemarkFailsBeforeUpdate(String remark) {
        var error = assertThrows(BizException.class, () -> service.review(5L, new ReviewRequest(2, remark), 8L));
        assertEquals(ErrorCode.BIZ_RULE_INVALID, error.getErrorCode());
        assertEquals("审核备注不能为空", error.getMessage());
        verifyNoInteractions(alerts);
    }

    @Test
    void updateOnlyPendingAndDistinguishMissingFromConflict() {
        var request = new ReviewRequest(2, " 核实异常 ");
        when(alerts.update(isNull(), any(Wrapper.class))).thenReturn(1, 0, 0);
        service.review(5L, request, 8L);
        verify(alerts).update(isNull(), argThat(w -> {
            var update = (UpdateWrapper<InsuranceAuditAlert>) w;
            String where = update.getSqlSegment();
            String set = update.getSqlSet();
            return where.contains("alert_id =") && where.contains("audit_status =")
                    && set.contains("audited_at = NOW()") && set.contains("auditor_id")
                    && update.getParamNameValuePairs().values().containsAll(java.util.List.of(0, 5L, 8L, 2, "核实异常"));
        }));
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BizException.class, () -> service.detail(5L)).getErrorCode());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BizException.class, () -> service.review(5L, request, 8L)).getErrorCode());
        when(alerts.selectById(5L)).thenReturn(new InsuranceAuditAlert());
        assertEquals(ErrorCode.CONCURRENT_CONFLICT,
                assertThrows(BizException.class, () -> service.review(5L, request, 8L)).getErrorCode());
    }
}
