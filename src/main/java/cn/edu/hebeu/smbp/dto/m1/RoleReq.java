package cn.edu.hebeu.smbp.dto.m1;

import jakarta.validation.constraints.NotBlank;

public record RoleReq(@NotBlank String roleCode) {
}
