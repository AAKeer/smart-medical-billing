package cn.edu.hebeu.smbp.api.m4;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 处方药品明细快照（供药房审方发药、退费回补及只读复核查看）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RxItemSnapshotDTO {

    private Long id;
    private Long drugId;
    private String drugCode;
    private String drugName;
    private String spec;
    private Integer quantity;
    private String dosageUsage;
    private BigDecimal unitPrice;
}
