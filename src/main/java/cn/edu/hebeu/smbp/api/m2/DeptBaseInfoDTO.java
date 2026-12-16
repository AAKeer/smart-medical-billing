package cn.edu.hebeu.smbp.api.m2;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 科室基础信息摘要（供 M7 看板统计按科室汇总使用）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeptBaseInfoDTO {

    private Long deptId;
    private String deptCode;
    private String deptName;
    private Integer deptType;
    private Integer status;
}
