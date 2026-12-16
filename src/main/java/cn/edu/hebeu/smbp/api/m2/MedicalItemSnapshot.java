package cn.edu.hebeu.smbp.api.m2;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 医疗收费项目快照（供 M4 开检查单、M6 医保算费使用）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MedicalItemSnapshot {

    private Long itemId;
    private String itemCode;
    private String itemName;
    private Integer category;
    private Long deptId;
    private BigDecimal unitPrice;
    private Integer isReimbursable;
    private BigDecimal reimburseRatio;
    private Integer status;
}
