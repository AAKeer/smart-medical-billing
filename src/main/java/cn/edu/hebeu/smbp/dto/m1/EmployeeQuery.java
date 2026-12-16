package cn.edu.hebeu.smbp.dto.m1;

import cn.edu.hebeu.smbp.common.result.PageQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EmployeeQuery extends PageQuery {
    private String keyword;
    private Long deptId;
    @Min(0)
    @Max(1)
    private Integer status;
}
