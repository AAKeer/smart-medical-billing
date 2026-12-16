package cn.edu.hebeu.smbp.vo.m1;

import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import cn.edu.hebeu.smbp.entity.Employee;

public record EmployeeVO(Long empId, Long userId, String empNo, Long deptId, String fullName,
                         Integer gender, String phone, String title, Integer status) {
    public static EmployeeVO from(Employee emp) {
        return new EmployeeVO(emp.getEmpId(), emp.getUserId(), emp.getEmpNo(), emp.getDeptId(),
                DesensitizeUtil.maskName(emp.getFullName()), emp.getGender(),
                DesensitizeUtil.maskPhone(emp.getPhone()), emp.getTitle(), emp.getStatus());
    }
}
