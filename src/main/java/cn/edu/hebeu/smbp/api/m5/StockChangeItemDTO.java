package cn.edu.hebeu.smbp.api.m5;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 处方药品库存扣减/回补明细项（INT-M5-01 / INT-M5-02）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StockChangeItemDTO {

    private Long drugId;
    private Integer quantity;
}
