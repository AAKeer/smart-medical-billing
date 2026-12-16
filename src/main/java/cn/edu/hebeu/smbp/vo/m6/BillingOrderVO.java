package cn.edu.hebeu.smbp.vo.m6;

import cn.edu.hebeu.smbp.entity.PatientBillingDetailView;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class BillingOrderVO extends PatientBillingDetailView {
    private Long bizId;
    private Integer bizStatus;
    private Long cashierId;
    private String refundNo;
    private BigDecimal refundAmount;
    private LocalDateTime refundedAt;
    private Long operatorId;
}
