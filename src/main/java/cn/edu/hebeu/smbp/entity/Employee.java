package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("employee")
public class Employee {

    @TableId(type = IdType.AUTO)
    private Long empId;
    private Long userId;
    private String empNo;
    private Long deptId;
    private String fullName;
    private Integer gender;
    private String phone;
    private String title;
    private Integer status;
    private LocalDateTime createdAt;
}
