package cn.edu.hebeu.smbp.api.m5;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 药品基础价格、医保与效期快照（INT-M5-03）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MedicineSnapshot {

    private Long drugId;
    private String drugCode;
    private String drugName;
    private String spec;
    private String unit;
    private BigDecimal retailPrice;
    private Integer stockQty;
    private LocalDate expiryDate;
    private Integer isReimbursable;
    private BigDecimal reimburseRatio;
    private Integer status;
}
