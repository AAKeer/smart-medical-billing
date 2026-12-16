package cn.edu.hebeu.smbp.dto.m4;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public final class ConsultForm {
    private ConsultForm() {}

    public record Draft(@Size(max = 500) String chiefComplaint, @Size(max = 500) String diagnosis,
                        @Size(max = 1000) String treatmentPlan) {}

    public record Exams(@NotNull @Positive Long recordId, @NotEmpty List<@Valid @NotNull ExamItem> items) {}

    public record ExamItem(@NotNull @Positive Long itemId, @NotNull @Positive Integer quantity) {}

    public record ExamResult(@NotBlank @Size(max = 16383) String resultContent) {}

    public record Rx(@NotNull @Positive Long recordId, @NotEmpty List<@Valid @NotNull Drug> items) {}

    public record Reissue(@NotEmpty List<@Valid @NotNull Drug> items) {}

    public record Drug(@NotNull @Positive Long drugId, @NotNull @Positive Integer quantity,
                       @NotBlank @Size(max = 120) String dosageUsage) {}
}
