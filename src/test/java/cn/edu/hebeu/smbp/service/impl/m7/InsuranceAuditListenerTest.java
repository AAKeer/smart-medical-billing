package cn.edu.hebeu.smbp.service.impl.m7;

import cn.edu.hebeu.smbp.entity.InsuranceAuditAlert;
import cn.edu.hebeu.smbp.event.PaymentCompletedEvent;
import cn.edu.hebeu.smbp.mapper.InsuranceAuditAlertMapper;
import cn.edu.hebeu.smbp.mapper.m7.AuditLockMapper;
import cn.edu.hebeu.smbp.service.m6.BillingAuditReadApi;
import cn.edu.hebeu.smbp.vo.m6.AuditBillingContextVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Connection;
import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InsuranceAuditListenerTest {
    final PlatformTransactionManager manager = mock();
    final TransactionStatus status = mock();
    final TransactionTemplate template = new TransactionTemplate(manager);
    final AuditLockMapper locks = mock();
    final InsuranceAuditAlertMapper alerts = mock();
    final BillingAuditReadApi billing = mock();
    final InsuranceAuditListener listener = new InsuranceAuditListener(template, locks, alerts, billing);
    final PaymentCompletedEvent event = new PaymentCompletedEvent(7L, 1L, 2);

    InsuranceAuditListenerTest() {
        when(manager.getTransaction(any())).thenReturn(status);
        when(locks.lockPayment(7L)).thenReturn(7L);
    }

    @ParameterizedTest
    @CsvSource({
            "300,270,1,1,false,1,80",
            "300,269.99,2,2,false,0,0",
            "299.99,290,1,1,false,0,0",
            "30,1,2,3,false,2,75",
            "1000,1,1,1,false,3,85",
            "999.99,1,1,1,false,0,0",
            "30,1,1,1,true,3,85",
            "300,270,3,1,false,4,80",
            "300,270,2,3,false,1,80",
            "1000,1,3,1,false,3,85",
            "30,1,3,1,true,3,85",
            "1000,900,3,3,true,3,85",
            "1000,0,3,3,true,0,0"
    })
    void rules(BigDecimal amount, BigDecimal account, int count, int depts, boolean duplicate, int type, int score) {
        when(billing.loadAuditBillingContext(7L)).thenReturn(new AuditBillingContextVO(7L, 1L, 2, 3L,
                amount, BigDecimal.ZERO, account, amount.subtract(account), count, depts, duplicate));
        listener.onPayment(event);
        var order = inOrder(manager, locks, alerts, billing);
        order.verify(manager).getTransaction(argThat(t -> t.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        order.verify(locks).lockPayment(7L);
        order.verify(alerts).selectCount(any());
        order.verify(billing).loadAuditBillingContext(7L);
        if (type == 0) {
            verify(alerts, never()).insert(any(InsuranceAuditAlert.class));
        } else {
            order.verify(alerts).insert(argThat((InsuranceAuditAlert a) -> a.getPayId() == 7L
                    && a.getAuditStatus() == 0 && a.getRiskType() == type
                    && a.getRiskScore().equals(BigDecimal.valueOf(score).setScale(2))
                    && (!duplicate || a.getRiskDetail().contains("重复"))));
        }
        order.verify(manager).commit(status);
    }

    @Test
    void skipMissingPaymentAndReplay() {
        when(locks.lockPayment(7L)).thenReturn(null, 7L);
        listener.onPayment(event);
        verifyNoInteractions(alerts);
        when(alerts.selectCount(any())).thenReturn(1L);
        listener.onPayment(event);
        verifyNoInteractions(billing);
        verify(alerts, never()).insert(any(InsuranceAuditAlert.class));
    }

    @Test
    void springDispatchesOnlyAfterCommitAndUsesAnotherConnection() throws Exception {
        DataSource source = mock();
        Connection cancelled = mock();
        Connection payment = mock();
        Connection audit = mock();
        when(source.getConnection()).thenReturn(cancelled, payment, audit);
        var transactions = new TransactionTemplate(new DataSourceTransactionManager(source));
        when(billing.loadAuditBillingContext(7L)).thenThrow(new IllegalStateException());
        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(Events.class);
            context.registerBean(InsuranceAuditListener.class,
                    () -> new InsuranceAuditListener(transactions, locks, alerts, billing));
            context.refresh();
            context.publishEvent(event);
            transactions.executeWithoutResult(tx -> {
                context.publishEvent(event);
                tx.setRollbackOnly();
            });
            verify(cancelled).rollback();
            transactions.executeWithoutResult(tx -> {
                context.publishEvent(event);
                verifyNoInteractions(locks, billing);
            });
            var order = inOrder(payment, locks, billing, audit);
            order.verify(payment).commit();
            order.verify(locks).lockPayment(7L);
            order.verify(billing).loadAuditBillingContext(7L);
            order.verify(audit).rollback();
            verify(payment, never()).rollback();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class Events {}

    @Test
    void failureRollsBackOnlyAudit() throws Exception {
        var annotation = InsuranceAuditListener.class.getMethod("onPayment", PaymentCompletedEvent.class)
                .getAnnotation(TransactionalEventListener.class);
        assertEquals(TransactionPhase.AFTER_COMMIT, annotation.phase());
        assertFalse(annotation.fallbackExecution());
        when(billing.loadAuditBillingContext(7L)).thenThrow(new IllegalStateException());
        assertDoesNotThrow(() -> listener.onPayment(event));
        verify(manager).rollback(status);
        assertEquals(TransactionDefinition.PROPAGATION_REQUIRED, template.getPropagationBehavior());
    }
}
