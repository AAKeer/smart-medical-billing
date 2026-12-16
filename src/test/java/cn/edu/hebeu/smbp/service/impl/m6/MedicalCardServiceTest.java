package cn.edu.hebeu.smbp.service.impl.m6;

import cn.edu.hebeu.smbp.mapper.m6.CardReadMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.mockito.ArgumentCaptor;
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

class MedicalCardServiceTest {
    final MedicalCardMapper cards = mock();
    final MedicalCardTxnMapper txns = mock();
    final CardReadMapper reads = mock();
    final MedicalCardService service = new MedicalCardService(cards, txns, reads);
    final MedicalCard card = new MedicalCard();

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
        login("CASHIER");
        card.setCardId(2L);
        card.setStatus(1);
        card.setBalance(new BigDecimal("10.00"));
        when(cards.update(isNull(), any())).thenReturn(1);
    }

    @Test
    void patientLockedBeforeCheckingEvenLostCard() {
        when(reads.lockPatient(9L)).thenReturn(null);
        assertEquals(NOT_FOUND, assertThrows(BizException.class, () -> service.issue(9L)).getErrorCode());
        verifyNoInteractions(cards);
        when(reads.lockPatient(9L)).thenReturn(9L);
        card.setStatus(2);
        when(cards.selectOne(any())).thenReturn(null, card);
        var issued = service.issue(9L);
        assertEquals(8L, issued.getIssuedBy());
        assertTrue(issued.getCardNo().startsWith("CARD"));
        var sequence = inOrder(reads, cards);
        sequence.verify(reads, times(2)).lockPatient(9L);
        sequence.verify(cards).selectOne(any());
        sequence.verify(cards).insert(issued);
        assertEquals(BIZ_ALREADY_EXISTS, assertThrows(BizException.class, () -> service.issue(9L)).getErrorCode());
    }

    @Test
    void rechargeLocksAndFreezesWhileLost() {
        when(cards.selectOne(any())).thenReturn(card);
        service.recharge(2L, BigDecimal.ONE);
        verify(cards).selectOne(argThat(q -> q.getSqlSegment().contains("FOR UPDATE")));
        verify(txns).insert(argThat((MedicalCardTxn t) -> t.getTxnType() == 1 && t.getPayId() == null
                && new BigDecimal("11.00").equals(t.getBalanceAfter())));
        service.changeLoss(2L, true);
        assertThrows(BizException.class, () -> service.changeLoss(2L, true));
        assertThrows(BizException.class, () -> service.recharge(2L, BigDecimal.ONE));
        assertEquals(1, service.changeLoss(2L, false).getStatus());
    }

    @Test
    void refundablePaymentBlocksCancellationThenReturnEntireBalance() {
        when(cards.selectOne(any())).thenReturn(card);
        when(reads.hasRefundablePayment(2L)).thenReturn(true, false);
        assertEquals(BIZ_RULE_INVALID, assertThrows(BizException.class, () -> service.cancel(2L)).getErrorCode());
        verifyNoInteractions(txns);
        assertEquals(new BigDecimal("10.00"), service.cancel(2L));
        assertEquals(3, card.getStatus());
        verify(txns).insert(argThat((MedicalCardTxn t) -> t.getPayId() == null && t.getTxnType() == 4
                && t.getBalanceAfter().signum() == 0 && t.getAmount().intValueExact() == 10));
        assertThrows(BizException.class, () -> service.cancel(2L));
    }

    @Test
    void noZeroTransaction() {
        card.setBalance(BigDecimal.ZERO);
        when(cards.selectOne(any())).thenReturn(card);
        service.cancel(2L);
        verify(cards).update(isNull(), any());
        assertEquals(3, card.getStatus());
        verifyNoInteractions(txns);
    }

    @Test
    void originalStatusAndBalanceGuardEveryCardUpdate() {
        when(cards.selectOne(any())).thenReturn(card);
        when(cards.update(isNull(), any())).thenReturn(0);
        assertEquals(CONCURRENT_CONFLICT, assertThrows(BizException.class,
                () -> service.recharge(2L, BigDecimal.ONE)).getErrorCode());
        assertEquals(CONCURRENT_CONFLICT, assertThrows(BizException.class,
                () -> service.changeLoss(2L, true)).getErrorCode());
        assertEquals(CONCURRENT_CONFLICT, assertThrows(BizException.class,
                () -> service.cancel(2L)).getErrorCode());
        var updates = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(cards, times(3)).update(isNull(), updates.capture());
        for (var update : updates.getAllValues()) {
            String where = update.getSqlSegment();
            assertTrue(where.contains("card_id =") && where.contains("status =") && where.contains("balance ="));
            assertTrue(update.getParamNameValuePairs().values().containsAll(List.of(2L, 1, new BigDecimal("10.00"))));
        }
        assertEquals(1, card.getStatus());
        assertEquals(new BigDecimal("10.00"), card.getBalance());
        verifyNoInteractions(txns);
    }

    @Test
    void mineFiltersByOwnerAndTime() {
        login("PATIENT");
        when(cards.selectOne(any())).thenReturn(card);
        assertSame(card, service.mine().card());
        var query = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(cards).selectOne(query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("patient_id"));
        assertTrue(query.getValue().getParamNameValuePairs().containsValue(9L));
        verify(txns).selectList(argThat(q -> q.getSqlSegment().contains("created_at >=")));
    }
}
