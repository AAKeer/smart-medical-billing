package cn.edu.hebeu.smbp.dto.m4;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 处方发药审方快照（供 M5 审方时校验药品状态与效期）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PrescriptionDispenseSnapshot {

    private Long rxId;
    private String rxNo;
    private Long recordId;
    private BigDecimal totalAmount;
    private LocalDateTime expireAt;
    private Integer status;
    private List<RxItemSnapshotDTO> items;
}
