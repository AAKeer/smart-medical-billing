package cn.edu.hebeu.smbp.service.impl.m6;

import cn.edu.hebeu.smbp.dto.m3.RegistrationBillingSnapshot;
import cn.edu.hebeu.smbp.dto.m4.*;
import cn.edu.hebeu.smbp.dto.m5.StockChangeItemDTO;
import cn.edu.hebeu.smbp.dto.m6.BillingForm.*;
import cn.edu.hebeu.smbp.event.PaymentCompletedEvent;
import cn.edu.hebeu.smbp.mapper.m6.BillingReadMapper;
import cn.edu.hebeu.smbp.service.m3.RegistrationBillingApi;
import cn.edu.hebeu.smbp.service.m4.ConsultBillingApi;
import cn.edu.hebeu.smbp.service.m5.MedicineStockApi;
import org.springframework.context.ApplicationEventPublisher;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.util.List;

import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BillingFlowTest {
    final RegistrationBillingApi reg = mock();
    final ConsultBillingApi consult = mock();
    final MedicineStockApi stock = mock();
    final BillingReadMapper reads = mock();
    final PaymentOrderMapper orders = mock();
    final RefundRecordMapper refunds = mock();
    final ApplicationEventPublisher events = mock();
    final MedicalCardMapper cards = mock();
    final MedicalCardTxnMapper txns = mock();
    final MedicalCardService ledger = new MedicalCardService(cards, txns, mock());
    final PaymentService payments = new PaymentService(reg, consult, reads, orders, ledger, events);
    final RefundService service = new RefundService(orders, refunds, reg, consult, stock, ledger);
    final MedicalCard card = new MedicalCard();
    final BigDecimal fee = new BigDecimal("10.00");
    final Settle settle = new Settle(1, 7L, false, 1, 2L);
    final Refund refund = new Refund(44L, "退费");

    void login(String role) {
        var user = new LoginUser(1L, "test", role, 8L, 9L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void setup() {
        login("PATIENT");
        when(reads.billOwner(anyInt(), anyLong())).thenReturn(9L);
        when(reads.lockRegistrationPatient(7L)).thenReturn(9L);
        when(reg.getUnpaidRegForBilling(7L)).thenReturn(new RegistrationBillingSnapshot(7L, "R", 9L, 1, fee, 0, null));
        card.setPatientId(9L);
        card.setCardId(2L);
        card.setBalance(fee);
        card.setStatus(1);
        when(cards.selectOne(any())).thenReturn(card);
        when(cards.updateById(card)).thenReturn(1);
        when(orders.insert(any(PaymentOrder.class))).thenAnswer(call -> {
            call.getArgument(0, PaymentOrder.class).setPayId(44L);
            return 1;
        });
    }

    @Test
    void lockAndConfirmFeeBeforeInsertThenDebitAndPublish() {
        var order = payments.settle(settle);
        assertEquals(7L, order.getRegId());
        assertNull(order.getRxId());
        assertNull(order.getExamId());
        assertNull(order.getCashierId());
        assertEquals(fee, order.getSelfPayAmount());
        var seq = inOrder(reads, reg, orders, cards, txns, events);
        seq.verify(reads).lockRegistrationPatient(7L);
        seq.verify(reg).getUnpaidRegForBilling(7L);
        seq.verify(reg).markRegPaid(7L, fee);
        seq.verify(orders).insert(order);
        seq.verify(cards).updateById(card);
        seq.verify(txns).insert(argThat((MedicalCardTxn t) -> t.getPayId() == 44L && t.getTxnType() == 2
                && t.getBalanceAfter().signum() == 0 && t.getAmount().equals(fee)));
        seq.verify(events).publishEvent(new PaymentCompletedEvent(44L, 9L, 1));
    }

    @Test
    void cardOwnerStatusAndFundsAreEnforced() {
        card.setPatientId(10L);
        assertEquals(ACCOUNT_DISABLED_OR_FORBIDDEN, assertThrows(BizException.class, () -> payments.settle(settle)).getErrorCode());
        card.setPatientId(9L);
        card.setStatus(2);
        assertEquals(BIZ_STATUS_INVALID, assertThrows(BizException.class, () -> payments.settle(settle)).getErrorCode());
        card.setStatus(1);
        card.setBalance(BigDecimal.ONE);
        assertEquals(RESOURCE_INSUFFICIENT, assertThrows(BizException.class, () -> payments.settle(settle)).getErrorCode());
        verifyNoInteractions(events, txns);
    }

    @Test
    void rejectInvalidSelfPaymentMethods() {
        for (int method : List.of(0, 1, 2, 6)) {
            assertEquals(BIZ_RULE_INVALID, assertThrows(BizException.class,
                    () -> payments.settle(new Settle(1, 7L, false, method, null))).getErrorCode());
        }
        verifyNoInteractions(orders, events);
    }

    @Test
    void denyOtherPatientsPaidRegistrationExpiredRxAndPaidExamBeforeStatusChecks() {
        when(reads.billOwner(anyInt(), eq(7L))).thenReturn(10L);
        when(reads.lockRegistrationPatient(7L)).thenReturn(10L);
        when(reg.getUnpaidRegForBilling(7L)).thenThrow(new BizException(BIZ_STATUS_INVALID, "挂号已缴费"));
        when(consult.getUnpaidRxForBilling(7L)).thenThrow(new BizException(BIZ_STATUS_INVALID, "处方已过期"));
        when(consult.getUnpaidExamForBilling(7L)).thenThrow(new BizException(BIZ_STATUS_INVALID, "检查已缴费"));
        for (int type : List.of(1, 2, 3)) {
            assertEquals(ACCOUNT_DISABLED_OR_FORBIDDEN, assertThrows(BizException.class,
                    () -> payments.preview(new Preview(type, 7L, false))).getErrorCode());
            assertEquals(ACCOUNT_DISABLED_OR_FORBIDDEN, assertThrows(BizException.class,
                    () -> payments.settle(new Settle(type, 7L, false, 3, null))).getErrorCode());
        }
        verifyNoInteractions(reg, consult, orders, events);
    }

    @Test
    void missingOwnerAndOwnExpiredOrderKeepTheirErrors() {
        when(reads.billOwner(2, 8L)).thenReturn(null);
        assertEquals(NOT_FOUND, assertThrows(BizException.class,
                () -> payments.preview(new Preview(2, 8L, false))).getErrorCode());
        when(consult.getUnpaidRxForBilling(7L)).thenThrow(new BizException(BIZ_STATUS_INVALID));
        assertEquals(BIZ_STATUS_INVALID, assertThrows(BizException.class,
                () -> payments.settle(new Settle(2, 7L, false, 3, null))).getErrorCode());
    }

    @Test
    void concurrencyFailureStopsPayment() {
        doThrow(new BizException(CONCURRENT_CONFLICT)).when(reg).markRegPaid(7L, fee);
        assertThrows(BizException.class, () -> payments.settle(settle));
        verifyNoInteractions(orders, cards, txns, events);
    }

    @Test
    void fullInsuranceSkipsDebitAndForcedSelfPaySkipsRatio() {
        var exam = new ExamBillingSnapshot(4L, "E", 3L, 9L, 1, 1L, "检查", 1, fee, fee, 1, BigDecimal.ONE, 0);
        when(consult.getUnpaidExamForBilling(4L)).thenReturn(exam);
        var order = payments.settle(new Settle(3, 4L, false, 1, 2L));
        assertEquals(0, order.getPayMethod());
        assertEquals(fee, order.getInsuranceAmount());
        verify(consult).markExamPaid(4L);
        verifyNoInteractions(cards, txns);
        exam.setReimburseRatio(BigDecimal.TEN);
        assertEquals(CHANNEL_ERROR, assertThrows(BizException.class,
                () -> payments.preview(new Preview(3, 4L, false))).getErrorCode());
        assertEquals(fee, payments.preview(new Preview(3, 4L, true)).selfPayAmount());
    }

    @Test
    void mixedItemsEmployeeRoundingAndResidentDiscount() {
        login("CASHIER");
        var rx = new PrescriptionBillingSnapshot(5L, "X", 3L, 9L, 1, new BigDecimal("21.01"), null, 0,
                List.of(new RxBillingItemDTO(1L, "A", 2, fee, 1, new BigDecimal("0.80")),
                        new RxBillingItemDTO(2L, "B", 1, new BigDecimal("1.01"), 0, BigDecimal.ZERO)));
        when(consult.getUnpaidRxForBilling(5L)).thenReturn(rx);
        var split = payments.preview(new Preview(2, 5L, false));
        assertEquals(new BigDecimal("16.00"), split.insuranceAmount());
        assertEquals(new BigDecimal("2.51"), split.personalAccountAmount());
        assertEquals(new BigDecimal("2.50"), split.selfPayAmount());
        rx.setInsuranceType(2);
        var order = payments.settle(new Settle(2, 5L, false, 2, null));
        assertEquals(8L, order.getCashierId());
        assertEquals(new BigDecimal("11.20"), order.getInsuranceAmount());
        assertEquals(new BigDecimal("9.81"), order.getSelfPayAmount());
        verify(consult).markRxPaid(5L);
        rx.setTotalAmount(fee);
        assertThrows(BizException.class, () -> payments.preview(new Preview(2, 5L, false)));
        rx.setInsuranceType(0);
        assertEquals(fee, payments.preview(new Preview(2, 5L, false)).selfPayAmount());
        verifyNoInteractions(reads);
    }

    @Test
    void refundRestoresSortedStockThenCreditsOriginalLostCardOnlySelfPart() {
        login("CASHIER");
        var order = paid(2);
        order.setRxId(7L);
        order.setPayMethod(1);
        order.setSelfPayAmount(fee);
        order.setTotalAmount(new BigDecimal("30.00"));
        var debit = new MedicalCardTxn();
        debit.setCardId(2L);
        debit.setAmount(fee);
        when(txns.selectOne(any())).thenReturn(debit);
        card.setStatus(2);
        var a = new RxItemSnapshotDTO();
        a.setDrugId(4L);
        a.setQuantity(1);
        var b = new RxItemSnapshotDTO();
        b.setDrugId(2L);
        b.setQuantity(3);
        when(consult.markRxRefunded(7L)).thenReturn(new RxRefundResult(7L, "X", List.of(a, b)));
        var result = service.refund(refund);
        assertEquals(order.getTotalAmount(), result.getRefundAmount());
        var seq = inOrder(orders, consult, stock, txns, refunds);
        seq.verify(orders).selectOne(argThat(q -> q.getSqlSegment().contains("FOR UPDATE")));
        seq.verify(consult).markRxRefunded(7L);
        seq.verify(stock).restoreStockForRx(eq(7L), eq(List.of(new StockChangeItemDTO(2L, 3),
                new StockChangeItemDTO(4L, 1))), eq(8L), anyString());
        seq.verify(txns).insert(argThat((MedicalCardTxn t) -> t.getPayId() == 44L && t.getTxnType() == 3
                && t.getAmount().equals(fee) && t.getBalanceAfter().intValueExact() == 20));
        seq.verify(orders).update(isNull(), any());
        seq.verify(refunds).insert(result);
    }

    private PaymentOrder paid(int type) {
        var order = new PaymentOrder();
        order.setPayId(44L);
        order.setPatientId(9L);
        order.setPayMethod(3);
        order.setTotalAmount(fee);
        order.setBizType(type);
        order.setStatus(1);
        when(orders.selectOne(any())).thenReturn(order);
        when(orders.update(isNull(), any())).thenReturn(1);
        return order;
    }

    @Test
    void nonCardRefundsDelegateStateAndRejectRepeat() {
        login("CASHIER");
        var order = paid(1);
        order.setRegId(7L);
        service.refund(refund);
        verify(reg).markRegRefunded(7L);
        order.setBizType(3);
        order.setExamId(5L);
        service.refund(refund);
        verify(consult).markExamRefunded(5L);
        order.setStatus(2);
        assertEquals(BIZ_STATUS_INVALID, assertThrows(BizException.class, () -> service.refund(refund)).getErrorCode());
        verifyNoInteractions(stock, cards, txns);
        verify(refunds, times(2)).insert(any(RefundRecord.class));
    }
}
