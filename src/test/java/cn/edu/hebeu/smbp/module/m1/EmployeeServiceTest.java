package cn.edu.hebeu.smbp.module.m1;

import cn.edu.hebeu.smbp.api.m2.ScheduleSlotApi;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.GlobalExceptionHandler;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmployeeServiceTest {
    final EmployeeMapper employees = mock();
    final SysUserMapper users = mock();
    final SysRoleMapper roles = mock();
    final AuthService auth = mock();
    final ScheduleSlotApi schedules = mock();
    final StringRedisTemplate redis = mock();
    final DepartmentMapper departments = mock();
    final EmployeeService service = new EmployeeService(employees, departments, users, roles, auth,
            new AuthCache(redis, new ObjectMapper()), schedules);

    @BeforeEach
    void setup() {
        Employee emp = new Employee();
        emp.setEmpId(3L);
        emp.setUserId(5L);
        emp.setStatus(1);
        emp.setFullName("李小明");
        emp.setPhone("13812345678");
        emp.setGender(1);
        emp.setDeptId(2L);
        emp.setTitle("医师");
        SysUser user = new SysUser();
        user.setUserId(5L);
        user.setRoleId(17L);
        user.setStatus(1);
        SysRole doctor = new SysRole();
        doctor.setRoleCode("DOCTOR");
        SysRole cashier = new SysRole();
        cashier.setRoleId(21L);
        when(employees.selectOne(any())).thenReturn(emp);
        when(users.selectOne(any())).thenReturn(user);
        when(roles.selectById(17L)).thenReturn(doctor);
        when(auth.activeRole("CASHIER")).thenReturn(cashier);
        when(employees.update(isNull(), any())).thenReturn(1);
        when(users.update(isNull(), any())).thenReturn(1);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void cleanup() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private void change(String operation) {
        switch (operation) {
            case "emp" -> service.updateEmpStatus(3L, 0);
            case "account" -> service.updateUserStatus(5L, 0);
            case "role" -> service.assignRole(5L, "CASHIER");
            case "enable" -> service.updateEmpStatus(3L, 1);
            default -> fail();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"emp", "account", "role"})
    void activeDoctorProtected(String operation) {
        when(schedules.hasActiveSchedule(3L)).thenReturn(true);
        assertEquals(2006, assertThrows(BizException.class, () -> change(operation)).getErrorCode().getCode());
        verify(users, never()).update(isNull(), any());
        verify(employees, never()).update(isNull(), any());
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"emp", "account", "role", "enable"})
    void evictOnCommit(String operation) {
        change(operation);
        verify(users).update(isNull(), any());
        boolean syncEmployee = operation.equals("emp") || operation.equals("enable");
        verify(employees, times(syncEmployee ? 1 : 0)).update(isNull(), any());
        verifyNoInteractions(redis);
        if (operation.equals("enable")) when(redis.delete(anyString())).thenThrow(new IllegalStateException());
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit());
        verify(redis).delete("smbp:auth:user:5");
    }

    @Test
    void cannotAssignPatient() {
        assertThrows(BizException.class, () -> service.assignRole(5L, "PATIENT"));
        verify(users, never()).update(isNull(), any());
    }

    private EmployeeController.CreateEmployee createRequest() {
        var req = new EmployeeController.CreateEmployee();
        req.setDeptId(4L);
        req.setEmpNo("E01");
        req.setRoleCode("CASHIER");
        req.setFullName("张明");
        req.setPhone("13812345678");
        req.setGender(1);
        req.setUsername("cash");
        req.setPassword("secret");
        return req;
    }

    @Test
    void createRequiresEnabledDepartmentAndLinksAccount() {
        var req = createRequest();
        Department dept = new Department();
        dept.setStatus(0);
        when(departments.selectOne(any())).thenReturn(dept);
        assertThrows(BizException.class, () -> service.createEmployee(req));
        verifyNoInteractions(auth);
        dept.setStatus(1);
        when(auth.createAccount(eq("cash"), eq("secret"), any(SysRole.class))).thenReturn(81L);
        when(employees.insert(any(Employee.class))).thenReturn(1);
        var result = service.createEmployee(req);
        assertEquals(81L, result.userId());
        assertEquals("张*", result.fullName());
        assertEquals("138****5678", result.phone());
        verify(employees).insert(argThat((Employee e) -> e.getUserId() == 81L && e.getStatus() == 1));
    }

    @Test
    void duplicateEmployeeNumberUsesGlobalConflictCode() {
        Department dept = new Department();
        dept.setStatus(1);
        when(departments.selectOne(any())).thenReturn(dept);
        when(employees.insert(any(Employee.class))).thenThrow(new DuplicateKeyException("uk_employee_no"));
        var conflict = assertThrows(DuplicateKeyException.class, () -> service.createEmployee(createRequest()));
        assertEquals(1005, new GlobalExceptionHandler().handleDuplicateKey(conflict).getBody().getCode());
        verify(employees, never()).exists(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"title", "dept_id"})
    void partialEditPreservesIdentityAndWritesOnlySuppliedColumn(String column) {
        var req = new EmployeeController.EmployeeForm();
        boolean transfer = column.equals("dept_id");
        if (transfer) {
            Department dept = new Department();
            dept.setStatus(1);
            when(departments.selectOne(any())).thenReturn(dept);
            req.setDeptId(4L);
        } else {
            req.setTitle("主任医师");
        }
        var result = service.updateEmployee(3L, req);
        assertEquals("李*明", result.fullName());
        assertEquals("138****5678", result.phone());
        assertEquals(1, result.gender());
        assertEquals(transfer ? 4L : 2L, result.deptId());
        assertEquals(transfer ? "医师" : "主任医师", result.title());
        verify(employees).update(isNull(), argThat(wrapper -> {
            String sql = ((UpdateWrapper<Employee>) wrapper).getSqlSet();
            return sql.startsWith(column + "=") && !sql.contains(",");
        }));
        if (!transfer) verifyNoInteractions(departments);
    }

    @ParameterizedTest
    @ValueSource(strings = {"李*明", " ", "1234"})
    void rejectsMaskedOrInvalidName(String value) {
        var req = new EmployeeController.EmployeeForm();
        req.setFullName(value);
        assertInvalidEdit(req);
    }

    @ParameterizedTest
    @ValueSource(strings = {"138****5678", "12", "138abc45678"})
    void rejectsMaskedOrInvalidPhone(String value) {
        var req = new EmployeeController.EmployeeForm();
        req.setPhone(value);
        assertInvalidEdit(req);
    }

    private void assertInvalidEdit(EmployeeController.EmployeeForm req) {
        var error = assertThrows(BizException.class, () -> service.updateEmployee(3L, req));
        assertEquals(1001, error.getErrorCode().getCode());
        verify(employees, never()).update(isNull(), any());
    }

    @Test
    void masksEmployee() {
        Employee emp = new Employee();
        emp.setFullName("李小明");
        emp.setPhone("13812345678");
        var result = EmployeeController.EmployeeVO.from(emp);
        assertEquals("李*明", result.fullName());
        assertEquals("138****5678", result.phone());
    }
}
