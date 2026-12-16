package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 不可更新只读视图 v_patient_billing_detail 对应实体（仅限查询，禁止写入）。
 */
@Data
@TableName("v_patient_billing_detail")
public class PatientBillingDetailView {

    @TableId(value = "pay_id", type = IdType.INPUT)
    private Long payId;
    private String payNo;
    private Long patientId;
    private String patientName;
    private Integer bizType;
    private BigDecimal totalAmount;
    private BigDecimal insuranceAmount;
    private BigDecimal personalAccountAmount;
    private BigDecimal selfPayAmount;
    private Integer payMethod;
    private Integer status;
    private LocalDateTime paidAt;
}
