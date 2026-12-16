package cn.edu.hebeu.smbp.dto.m2;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

import static cn.edu.hebeu.smbp.common.util.TimeSlotUtil.SLOT_EVENING;
import static cn.edu.hebeu.smbp.common.util.TimeSlotUtil.SLOT_MORNING;

public record CreateSchedule(@NotNull Long doctorId, @NotNull Long deptId, @NotNull LocalDate workDate,
                             @NotNull @Min(SLOT_MORNING) @Max(SLOT_EVENING) Integer timeSlot,
                             @NotNull @DecimalMin("0") @DecimalMax("99999999.99") BigDecimal regFee,
                             @NotNull @Positive Integer totalSlots) {
}
