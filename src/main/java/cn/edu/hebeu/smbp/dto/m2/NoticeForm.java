package cn.edu.hebeu.smbp.dto.m2;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NoticeForm(@NotBlank @Size(max = 120) String title, @NotBlank String content) {
}
