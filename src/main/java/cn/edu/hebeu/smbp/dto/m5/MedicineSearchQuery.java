package cn.edu.hebeu.smbp.dto.m5;

import cn.edu.hebeu.smbp.common.result.PageQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MedicineSearchQuery extends PageQuery {
    private String drugCode;
    private String drugName;
    private String category;
    @Min(0)
    @Max(1)
    private Integer status;
}
