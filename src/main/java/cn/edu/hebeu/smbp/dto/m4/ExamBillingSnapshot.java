package cn.edu.hebeu.smbp.dto.m4;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 待缴费检查治疗申请单快照（供 M6 结算算费与退费流转）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExamBillingSnapshot {

    private Long examId;
    private String examNo;
    private Long recordId;
    private Long patientId;
    private Integer insuranceType;
    private Long itemId;
    private String itemName;
    private Integer quantity;
    private BigDecimal unitPrice;
    private BigDecimal totalAmount;
    private Integer isReimbursable;
    private BigDecimal reimburseRatio;
    private Integer status;
}
