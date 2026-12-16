package cn.edu.hebeu.smbp.service.impl.m6;

import cn.edu.hebeu.smbp.common.constant.BizStatus.InsuranceType;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.dto.m4.*;
import cn.edu.hebeu.smbp.vo.m6.PaymentPreviewVO;
import java.math.BigDecimal;
import java.math.RoundingMode;

final class InsuranceCalculator {
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private InsuranceCalculator() {}

    static PaymentPreviewVO self(Long patientId, BigDecimal total) {
        return new PaymentPreviewVO(patientId, money(total), ZERO, ZERO, money(total));
    }

    static PaymentPreviewVO prescription(PrescriptionBillingSnapshot rx, boolean force) {
        if (force || rx.getInsuranceType() == InsuranceType.SELF_PAY) return self(rx.getPatientId(), rx.getTotalAmount());
        BigDecimal sum = ZERO;
        BigDecimal covered = ZERO;
        for (var item : rx.getItems()) {
            BigDecimal amount = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            sum = sum.add(amount);
            covered = covered.add(eligible(amount, item.getIsReimbursable(), item.getReimburseRatio()));
        }
        if (sum.compareTo(rx.getTotalAmount()) != 0) throw error();
        return split(rx.getPatientId(), rx.getInsuranceType(), sum, covered);
    }

    static PaymentPreviewVO exam(ExamBillingSnapshot exam, boolean force) {
        BigDecimal total = exam.getTotalAmount();
        if (force || exam.getInsuranceType() == InsuranceType.SELF_PAY) return self(exam.getPatientId(), total);
        return split(exam.getPatientId(), exam.getInsuranceType(), total,
                eligible(total, exam.getIsReimbursable(), exam.getReimburseRatio()));
    }

    private static BigDecimal eligible(BigDecimal amount, int flag, BigDecimal ratio) {
        if (flag == 0) return ZERO;
        if (ratio == null || ratio.signum() < 0 || ratio.compareTo(BigDecimal.ONE) > 0) throw error();
        return amount.multiply(ratio);
    }

    private static PaymentPreviewVO split(Long patientId, int type, BigDecimal total, BigDecimal covered) {
        if (type != InsuranceType.EMPLOYEE && type != InsuranceType.RESIDENT) throw error();
        BigDecimal insurance = money(type == InsuranceType.RESIDENT ? covered.multiply(new BigDecimal("0.7")) : covered);
        BigDecimal rest = total.subtract(insurance);
        BigDecimal account = type == InsuranceType.EMPLOYEE ? money(rest.multiply(new BigDecimal("0.5"))) : ZERO;
        BigDecimal self = money(rest.subtract(account));
        if (self.signum() < 0 || insurance.add(account).add(self).compareTo(total) != 0) throw error();
        return new PaymentPreviewVO(patientId, money(total), insurance, account, self);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static BizException error() {
        return new BizException(ErrorCode.CHANNEL_ERROR, "医保计算失败，请重试或切换全额自费");
    }
}
