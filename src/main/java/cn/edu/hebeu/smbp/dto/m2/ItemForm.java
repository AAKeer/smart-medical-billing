package cn.edu.hebeu.smbp.dto.m2;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ItemForm(@Size(max = 32) String itemCode, @Size(max = 100) String itemName,
                       @Min(1) @Max(3) Integer category, Long deptId,
                       @DecimalMin("0") @DecimalMax("99999999.99") BigDecimal unitPrice,
                       @Min(0) @Max(2) Integer isReimbursable,
                       @DecimalMin("0") @DecimalMax("1") BigDecimal reimburseRatio,
                       @Min(0) @Max(1) Integer status) {
}
