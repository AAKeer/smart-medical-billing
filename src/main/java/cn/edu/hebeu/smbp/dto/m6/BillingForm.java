package cn.edu.hebeu.smbp.dto.m6;

import jakarta.validation.constraints.*;

public final class BillingForm {
    private BillingForm() {}

    public record Preview(@NotNull @Min(1) @Max(3) Integer bizType, @NotNull @Positive Long bizId,
                          boolean forceSelfPay) {}

    public record Settle(@NotNull @Min(1) @Max(3) Integer bizType, @NotNull @Positive Long bizId,
                         boolean forceSelfPay, Integer payMethod, @Positive Long cardId) {}

    public record Refund(@NotNull @Positive Long payId, @NotBlank @Size(max = 200) String reason) {}
}
