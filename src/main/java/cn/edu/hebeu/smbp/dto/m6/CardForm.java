package cn.edu.hebeu.smbp.dto.m6;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public final class CardForm {
    private CardForm() {}

    public record Issue(@NotNull @Positive Long patientId) {}
    public record Recharge(@NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal amount) {}
}
