package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("department")
public class Department {

    @TableId(type = IdType.AUTO)
    private Long deptId;
    private String deptCode;
    private String deptName;
    private Integer deptType;
    private String leaderName;
    private String contactPhone;
    private Integer status;
}
