package cn.edu.hebeu.smbp.dto.m7;

import java.math.BigDecimal;

public record RevenueGroup(Long deptId, Long cashierId, Integer payMethod, Integer bizType,
                           long payCount, BigDecimal paidAmount, long refundCount, BigDecimal refundAmount) {}
