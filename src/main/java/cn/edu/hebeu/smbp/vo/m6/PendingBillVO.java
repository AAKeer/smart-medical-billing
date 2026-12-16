package cn.edu.hebeu.smbp.vo.m6;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PendingBillVO {
    private Long patientId;
    private String fullName;
    private String doctorName;
    private String deptName;
    private Long regId;
    private Integer bizType;
    private Long bizId;
    private String bizNo;
    private String itemName;
    private BigDecimal totalAmount;
    private LocalDateTime createdAt;
    private LocalDateTime payExpireAt;
}
