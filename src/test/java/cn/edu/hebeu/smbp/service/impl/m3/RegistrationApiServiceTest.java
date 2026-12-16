package cn.edu.hebeu.smbp.service.impl.m3;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import cn.edu.hebeu.smbp.dto.m3.RegistrationBillingSnapshot;
import cn.edu.hebeu.smbp.dto.m3.RegistrationSnapshot;
import cn.edu.hebeu.smbp.entity.Registration;
import cn.edu.hebeu.smbp.mapper.RegistrationMapper;
import cn.edu.hebeu.smbp.mapper.m3.RegistrationReadMapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.RegStatus.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RegistrationApiServiceTest {
    final RegistrationMapper mapper = mock(RegistrationMapper.class);
    final RegistrationReadMapper reads = mock(RegistrationReadMapper.class);
    final RegistrationApiService service = new RegistrationApiService(mapper, reads);

    @Test
    void cannotPassAnotherDoctorsIdEvenWhenItMatchesSchedule() {
        var doctor = new LoginUser(1L, "tester", "DOCTOR", 8L, null);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(doctor, null, java.util.List.of()));
        try {
            assertEquals(ACCOUNT_DISABLED_OR_FORBIDDEN,
                    assertThrows(BizException.class, () -> service.startVisit(1L, 9L)).getErrorCode());
            verifyNoInteractions(reads, mapper);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void consultRejectsForeignDoctorAndFinishedVisit() {
        RegistrationSnapshot reg = new RegistrationSnapshot();
        reg.setDoctorId(9L);
        reg.setStatus(VISITED);
        when(reads.basic(1L)).thenReturn(reg);
        assertEquals(ACCOUNT_DISABLED_OR_FORBIDDEN,
                assertThrows(BizException.class, () -> service.startVisit(1L, 8L)).getErrorCode());
        assertEquals(BIZ_STATUS_INVALID,
                assertThrows(BizException.class, () -> service.startVisit(1L, 9L)).getErrorCode());
        assertSame(reg, service.getRegBasic(1L));
        verifyNoInteractions(mapper);
    }

    @Test
    void visitChecksScheduleEvenWhenStatusUnchanged() {
        RegistrationSnapshot reg = new RegistrationSnapshot();
        reg.setStatus(WAIT_VISIT);
        reg.setDoctorId(9L);
        reg.setScheduleId(88L);
        when(reads.basic(1L)).thenReturn(reg);
        when(mapper.update(isNull(), any())).thenReturn(0, 1);
        assertEquals(CONCURRENT_CONFLICT,
                assertThrows(BizException.class, () -> service.startVisit(1L, 9L)).getErrorCode());
        assertEquals(VISITED, service.startVisit(1L, 9L).getStatus());
        verify(mapper, times(2)).update(isNull(), argThat(w -> w.getSqlSegment().contains("schedule_id")));
    }

    @Test
    void billingRejectsMissingExpiredOrPaid() {
        assertEquals(NOT_FOUND, assertThrows(BizException.class, () -> service.getUnpaidRegForBilling(1L)).getErrorCode());
        RegistrationBillingSnapshot reg = new RegistrationBillingSnapshot();
        when(reads.billing(1L)).thenReturn(reg);
        reg.setStatus(UNPAID);
        reg.setPayExpireAt(LocalDateTime.now().minusSeconds(1));
        assertThrows(BizException.class, () -> service.getUnpaidRegForBilling(1L));
        reg.setPayExpireAt(LocalDateTime.now().plusMinutes(1));
        assertSame(reg, service.getUnpaidRegForBilling(1L));
        reg.setStatus(WAIT_VISIT);
        assertThrows(BizException.class, () -> service.getUnpaidRegForBilling(1L));
    }

    @Test
    void settlementRequiresStatusFeeAndDeadline() {
        when(mapper.update(isNull(), any())).thenAnswer(inv -> {
            UpdateWrapper<Registration> sql = inv.getArgument(1);
            String where = sql.getSqlSegment();
            assertTrue(where.contains("reg_fee") && where.contains("pay_expire_at > NOW()"));
            var values = sql.getParamNameValuePairs().values();
            assertTrue(values.contains(BigDecimal.TEN) && values.contains(UNPAID) && values.contains(WAIT_VISIT));
            return 1;
        });
        service.markRegPaid(7L, BigDecimal.TEN);
        assertThrows(BizException.class, () -> service.markRegPaid(7L, null));
    }

    @Test
    void refundOnlyFromPendingAndRejectFailedTransitions() {
        assertThrows(BizException.class, () -> service.markRegPaid(7L, BigDecimal.ONE));
        assertThrows(BizException.class, () -> service.markRegRefunded(7L));
        when(mapper.update(isNull(), any())).thenAnswer(inv -> {
            UpdateWrapper<Registration> sql = inv.getArgument(1);
            sql.getSqlSegment();
            var values = sql.getParamNameValuePairs().values();
            assertTrue(values.contains(CANCEL_WAIT_REFUND) && values.contains(CANCELLED));
            return 1;
        });
        service.markRegRefunded(7L);
    }
}
