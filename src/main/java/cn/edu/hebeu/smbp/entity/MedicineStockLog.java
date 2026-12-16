package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("medicine_stock_log")
public class MedicineStockLog {

    @TableId(type = IdType.AUTO)
    private Long logId;
    private Long drugId;
    private Integer changeType;
    private Integer changeQty;
    private Integer stockAfter;
    private Long rxId;
    private Long operatorId;
    private String remark;
    private LocalDateTime createdAt;
}
