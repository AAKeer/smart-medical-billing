package cn.edu.hebeu.smbp.api.m4;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 处方收费算费明细 DTO（供 M6 三段医保算费使用）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RxBillingItemDTO {

    private Long drugId;
    private String drugName;
    private Integer quantity;
    private BigDecimal unitPrice;
    private Integer isReimbursable;
    private BigDecimal reimburseRatio;
}
