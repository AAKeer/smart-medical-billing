package cn.edu.hebeu.smbp.dto.m4;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 待缴费处方快照（供 M6 结算算费与有效期校验）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PrescriptionBillingSnapshot {

    private Long rxId;
    private String rxNo;
    private Long recordId;
    private Long patientId;
    private Integer insuranceType;
    private BigDecimal totalAmount;
    private LocalDateTime expireAt;
    private Integer status;
    private List<RxBillingItemDTO> items;
}
