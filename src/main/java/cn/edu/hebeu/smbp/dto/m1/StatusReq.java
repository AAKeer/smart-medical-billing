package cn.edu.hebeu.smbp.dto.m1;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record StatusReq(@NotNull @Min(0) @Max(1) Integer status) {
}
