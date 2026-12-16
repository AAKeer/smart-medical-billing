package cn.edu.hebeu.smbp.module.m1;

import cn.edu.hebeu.smbp.api.m2.ScheduleSlotApi;
import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import cn.edu.hebeu.smbp.module.m1.EmployeeController.*;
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

    @Transactional(rollbackFor = Exception.class)
    public EmployeeVO createEmployee(CreateEmployee req) {
        Employee emp = new Employee();
        applyForm(emp, req);
        if (employees.exists(new QueryWrapper<Employee>().eq("emp_no", req.getEmpNo()))) {
            throw new BizException(BIZ_ALREADY_EXISTS);
        }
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
        Department dept = departments.selectOne(new QueryWrapper<Department>()
                .eq("dept_id", req.getDeptId()).last("FOR SHARE"));
        if (dept == null || dept.getStatus() != ENABLE) throw new BizException(BIZ_RULE_INVALID, "科室无效");
        emp.setDeptId(req.getDeptId());
        emp.setFullName(req.getFullName());
        emp.setGender(req.getGender());
        emp.setPhone(req.getPhone());
        emp.setTitle(req.getTitle());
    }

    @Transactional(rollbackFor = Exception.class)
    public EmployeeVO updateEmployee(Long empId, EmployeeForm req) {
        Employee emp = lockEmployee(empId);
        applyForm(emp, req);
        checkWrite(employees.update(null, new UpdateWrapper<Employee>().eq("emp_id", empId)
                .set("dept_id", emp.getDeptId()).set("full_name", emp.getFullName())
                .set("gender", emp.getGender()).set("phone", emp.getPhone()).set("title", emp.getTitle())));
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

    @Transactional(rollbackFor = Exception.class)
    public void updateEmpStatus(Long empId, int status) {
        Employee emp = lockEmployee(empId);
        changeStatus(emp, lockUser(emp.getUserId()), status);
        checkWrite(employees.update(null, new UpdateWrapper<Employee>().eq("emp_id", empId)
                .eq("status", emp.getStatus()).set("status", status)));
    }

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
