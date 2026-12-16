package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("medical_card")
public class MedicalCard {

    @TableId(type = IdType.AUTO)
    private Long cardId;
    private String cardNo;
    private Long patientId;
    private BigDecimal balance;
    private Integer status;
    private Long issuedBy;
    private LocalDateTime issuedAt;
    private LocalDateTime updatedAt;
}
