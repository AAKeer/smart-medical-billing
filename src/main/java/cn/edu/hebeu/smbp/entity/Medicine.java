package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@TableName("medicine")
public class Medicine {

    @TableId(type = IdType.AUTO)
    private Long drugId;
    private String drugCode;
    private String drugName;
    private String category;
    private String spec;
    private String unit;
    private String supplierName;
    private BigDecimal purchasePrice;
    private BigDecimal retailPrice;
    private Integer stockQty;
    private Integer minStock;
    private Integer maxStock;
    private LocalDate expiryDate;
    private Integer isReimbursable;
    private BigDecimal reimburseRatio;
    private Integer status;
}
