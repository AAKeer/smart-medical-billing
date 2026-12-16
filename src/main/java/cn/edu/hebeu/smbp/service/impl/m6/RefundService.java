package cn.edu.hebeu.smbp.service.impl.m6;

import cn.edu.hebeu.smbp.dto.m5.StockChangeItemDTO;
import cn.edu.hebeu.smbp.dto.m6.BillingForm;
import cn.edu.hebeu.smbp.service.m3.RegistrationBillingApi;
import cn.edu.hebeu.smbp.service.m4.ConsultBillingApi;
import cn.edu.hebeu.smbp.service.m5.MedicineStockApi;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import cn.edu.hebeu.smbp.mapper.m6.BillingReadMapper;
import cn.edu.hebeu.smbp.common.constant.BizStatus.*;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import cn.edu.hebeu.smbp.common.util.BizNoGenerator;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;

@Service
public class RefundService {
    private final PaymentOrderMapper orders;
    private final RefundRecordMapper refunds;
    private final BillingReadMapper reads;
    private final RegistrationBillingApi registrations;
    private final ConsultBillingApi consult;
    private final MedicineStockApi stock;
    private final MedicalCardService cards;

    RefundService(PaymentOrderMapper orders,
                  RefundRecordMapper refunds,
                  BillingReadMapper reads,
                  @Lazy RegistrationBillingApi registrations,
                  ConsultBillingApi consult,
                  MedicineStockApi stock,
                  MedicalCardService cards) {
        this.orders = orders;
        this.refunds = refunds;
        this.reads = reads;
        this.registrations = registrations;
        this.consult = consult;
        this.stock = stock;
        this.cards = cards;
    }

    /**
     * 方法描述: 锁定原缴费单并按原分账整单退费
     * @param form 缴费编号与原因
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 整单退费记录
     **/
    @Transactional(rollbackFor = Exception.class)
    public RefundRecord refund(BillingForm.Refund form) {
        Long operator = SecurityContextUtil.getCurrentEmpId();
        PaymentOrder order = orders.selectOne(new QueryWrapper<PaymentOrder>()
                .eq("pay_id", form.payId()).last("FOR UPDATE"));
        if (order == null) throw new BizException(NOT_FOUND, "缴费单不存在");
        if (order.getStatus() != PayStatus.PAID) throw new BizException(BIZ_STATUS_INVALID, "缴费单已退费");
        requireRefundable(order);

        RefundRecord record = new RefundRecord();
        record.setRefundNo(BizNoGenerator.nextNo(BizNoGenerator.REF));
        record.setPayId(form.payId());
        record.setRefundAmount(order.getTotalAmount());
        record.setReason(form.reason());
        record.setOperatorId(operator);
        refunds.insert(record);
        int changed = orders.update(null, new UpdateWrapper<PaymentOrder>().eq("pay_id", form.payId())
                .eq("status", PayStatus.PAID).set("status", PayStatus.REFUNDED));
        if (changed != 1) throw new BizException(CONCURRENT_CONFLICT);
        if (order.getPayMethod() == PayMethod.MEDICAL_CARD) cards.refund(order, operator);

        switch (order.getBizType()) {
            case PayBizType.REGISTRATION -> registrations.markRegRefunded(order.getRegId());
            case PayBizType.EXAM -> consult.markExamRefunded(order.getExamId());
            case PayBizType.PRESCRIPTION -> {
                var rx = consult.markRxRefunded(order.getRxId());
                var items = rx.getRestoreItems().stream()
                        .map(item -> new StockChangeItemDTO(item.getDrugId(), item.getQuantity())).toList();
                stock.restoreStockForRx(order.getRxId(), items, operator, "处方整单退费");
            }
        }
        return record;
    }

    private void requireRefundable(PaymentOrder order) {
        Integer status = reads.businessStatus(order.getPayId());
        if (status == null) throw new BizException(NOT_FOUND, "原业务单据不存在");
        boolean allowed = switch (order.getBizType()) {
            case PayBizType.REGISTRATION -> status == RegStatus.CANCEL_WAIT_REFUND;
            case PayBizType.PRESCRIPTION -> status == RxStatus.PAID_WAIT_DISPENSE || status == RxStatus.REJECTED_WAIT_REFUND;
            case PayBizType.EXAM -> status == ExamStatus.PAID_WAIT_EXEC;
            default -> false;
        };
        if (!allowed) throw new BizException(BIZ_STATUS_INVALID, "原业务单据状态不允许退费");
    }
}
