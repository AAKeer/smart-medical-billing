package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("medical_item")
public class MedicalItem {

    @TableId(type = IdType.AUTO)
    private Long itemId;
    private String itemCode;
    private String itemName;
    private Integer category;
    private Long deptId;
    private BigDecimal unitPrice;
    private Integer isReimbursable;
    private BigDecimal reimburseRatio;
    private Integer status;
}
