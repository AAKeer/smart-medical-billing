package cn.edu.hebeu.smbp.vo.m6;

import java.math.BigDecimal;

public record PaymentPreviewVO(Long patientId, BigDecimal totalAmount, BigDecimal insuranceAmount,
                               BigDecimal personalAccountAmount, BigDecimal selfPayAmount) {}
