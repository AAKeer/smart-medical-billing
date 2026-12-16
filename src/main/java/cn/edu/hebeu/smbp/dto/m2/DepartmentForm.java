package cn.edu.hebeu.smbp.dto.m2;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record DepartmentForm(@Size(max = 32) String deptCode, @Size(max = 50) String deptName,
                             @Min(1) @Max(4) Integer deptType, @Size(max = 50) String leaderName,
                             @Size(max = 20) String contactPhone, @Min(0) @Max(1) Integer status) {
}
