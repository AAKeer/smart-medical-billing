package cn.edu.hebeu.smbp.service.impl.m6;

import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.dto.m6.BillingForm;
import cn.edu.hebeu.smbp.event.PaymentCompletedEvent;
import cn.edu.hebeu.smbp.mapper.m6.BillingReadMapper;
import cn.edu.hebeu.smbp.service.m3.RegistrationBillingApi;
import cn.edu.hebeu.smbp.service.m4.ConsultBillingApi;
import cn.edu.hebeu.smbp.vo.m6.PaymentPreviewVO;
import org.springframework.context.ApplicationEventPublisher;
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
import static cn.edu.hebeu.smbp.common.constant.BizStatus.PayBizType.*;

@Service
public class PaymentService {
    private final RegistrationBillingApi registrations;
    private final ConsultBillingApi consult;
    private final BillingReadMapper reads;
    private final PaymentOrderMapper orders;
    private final MedicalCardService cards;
    private final ApplicationEventPublisher events;

    PaymentService(@Lazy RegistrationBillingApi registrations,
                   ConsultBillingApi consult,
                   BillingReadMapper reads,
                   PaymentOrderMapper orders,
                   MedicalCardService cards,
                   ApplicationEventPublisher events) {
        this.registrations = registrations;
        this.consult = consult;
        this.reads = reads;
        this.orders = orders;
        this.cards = cards;
        this.events = events;
    }

    /**
     * 方法描述: 试算单张业务单据
     * @param form 业务编号与自费选项
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 三段分账
     **/
    @Transactional(readOnly = true)
    public PaymentPreviewVO preview(BillingForm.Preview form) {
        checkOwner(form.bizType(), form.bizId());
        return calculate(form.bizType(), form.bizId(), form.forceSelfPay());
    }

    private void checkOwner(int type, Long id) {
        if (SecurityContextUtil.hasRole(RoleCode.PATIENT)) {
            Long owner = reads.billOwner(type, id);
            if (owner == null) throw new BizException(NOT_FOUND, "业务单据不存在");
            BillingScope.check(owner);
        }
    }

    private PaymentPreviewVO calculate(int type, Long id, boolean force) {
        return switch (type) {
            case REGISTRATION -> {
                var reg = registrations.getUnpaidRegForBilling(id);
                yield InsuranceCalculator.self(reg.getPatientId(), reg.getRegFee());
            }
            case PRESCRIPTION -> InsuranceCalculator.prescription(consult.getUnpaidRxForBilling(id), force);
            case EXAM -> InsuranceCalculator.exam(consult.getUnpaidExamForBilling(id), force);
            default -> throw new BizException(PARAM_INVALID);
        };
    }

    /**
     * 方法描述: 结算单张业务单据并发布缴费完成事件
     * @param form 业务与支付信息
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 缴费单
     **/
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder settle(BillingForm.Settle form) {
        int type = form.bizType();
        Long id = form.bizId();
        if (type == REGISTRATION) {
            Long owner = reads.lockRegistrationPatient(id);
            if (owner == null) throw new BizException(NOT_FOUND, "挂号单不存在");
            BillingScope.check(owner);
        } else {
            checkOwner(type, id);
        }
        var split = calculate(type, id, form.forceSelfPay());
        boolean patient = SecurityContextUtil.hasRole(RoleCode.PATIENT);
        Integer method = form.payMethod();
        if (split.selfPayAmount().signum() == 0) {
            method = PayMethod.FULL_INSURANCE;
        } else if (method == null || method < PayMethod.MEDICAL_CARD || method > PayMethod.BANK_CARD
                || (patient && method == PayMethod.CASH) || (method == PayMethod.MEDICAL_CARD && form.cardId() == null)) {
            throw new BizException(BIZ_RULE_INVALID, "请选择有效支付方式和对应医疗卡");
        }
        PaymentOrder order = new PaymentOrder();
        order.setPayNo(BizNoGenerator.nextNo(BizNoGenerator.PAY));
        order.setPatientId(split.patientId());
        order.setCashierId(patient ? null : SecurityContextUtil.getCurrentEmpId());
        order.setBizType(type);
        order.setTotalAmount(split.totalAmount());
        order.setInsuranceAmount(split.insuranceAmount());
        order.setPersonalAccountAmount(split.personalAccountAmount());
        order.setSelfPayAmount(split.selfPayAmount());
        order.setPayMethod(method);
        order.setStatus(PayStatus.PAID);
        switch (type) {
            case REGISTRATION -> order.setRegId(id);
            case PRESCRIPTION -> order.setRxId(id);
            case EXAM -> order.setExamId(id);
        }
        MedicalCard card = method == PayMethod.MEDICAL_CARD ? cards.lockForPayment(form.cardId(), order) : null;
        orders.insert(order);
        if (card != null) cards.consume(card, order);
        switch (type) {
            case REGISTRATION -> registrations.markRegPaid(id, split.totalAmount());
            case PRESCRIPTION -> consult.markRxPaid(id);
            case EXAM -> consult.markExamPaid(id);
        }
        events.publishEvent(new PaymentCompletedEvent(order.getPayId(), order.getPatientId(), type));
        return order;
    }
}
