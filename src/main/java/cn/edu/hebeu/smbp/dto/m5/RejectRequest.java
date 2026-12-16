package cn.edu.hebeu.smbp.dto.m5;

import jakarta.validation.constraints.NotBlank;

public record RejectRequest(@NotBlank String reason) {
}
