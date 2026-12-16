package cn.edu.hebeu.smbp.service.impl.m7;

import cn.edu.hebeu.smbp.common.constant.BizStatus.AuditRiskType;
import cn.edu.hebeu.smbp.common.constant.BizStatus.AuditStatus;
import cn.edu.hebeu.smbp.entity.InsuranceAuditAlert;
import cn.edu.hebeu.smbp.event.PaymentCompletedEvent;
import cn.edu.hebeu.smbp.mapper.InsuranceAuditAlertMapper;
import cn.edu.hebeu.smbp.mapper.m7.AuditLockMapper;
import cn.edu.hebeu.smbp.service.m6.BillingAuditReadApi;
import cn.edu.hebeu.smbp.vo.m6.AuditBillingContextVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Slf4j
@Component
public class InsuranceAuditListener {
    private final TransactionTemplate auditTransaction;
    private final AuditLockMapper locks;
    private final InsuranceAuditAlertMapper alerts;
    private final BillingAuditReadApi billing;

    InsuranceAuditListener(TransactionTemplate template, AuditLockMapper locks,
                           InsuranceAuditAlertMapper alerts, @Lazy BillingAuditReadApi billing) {
        // 单独配置审核模板，避免改变其他模块共用的事务传播行为。
        this.auditTransaction = new TransactionTemplate(template.getTransactionManager(), template);
        auditTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.locks = locks;
        this.alerts = alerts;
        this.billing = billing;
    }

    /**
     * 方法描述: 收费提交后在独立事务内评估医保风险
     * @param event 收费成功事件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPayment(PaymentCompletedEvent event) {
        Long payId = event.getPayId();
        try {
            auditTransaction.executeWithoutResult(status -> audit(payId));
        } catch (Exception ex) {
            log.error("医保审核失败 payId={}", payId);
        }
    }

    private void audit(Long payId) {
        // 锁定缴费单必须是事务内首次读取，避免在等待行锁前建立旧快照。
        if (locks.lockPayment(payId) == null
                || alerts.selectCount(new QueryWrapper<InsuranceAuditAlert>().eq("pay_id", payId)) > 0) {
            return;
        }
        AuditBillingContextVO context = billing.loadAuditBillingContext(payId);
        BigDecimal covered = context.getInsuranceAmount().add(context.getPersonalAccountAmount());
        if (covered.signum() <= 0) {
            return;
        }

        BigDecimal total = context.getTotalAmount();
        List<Risk> hits = new ArrayList<>();
        if (context.getRecent24hPayCount() >= 3) {
            hits.add(new Risk(AuditRiskType.HIGH_FREQUENCY, 80, "24小时内缴费至少3笔"));
        }
        if (total.compareTo(BigDecimal.valueOf(1000)) >= 0) {
            hits.add(new Risk(AuditRiskType.OVER_TREATMENT, 85, "单笔金额达到1000元"));
        }
        if (context.isDuplicateItemHit()) {
            hits.add(new Risk(AuditRiskType.OVER_TREATMENT, 85, "当日重复药品或检查项目"));
        }
        if (context.getDistinctDeptCount24h() >= 3) {
            hits.add(new Risk(AuditRiskType.IMPERSONATION, 75, "24小时内跨至少3个科室缴费"));
        }
        if (total.compareTo(BigDecimal.valueOf(300)) >= 0
                && covered.compareTo(total.multiply(new BigDecimal("0.90"))) >= 0) {
            hits.add(new Risk(AuditRiskType.FAKE_VISIT, 80, "总额达到300元且医保占比至少90%"));
        }
        if (hits.isEmpty()) {
            return;
        }
        Risk primary = hits.stream()
                .max(Comparator.comparingInt(Risk::score)
                        .thenComparingInt(Risk::type))
                .orElseThrow();
        InsuranceAuditAlert alert = new InsuranceAuditAlert();
        alert.setPayId(payId);
        alert.setRiskType(primary.type());
        alert.setRiskScore(BigDecimal.valueOf(primary.score()).setScale(2));
        alert.setRiskDetail(String.join("；", hits.stream().map(Risk::reason).toList()));
        alert.setAuditStatus(AuditStatus.PENDING);
        alerts.insert(alert);
    }

    private record Risk(int type, int score, String reason) {}
}
