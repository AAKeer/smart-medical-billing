package cn.edu.hebeu.smbp.service.impl.m1;

import cn.edu.hebeu.smbp.service.m2.ScheduleSlotApi;
import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import cn.edu.hebeu.smbp.dto.m1.*;
import cn.edu.hebeu.smbp.vo.m1.EmployeeVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Set;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;

@Service
@RequiredArgsConstructor
public class EmployeeService {
    private static final Set<String> STAFF = Set.of(RoleCode.ADMIN, RoleCode.CASHIER,
            RoleCode.DOCTOR, RoleCode.PHARMACIST);
    private final EmployeeMapper employees;
    private final DepartmentMapper departments;
    private final SysUserMapper users;
    private final SysRoleMapper roles;
    private final AuthService auth;
    private final AuthCache cache;
    private final ScheduleSlotApi schedules;

    /**
     * 方法描述: 按关键词、科室和状态筛选员工并脱敏
     * @param query 分页与筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏员工分页结果
     **/
    public PageResult<EmployeeVO> list(EmployeeQuery query) {
        String keyword = query.getKeyword();
        Page<Employee> page = employees.selectPage(query.toPage(), new QueryWrapper<Employee>()
                .eq(query.getDeptId() != null, "dept_id", query.getDeptId())
                .eq(query.getStatus() != null, "status", query.getStatus())
                .and(StringUtils.hasText(keyword), q -> q.like("emp_no", keyword)
                        .or().like("full_name", keyword).or().like("phone", keyword))
                .orderByDesc("emp_id"));
        return PageResult.of(page.getRecords().stream().map(EmployeeVO::from).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 方法描述: 校验科室和角色并在同一事务内创建账号与员工档案
     * @param req 员工与账号资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏员工信息
     **/
    @Transactional(rollbackFor = Exception.class)
    public EmployeeVO createEmployee(CreateEmployee req) {
        Employee emp = new Employee();
        applyForm(emp, req);
        SysRole role = staffRole(req.getRoleCode());
        emp.setUserId(auth.createAccount(req.getUsername(), req.getPassword(), role));
        emp.setEmpNo(req.getEmpNo());
        emp.setStatus(ENABLE);
        checkWrite(employees.insert(emp));
        return EmployeeVO.from(emp);
    }

    private SysRole staffRole(String code) {
        if (!STAFF.contains(code)) throw new BizException(BIZ_RULE_INVALID);
        return auth.activeRole(code);
    }

    private void applyForm(Employee emp, EmployeeForm req) {
        String name = req.getFullName();
        String phone = req.getPhone();
        if (name != null && !name.matches("\\p{L}[\\p{L}\\p{M} ·.'’\\-]*")) {
            throw new BizException(PARAM_INVALID, "请填写未脱敏的真实姓名");
        }
        if (phone != null && !phone.matches("\\+?[0-9]{7,15}")) {
            throw new BizException(PARAM_INVALID, "请填写未脱敏的有效手机号");
        }
        if (req.getDeptId() != null) {
            Department dept = departments.selectOne(new QueryWrapper<Department>()
                    .eq("dept_id", req.getDeptId()).last("FOR SHARE"));
            if (dept == null || dept.getStatus() != ENABLE) throw new BizException(BIZ_RULE_INVALID, "科室无效");
            emp.setDeptId(req.getDeptId());
        }
        if (name != null) emp.setFullName(name);
        if (phone != null) emp.setPhone(phone);
        if (req.getGender() != null) emp.setGender(req.getGender());
        if (req.getTitle() != null) emp.setTitle(req.getTitle());
    }

    /**
     * 方法描述: 锁定员工档案并仅更新提交的字段
     * @param empId 员工 ID
     * @param req 待变更字段
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 更新后的脱敏员工信息
     **/
    @Transactional(rollbackFor = Exception.class)
    public EmployeeVO updateEmployee(Long empId, EmployeeForm req) {
        Employee emp = lockEmployee(empId);
        applyForm(emp, req);
        UpdateWrapper<Employee> changes = new UpdateWrapper<Employee>().eq("emp_id", empId)
                .set(req.getDeptId() != null, "dept_id", req.getDeptId())
                .set(req.getFullName() != null, "full_name", req.getFullName())
                .set(req.getGender() != null, "gender", req.getGender())
                .set(req.getPhone() != null, "phone", req.getPhone())
                .set(req.getTitle() != null, "title", req.getTitle());
        if (changes.getSqlSet() != null) checkWrite(employees.update(null, changes));
        return EmployeeVO.from(emp);
    }

    // 与 M2 新建排班保持相同锁顺序，先锁员工再锁账号。
    private Employee lockEmployee(Long empId) {
        Employee emp = employees.selectOne(new QueryWrapper<Employee>().eq("emp_id", empId).last("FOR UPDATE"));
        if (emp == null) throw new BizException(NOT_FOUND);
        return emp;
    }

    private Employee lockByUser(Long userId) {
        return employees.selectOne(new QueryWrapper<Employee>().eq("user_id", userId).last("FOR UPDATE"));
    }

    private SysUser lockUser(Long userId) {
        SysUser user = users.selectOne(new QueryWrapper<SysUser>().eq("user_id", userId).last("FOR UPDATE"));
        if (user == null) throw new BizException(NOT_FOUND);
        return user;
    }

    /**
     * 方法描述: 同步员工与账号状态，停用医生前检查排班和挂号
     * @param empId 员工 ID
     * @param status 目标状态
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void updateEmpStatus(Long empId, int status) {
        Employee emp = lockEmployee(empId);
        changeStatus(emp, lockUser(emp.getUserId()), status);
        checkWrite(employees.update(null, new UpdateWrapper<Employee>().eq("emp_id", empId)
                .eq("status", emp.getStatus()).set("status", status)));
    }

    /**
     * 方法描述: 独立更新账号状态，停用医生账号前检查排班和挂号
     * @param userId 账号 ID
     * @param status 目标状态
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void updateUserStatus(Long userId, int status) {
        changeStatus(lockByUser(userId), lockUser(userId), status);
    }

    private void changeStatus(Employee emp, SysUser user, int status) {
        if (status == DISABLE && emp != null) checkDoctor(emp, user);
        checkWrite(users.update(null, new UpdateWrapper<SysUser>().eq("user_id", user.getUserId())
                .eq("status", user.getStatus()).set("status", status)));
        cache.evictAfterCommit(user.getUserId());
    }

    /**
     * 方法描述: 变更员工角色，改派医生前检查排班和挂号
     * @param userId 账号 ID
     * @param code 目标角色编码
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void assignRole(Long userId, String code) {
        Employee emp = lockByUser(userId);
        SysUser user = lockUser(userId);
        if (emp == null) throw new BizException(BIZ_RULE_INVALID, "仅员工可分配角色");
        SysRole role = staffRole(code);
        if (!RoleCode.DOCTOR.equals(code)) checkDoctor(emp, user);
        checkWrite(users.update(null, new UpdateWrapper<SysUser>().eq("user_id", userId)
                .eq("role_id", user.getRoleId()).set("role_id", role.getRoleId())));
        cache.evictAfterCommit(userId);
    }

    private void checkDoctor(Employee emp, SysUser user) {
        SysRole old = roles.selectById(user.getRoleId());
        if (old == null) throw new BizException(BIZ_RULE_INVALID);
        if (RoleCode.DOCTOR.equals(old.getRoleCode()) && schedules.hasActiveSchedule(emp.getEmpId())) {
            throw new BizException(BIZ_RULE_INVALID, "医生仍有有效排班或未完结挂号");
        }
    }

    private void checkWrite(int rows) {
        if (rows != 1) throw new BizException(CONCURRENT_CONFLICT);
    }
}
