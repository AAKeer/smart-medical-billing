package cn.edu.hebeu.smbp.dto.m1;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateEmployee extends EmployeeForm {
    @NotBlank
    @Size(max = 32)
    private String empNo;

    @NotBlank
    @Size(max = 50)
    private String username;

    @NotBlank
    private String password;

    @NotBlank
    private String roleCode;
}
