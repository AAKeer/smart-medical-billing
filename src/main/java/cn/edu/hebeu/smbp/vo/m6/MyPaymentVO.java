package cn.edu.hebeu.smbp.vo.m6;

import cn.edu.hebeu.smbp.entity.PatientBillingDetailView;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MyPaymentVO(@JsonUnwrapped PatientBillingDetailView payment, String refundNo,
                          BigDecimal refundAmount, LocalDateTime refundedAt) {}
