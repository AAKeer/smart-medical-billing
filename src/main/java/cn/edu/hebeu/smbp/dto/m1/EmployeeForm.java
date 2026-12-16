package cn.edu.hebeu.smbp.dto.m1;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EmployeeForm {
    @NotBlank(groups = OnCreate.class)
    @Size(max = 50)
    private String fullName;

    @NotNull(groups = OnCreate.class)
    private Long deptId;

    @NotNull(groups = OnCreate.class)
    @Min(0)
    @Max(2)
    private Integer gender;

    @NotBlank(groups = OnCreate.class)
    @Size(max = 20)
    private String phone;

    @Size(max = 50)
    private String title;
}
