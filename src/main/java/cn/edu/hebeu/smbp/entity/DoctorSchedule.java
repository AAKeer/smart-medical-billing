package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@TableName("doctor_schedule")
public class DoctorSchedule {

    @TableId(type = IdType.AUTO)
    private Long scheduleId;
    private Long doctorId;
    private Long deptId;
    private LocalDate workDate;
    private Integer timeSlot;
    private BigDecimal regFee;
    private Integer totalSlots;
    private Integer remainingSlots;
    private Integer status;
}
