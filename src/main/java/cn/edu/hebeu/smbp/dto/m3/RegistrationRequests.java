package cn.edu.hebeu.smbp.dto.m3;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public final class RegistrationRequests {
    private RegistrationRequests() {}

    public record Online(@NotNull @Positive Long scheduleId) {}
    public record Window(@NotNull @Positive Long patientId, @NotNull @Positive Long scheduleId) {}
    public record Reschedule(@NotNull @Positive Long targetScheduleId) {}
}
