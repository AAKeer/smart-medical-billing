package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("patient")
public class Patient {

    @TableId(type = IdType.AUTO)
    private Long patientId;
    private Long userId;
    private String fullName;
    private Integer gender;
    private String idCard;
    private String phone;
    private LocalDate birthDate;
    private Integer insuranceType;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
