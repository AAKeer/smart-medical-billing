package cn.edu.hebeu.smbp.dto.m2;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 排班号源快照（供 M3 挂号/改约/退号使用）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ScheduleSlotSnapshot {

    private Long scheduleId;
    private Long doctorId;
    private String doctorName;
    private Long deptId;
    private String deptName;
    private LocalDate workDate;
    private Integer timeSlot;
    private BigDecimal regFee;
    private Integer totalSlots;
    private Integer remainingSlots;
    private Integer status;
}
