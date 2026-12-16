package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("prescription_item")
public class PrescriptionItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long rxId;
    private Long drugId;
    private Integer quantity;
    private String dosageUsage;
    private BigDecimal unitPrice;
}
