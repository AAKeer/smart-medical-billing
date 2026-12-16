package cn.edu.hebeu.smbp.api.m6;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * INT-M7-READ：智能医保异常审核只读聚合上下文（支撑 4 类风险规则检测）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuditBillingContextVO {

    private Long payId;
    private Long patientId;
    private Integer bizType;
    private Long bizId;
    private BigDecimal totalAmount;
    private BigDecimal insuranceAmount;
    private BigDecimal personalAccountAmount;
    private BigDecimal selfPayAmount;
    private int recent24hPayCount;
    private int distinctDeptCount24h;
    private boolean duplicateItemHit;
}
