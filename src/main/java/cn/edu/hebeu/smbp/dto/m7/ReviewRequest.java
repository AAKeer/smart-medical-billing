package cn.edu.hebeu.smbp.dto.m7;

import jakarta.validation.constraints.*;

public record ReviewRequest(@NotNull @Min(1) @Max(2) Integer auditStatus,
                            @NotBlank @Size(max = 200) String auditRemark) {}
