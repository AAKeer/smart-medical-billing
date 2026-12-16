package cn.edu.hebeu.smbp.dto.m6;

import cn.edu.hebeu.smbp.common.result.PageQuery;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BillingQuery extends PageQuery {
    @Positive
    private Long patientId;
    @Min(1) @Max(3)
    private Integer bizType;
    @Min(1) @Max(2)
    private Integer status;
    @Size(max = 32)
    private String payNo;
}
