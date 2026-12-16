package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("prescription")
public class Prescription {

    @TableId(type = IdType.AUTO)
    private Long rxId;
    private String rxNo;
    private Long recordId;
    private BigDecimal totalAmount;
    private LocalDateTime expireAt;
    private Integer status;
    private Long dispensedBy;
    private LocalDateTime dispensedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
