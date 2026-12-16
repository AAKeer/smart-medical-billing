package cn.edu.hebeu.smbp.dto.m2;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.ScheduleStatus.CLOSED;
import static cn.edu.hebeu.smbp.common.constant.BizStatus.ScheduleStatus.OPEN;

public record UpdateSchedule(@Positive Integer totalSlots, @Min(OPEN) @Max(CLOSED) Integer status) {
}
