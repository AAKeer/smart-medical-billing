package cn.edu.hebeu.smbp.dto.m3;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 待缴费/待退费挂号单快照（供 M6 收退费结算使用）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RegistrationBillingSnapshot {

    private Long regId;
    private String regNo;
    private Long patientId;
    private Integer insuranceType;
    private BigDecimal regFee;
    private Integer status;
    private LocalDateTime payExpireAt;
}
