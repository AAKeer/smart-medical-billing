package cn.edu.hebeu.smbp.dto.m4;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 处方整单退费流转结果（返回需要由 M6 调 M5 回补的药品明细）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RxRefundResult {

    private Long rxId;
    private String rxNo;
    private List<RxItemSnapshotDTO> restoreItems;
}
