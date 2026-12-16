package cn.edu.hebeu.smbp.module.m5;

import cn.edu.hebeu.smbp.common.constant.BizStatus;
import cn.edu.hebeu.smbp.entity.Medicine;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

@Getter
@Setter
public class MedicineForm {
    @NotBlank @Size(max = 32)
    private String drugCode;
    @NotBlank @Size(max = 100)
    private String drugName;
    @NotBlank @Size(max = 50)
    private String category;
    @NotBlank @Size(max = 80)
    private String spec;
    @NotBlank @Size(max = 20)
    private String unit;
    @NotBlank @Size(max = 100)
    private String supplierName;
    @NotNull @PositiveOrZero @DecimalMax("99999999.99")
    private BigDecimal purchasePrice;
    @NotNull @PositiveOrZero @DecimalMax("99999999.99")
    private BigDecimal retailPrice;
    @NotNull @PositiveOrZero
    private Integer minStock;
    @NotNull @PositiveOrZero
    private Integer maxStock;
    @NotNull
    private LocalDate expiryDate;
    @NotNull @Min(0) @Max(2)
    private Integer isReimbursable;
    @NotNull @PositiveOrZero @DecimalMax("1")
    private BigDecimal reimburseRatio;
    @NotNull @Min(0) @Max(1)
    private Integer status;

    @Getter
    @Setter
    public static class Create extends MedicineForm {
        @NotNull @PositiveOrZero
        private Integer stockQty = 0;

        public Create() {
            setMinStock(10);
            setMaxStock(1000);
            setIsReimbursable(BizStatus.ReimburseLevel.CLASS_A);
            setReimburseRatio(BigDecimal.ZERO);
            setStatus(BizStatus.ENABLE);
        }
    }

    public record Inbound(@NotNull @Positive Integer quantity, LocalDate expiryDate,
                          @PositiveOrZero @DecimalMax("99999999.99") BigDecimal purchasePrice,
                          @Size(max = 100) @Pattern(regexp = ".*\\S.*") String supplierName,
                          @Size(max = 200) String remark) {}

    public record Adjust(@PositiveOrZero Integer targetStockQty, Integer deltaQty,
                         @Size(max = 200) String remark) {}

    Medicine toMedicine() {
        Medicine drug = new Medicine();
        drug.setDrugCode(drugCode.strip());
        drug.setDrugName(drugName);
        drug.setCategory(category);
        drug.setSpec(spec);
        drug.setUnit(unit);
        drug.setSupplierName(supplierName);
        drug.setPurchasePrice(purchasePrice.setScale(2, RoundingMode.HALF_UP));
        drug.setRetailPrice(retailPrice.setScale(2, RoundingMode.HALF_UP));
        drug.setMinStock(minStock);
        drug.setMaxStock(maxStock);
        drug.setExpiryDate(expiryDate);
        drug.setIsReimbursable(isReimbursable);
        drug.setReimburseRatio(reimburseRatio.setScale(2, RoundingMode.HALF_UP));
        drug.setStatus(status);
        return drug;
    }
}
