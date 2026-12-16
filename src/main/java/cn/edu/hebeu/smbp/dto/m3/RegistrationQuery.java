package cn.edu.hebeu.smbp.dto.m3;

import cn.edu.hebeu.smbp.common.result.PageQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class RegistrationQuery extends PageQuery {
    private String regNo;
    private Long patientId;
    private Long doctorId;
    private Long deptId;
    private Long scheduleId;
    private LocalDate workDate;
    @Min(1) @Max(3)
    private Integer timeSlot;
    @Min(0) @Max(5)
    private Integer status;
}
