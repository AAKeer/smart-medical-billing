package cn.edu.hebeu.smbp.module.m2;

import cn.edu.hebeu.smbp.api.m2.ScheduleSlotSnapshot;
import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import cn.edu.hebeu.smbp.entity.DoctorSchedule;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.ScheduleStatus.*;
import static cn.edu.hebeu.smbp.common.util.TimeSlotUtil.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ScheduleController {
    private final DoctorScheduleService service;

    public record CreateSchedule(@NotNull Long doctorId, @NotNull Long deptId, @NotNull LocalDate workDate,
                                 @NotNull @Min(SLOT_MORNING) @Max(SLOT_EVENING) Integer timeSlot,
                                 @NotNull @DecimalMin("0") @DecimalMax("99999999.99") BigDecimal regFee,
                                 @NotNull @Positive Integer totalSlots) {}
    public record UpdateSchedule(@Positive Integer totalSlots, @Min(OPEN) @Max(CLOSED) Integer status) {}

    @GetMapping("/schedules/available")
    @PreAuthorize("hasAnyRole('PATIENT','CASHIER','DOCTOR','ADMIN')")
    public Result<List<ScheduleSlotSnapshot>> available(
            @RequestParam(required = false) Long deptId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate workDate,
            @RequestParam(required = false) Long doctorId) {
        return Result.ok(service.available(deptId, workDate, doctorId));
    }

    @GetMapping("/schedules/my")
    @PreAuthorize("hasRole('DOCTOR')")
    public Result<List<DoctorSchedule>> mine() {
        return Result.ok(service.mine(SecurityContextUtil.getCurrentEmpId()));
    }

    @PostMapping("/admin/schedules")
    @PreAuthorize("hasRole('ADMIN')")
    @AntiRepeat(biz = "schedule-create", key = "#req.doctorId() + ':' + #req.workDate() + ':' + #req.timeSlot()")
    public Result<Long> create(@Valid @RequestBody CreateSchedule req) {
        return Result.ok(service.createSchedule(req));
    }

    @PutMapping("/admin/schedules/{scheduleId}")
    @PreAuthorize("hasRole('ADMIN')")
    @AntiRepeat(biz = "schedule-edit", key = "#scheduleId")
    public Result<Void> edit(@PathVariable Long scheduleId, @Valid @RequestBody UpdateSchedule req) {
        service.updateSchedule(scheduleId, req.totalSlots(), req.status());
        return Result.ok();
    }
}
