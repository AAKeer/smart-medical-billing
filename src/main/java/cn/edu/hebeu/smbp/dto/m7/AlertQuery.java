package cn.edu.hebeu.smbp.dto.m7;

import cn.edu.hebeu.smbp.common.result.PageQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AlertQuery extends PageQuery {
    @Positive
    private Long payId;
    @Min(1) @Max(4)
    private Integer riskType;
    @Min(0) @Max(2)
    private Integer auditStatus;
}
