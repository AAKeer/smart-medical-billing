package cn.edu.hebeu.smbp.service.impl.m3;

import cn.edu.hebeu.smbp.entity.Registration;
import cn.edu.hebeu.smbp.mapper.RegistrationMapper;
import cn.edu.hebeu.smbp.service.m2.ScheduleSlotApi;
import cn.edu.hebeu.smbp.task.RegistrationTimeoutTask;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.util.List;

import static org.mockito.Mockito.*;

class RegistrationTimeoutTest {
    @EnableTransactionManagement
    static class Transactions {}

    final RegistrationMapper mapper = mock(RegistrationMapper.class);
    final ScheduleSlotApi slots = mock(ScheduleSlotApi.class);

    @Test
    void staleScanOrSecondWorkerCannotReleaseAgain() {
        var service = new RegistrationTimeoutService(mapper, slots);
        when(mapper.update(isNull(), any())).thenReturn(1, 0);
        service.expire(1L, 5L);
        service.expire(1L, 5L);
        verify(mapper, times(2)).update(isNull(), argThat(w -> w.getSqlSegment().contains("pay_expire_at <= NOW()")
                && w.getSqlSegment().contains("status") && w.getSqlSegment().contains("schedule_id")));
        verify(slots).releaseSlot(5L);
    }

    @Test
    void releaseFailureRollsBackOnlyThatRegistration() {
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        TransactionStatus first = mock(TransactionStatus.class);
        TransactionStatus second = mock(TransactionStatus.class);
        when(tx.getTransaction(any())).thenReturn(first, second);
        when(mapper.selectList(any())).thenReturn(List.of(row(1L, 5L), row(2L, 6L)));
        when(mapper.update(isNull(), any())).thenReturn(1);
        doThrow(new IllegalStateException()).when(slots).releaseSlot(5L);
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(Transactions.class);
            ctx.registerBean(PlatformTransactionManager.class, () -> tx);
            ctx.registerBean(RegistrationTimeoutService.class, () -> new RegistrationTimeoutService(mapper, slots));
            ctx.refresh();
            new RegistrationTimeoutTask(mapper, ctx.getBean(RegistrationTimeoutService.class)).scan();
            var order = inOrder(tx, slots);
            order.verify(slots).releaseSlot(5L);
            order.verify(tx).rollback(first);
            order.verify(slots).releaseSlot(6L);
            order.verify(tx).commit(second);
        }
    }

    private Registration row(Long id, Long scheduleId) {
        Registration reg = new Registration();
        reg.setRegId(id);
        reg.setScheduleId(scheduleId);
        return reg;
    }
}
