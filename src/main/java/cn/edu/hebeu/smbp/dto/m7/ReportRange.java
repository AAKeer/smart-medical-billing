package cn.edu.hebeu.smbp.dto.m7;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

public record ReportRange(@NotNull LocalDate startDate, @NotNull LocalDate endDate) {
    public Window window(Long cashierId, boolean export) {
        long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        if (days <= 0 || (export && days > 90)) {
            throw new BizException(ErrorCode.QUERY_OR_EXPORT_EXCEEDED);
        }
        return new Window(startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay(), cashierId);
    }

    public record Window(LocalDateTime start, LocalDateTime end, Long cashierId) {}
}
