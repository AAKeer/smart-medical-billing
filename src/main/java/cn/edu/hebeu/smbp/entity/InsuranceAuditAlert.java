package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("insurance_audit_alert")
public class InsuranceAuditAlert {

    @TableId(type = IdType.AUTO)
    private Long alertId;
    private Long payId;
    private Integer riskType;
    private BigDecimal riskScore;
    private String riskDetail;
    private Integer auditStatus;
    private Long auditorId;
    private String auditRemark;
    private LocalDateTime auditedAt;
    private LocalDateTime createdAt;
}
