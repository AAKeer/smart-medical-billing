package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("payment_order")
public class PaymentOrder {

    @TableId(type = IdType.AUTO)
    private Long payId;
    private String payNo;
    private Long patientId;
    private Integer bizType;
    private Long regId;
    private Long rxId;
    private Long examId;
    private BigDecimal totalAmount;
    private BigDecimal insuranceAmount;
    private BigDecimal personalAccountAmount;
    private BigDecimal selfPayAmount;
    private Integer payMethod;
    private Integer status;
    private Long cashierId;
    private LocalDateTime paidAt;
}
