package cn.edu.hebeu.smbp.service.impl.m6;

import cn.edu.hebeu.smbp.common.result.*;
import cn.edu.hebeu.smbp.mapper.m6.CardReadMapper;
import cn.edu.hebeu.smbp.vo.m6.MyCardVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import cn.edu.hebeu.smbp.common.constant.BizStatus.*;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import cn.edu.hebeu.smbp.common.util.BizNoGenerator;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.common.constant.BizStatus.CardStatus.*;

@Service
@RequiredArgsConstructor
public class MedicalCardService {
    private final MedicalCardMapper cards;
    private final MedicalCardTxnMapper transactions;
    private final CardReadMapper reads;

    /**
     * 方法描述: 查询窗口卡台账
     * @param query 分页条件
     * @param patientId 患者编号
     * @param cardNo 卡号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 医疗卡分页
     **/
    public PageResult<MedicalCard> list(PageQuery query, Long patientId, String cardNo) {
        return PageResult.from(cards.selectPage(query.toPage(), new QueryWrapper<MedicalCard>()
                .eq(patientId != null, "patient_id", patientId).eq(cardNo != null, "card_no", cardNo)
                .orderByDesc("card_id")));
    }

    /**
     * 方法描述: 查看本人当前卡和近九十天交易
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 卡与流水
     **/
    public MyCardVO mine() {
        MedicalCard card = current(SecurityContextUtil.getCurrentPatientId());
        if (card == null) return new MyCardVO(null, List.of());
        return new MyCardVO(card, transactions.selectList(new QueryWrapper<MedicalCardTxn>()
                .eq("card_id", card.getCardId()).ge("created_at", LocalDateTime.now().minusDays(90))
                .orderByDesc("txn_id")));
    }

    private MedicalCard current(Long patientId) {
        return cards.selectOne(new QueryWrapper<MedicalCard>().eq("patient_id", patientId).ne("status", CANCELLED));
    }

    /**
     * 方法描述: 锁患者后检查未注销卡并发卡
     * @param patientId 患者编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新卡
     **/
    @Transactional(rollbackFor = Exception.class)
    public MedicalCard issue(Long patientId) {
        if (reads.lockPatient(patientId) == null) throw new BizException(NOT_FOUND, "患者不存在");
        if (current(patientId) != null) throw new BizException(BIZ_ALREADY_EXISTS, "患者已持卡");
        MedicalCard card = new MedicalCard();
        card.setCardNo(BizNoGenerator.nextNo(BizNoGenerator.CARD));
        card.setPatientId(patientId);
        card.setIssuedBy(SecurityContextUtil.getCurrentEmpId());
        card.setBalance(BigDecimal.ZERO.setScale(2));
        card.setStatus(NORMAL);
        card.setIssuedAt(LocalDateTime.now());
        cards.insert(card);
        return card;
    }

    /**
     * 方法描述: 为正常卡充值并记录余额
     * @param cardId 卡编号
     * @param amount 充值金额
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 充值后卡信息
     **/
    @Transactional(rollbackFor = Exception.class)
    public MedicalCard recharge(Long cardId, BigDecimal amount) {
        MedicalCard card = lock(cardId);
        requireStatus(card, NORMAL);
        post(card, CardTxnType.RECHARGE, amount.setScale(2), null, SecurityContextUtil.getCurrentEmpId());
        return card;
    }

    /**
     * 方法描述: 办理挂失或解挂
     * @param cardId 卡编号
     * @param lost 是否挂失
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 更新后的卡
     **/
    @Transactional(rollbackFor = Exception.class)
    public MedicalCard changeLoss(Long cardId, boolean lost) {
        MedicalCard card = lock(cardId);
        requireStatus(card, lost ? NORMAL : LOST);
        save(card, lost ? LOST : NORMAL, card.getBalance());
        return card;
    }

    /**
     * 方法描述: 核验未结消费并注销退余
     * @param cardId 卡编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 退还金额
     **/
    @Transactional(rollbackFor = Exception.class)
    public BigDecimal cancel(Long cardId) {
        MedicalCard card = lock(cardId);
        requireStatus(card, NORMAL);
        if (reads.hasRefundablePayment(cardId)) throw new BizException(BIZ_RULE_INVALID, "该卡仍有可退费消费");
        BigDecimal balance = card.getBalance();
        if (balance.signum() > 0) {
            post(card, CardTxnType.CANCEL_REFUND, balance, null, SecurityContextUtil.getCurrentEmpId());
        } else {
            save(card, CANCELLED, balance);
        }
        return balance;
    }

    MedicalCard lockForPayment(Long cardId, PaymentOrder order) {
        MedicalCard card = lock(cardId);
        if (!card.getPatientId().equals(order.getPatientId())) throw new BizException(ACCOUNT_DISABLED_OR_FORBIDDEN);
        requireStatus(card, NORMAL);
        if (card.getBalance().compareTo(order.getSelfPayAmount()) < 0) {
            throw new BizException(RESOURCE_INSUFFICIENT, "医疗卡余额不足");
        }
        return card;
    }

    @Transactional(rollbackFor = Exception.class)
    void consume(MedicalCard card, PaymentOrder order) {
        post(card, CardTxnType.CONSUME, order.getSelfPayAmount(), order.getPayId(), order.getCashierId());
    }

    @Transactional(rollbackFor = Exception.class)
    void refund(PaymentOrder order, Long operator) {
        MedicalCardTxn debit = transactions.selectOne(new QueryWrapper<MedicalCardTxn>()
                .eq("pay_id", order.getPayId()).eq("txn_type", CardTxnType.CONSUME));
        if (debit == null || debit.getAmount().compareTo(order.getSelfPayAmount()) != 0) {
            throw new BizException(BIZ_RULE_INVALID, "原卡消费流水缺失或金额不符");
        }
        MedicalCard card = lock(debit.getCardId());
        if (!card.getPatientId().equals(order.getPatientId())) throw new BizException(ACCOUNT_DISABLED_OR_FORBIDDEN);
        if (card.getStatus() == CANCELLED) throw new BizException(BIZ_STATUS_INVALID);
        post(card, CardTxnType.REFUND_IN, debit.getAmount(), order.getPayId(), operator);
    }

    private MedicalCard lock(Long cardId) {
        MedicalCard card = cards.selectOne(new QueryWrapper<MedicalCard>().eq("card_id", cardId).last("FOR UPDATE"));
        if (card == null) throw new BizException(NOT_FOUND, "医疗卡不存在");
        return card;
    }

    private void requireStatus(MedicalCard card, int status) {
        if (card.getStatus() != status) throw new BizException(BIZ_STATUS_INVALID, "医疗卡状态不允许该操作");
    }

    private void save(MedicalCard card, int status, BigDecimal balance) {
        int rows = cards.update(null, new UpdateWrapper<MedicalCard>()
                .eq("card_id", card.getCardId()).eq("status", card.getStatus()).eq("balance", card.getBalance())
                .set("status", status).set("balance", balance));
        if (rows != 1) throw new BizException(CONCURRENT_CONFLICT);
        card.setStatus(status);
        card.setBalance(balance);
        card.setUpdatedAt(LocalDateTime.now());
    }

    private void post(MedicalCard card, int type, BigDecimal amount, Long payId, Long operator) {
        boolean credit = type == CardTxnType.RECHARGE || type == CardTxnType.REFUND_IN;
        BigDecimal after = card.getBalance().add(credit ? amount : amount.negate());
        if (after.precision() > 10) throw new BizException(BIZ_RULE_INVALID, "余额超出卡限额");
        save(card, type == CardTxnType.CANCEL_REFUND ? CANCELLED : card.getStatus(), after);
        MedicalCardTxn txn = new MedicalCardTxn();
        txn.setTxnNo(BizNoGenerator.nextNo(BizNoGenerator.TXN));
        txn.setCardId(card.getCardId());
        txn.setTxnType(type);
        txn.setAmount(amount);
        txn.setBalanceAfter(after);
        txn.setPayId(payId);
        txn.setOperatorId(operator);
        transactions.insert(txn);
    }
}
