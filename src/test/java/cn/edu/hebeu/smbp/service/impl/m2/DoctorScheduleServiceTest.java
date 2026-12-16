package cn.edu.hebeu.smbp.service.impl.m2;

import cn.edu.hebeu.smbp.dto.m2.CreateSchedule;
import cn.edu.hebeu.smbp.mapper.m2.ScheduleReadMapper;

import cn.edu.hebeu.smbp.dto.m2.ScheduleSlotSnapshot;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.function.Executable;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DoctorScheduleServiceTest {
    final DoctorScheduleMapper schedules = mock();
    final ScheduleReadMapper reads = mock();
    final DepartmentMapper departments = mock();
    final RegistrationMapper registrations = mock();
    final DoctorScheduleService service = new DoctorScheduleService(schedules, reads, departments, registrations);
    final DoctorSchedule slot = new DoctorSchedule();
    final LocalDate tomorrow = LocalDate.now().plusDays(1);
    final LocalDate yesterday = LocalDate.now().minusDays(1);

    @BeforeEach
    void setup() {
        slot.setDoctorId(8L);
        slot.setDeptId(9L);
        slot.setScheduleId(6L);
        slot.setWorkDate(tomorrow);
        slot.setTimeSlot(1);
        slot.setStatus(1);
        slot.setTotalSlots(10);
        slot.setRemainingSlots(4);
        when(schedules.selectOne(any())).thenReturn(slot);
    }

    private void fails(int code, Executable action) {
        assertEquals(code, assertThrows(BizException.class, action).getErrorCode().getCode());
    }

    @Test
    void cannotDeductExpiredClosedOrMissing() {
        slot.setWorkDate(yesterday);
        fails(2004, () -> service.deductSlot(6L));
        slot.setWorkDate(tomorrow);
        slot.setStatus(2);
        fails(2004, () -> service.deductSlot(6L));
        when(schedules.selectOne(any())).thenReturn(null);
        fails(1004, () -> service.deductSlot(6L));
        verify(schedules, never()).update(isNull(), any());
    }

    @Test
    void lastSlotLostToConcurrentBooking() {
        when(schedules.update(isNull(), any())).thenAnswer(call -> {
            UpdateWrapper<DoctorSchedule> q = call.getArgument(1);
            assertTrue(q.getSqlSet().contains("remaining_slots - 1"));
            assertTrue(q.getSqlSegment().contains("remaining_slots >"));
            assertTrue(q.getSqlSegment().contains("status ="));
            return 0;
        });
        fails(2005, () -> service.deductSlot(6L));
    }

    @Test
    void releaseNeverOverfills() {
        when(schedules.update(isNull(), any())).thenAnswer(call -> {
            UpdateWrapper<DoctorSchedule> q = call.getArgument(1);
            assertTrue(q.getSqlSet().contains("remaining_slots + 1"));
            assertTrue(q.getSqlSegment().contains("remaining_slots < total_slots"));
            return 0;
        });
        fails(1006, () -> service.releaseSlot(6L));
    }

    @Test
    void cannotShrinkBelowBooked() {
        fails(2006, () -> service.updateSchedule(6L, 5, null));
        verify(schedules, never()).update(isNull(), any());
    }

    @Test
    void recomputesRemainingAndChecksOldValues() {
        when(schedules.update(isNull(), any())).thenAnswer(call -> {
            UpdateWrapper<DoctorSchedule> q = call.getArgument(1);
            assertTrue(q.getSqlSet().contains("remaining_slots"));
            assertTrue(q.getParamNameValuePairs().values().containsAll(List.of(13, 7)));
            assertTrue(q.getSqlSegment().contains("remaining_slots ="));
            assertTrue(q.getSqlSegment().contains("total_slots ="));
            return 1;
        });
        service.updateSchedule(6L, 13, null);
    }

    @Test
    void cannotCloseWithUnfinishedRegistration() {
        when(registrations.exists(any())).thenAnswer(call -> {
            QueryWrapper<Registration> q = call.getArgument(0);
            assertTrue(q.getSqlSegment().contains("status IN"));
            assertTrue(q.getParamNameValuePairs().values().containsAll(List.of(6L, 0, 1)));
            return true;
        });
        fails(2004, () -> service.updateSchedule(6L, null, 2));
        verify(schedules, never()).update(isNull(), any());
    }

    @Test
    void fullFutureScheduleStillProtectsDoctor() {
        slot.setRemainingSlots(0);
        when(schedules.selectList(any())).thenReturn(List.of(slot));
        assertTrue(service.hasActiveSchedule(8L));
        verifyNoInteractions(reads);
    }

    @Test
    void pendingProtectsDoctorEvenWhenSlotExpired() {
        slot.setWorkDate(yesterday);
        when(schedules.selectList(any())).thenReturn(List.of(slot));
        when(reads.hasPending(8L, 0, 1)).thenReturn(true, false);
        assertTrue(service.hasActiveSchedule(8L));
        assertFalse(service.hasActiveSchedule(8L));
        verify(schedules, never()).update(isNull(), any());
    }

    @Test
    void availableRemovesExpiredSlots() {
        var past = new ScheduleSlotSnapshot();
        past.setWorkDate(yesterday);
        past.setTimeSlot(3);
        var future = new ScheduleSlotSnapshot();
        future.setWorkDate(tomorrow);
        future.setTimeSlot(1);
        when(reads.available(eq(9L), isNull(), eq(8L), any(), eq(1))).thenReturn(List.of(past, future));
        assertEquals(List.of(future), service.available(9L, null, 8L));
    }

    private CreateSchedule request(LocalDate day) {
        return new CreateSchedule(8L, 9L, day, 1, new BigDecimal("9.555"), 10);
    }

    @Test
    void openingRequiresActiveDoctorDepartmentAndFutureSlot() {
        fails(2006, () -> service.createSchedule(request(tomorrow)));
        when(reads.activeDoctor(8L, 1, "DOCTOR")).thenReturn(8L);
        fails(2006, () -> service.createSchedule(request(tomorrow)));
        Department dept = new Department();
        dept.setStatus(1);
        when(departments.selectOne(any())).thenReturn(dept);
        fails(2004, () -> service.createSchedule(request(yesterday)));
        when(schedules.insert(any(DoctorSchedule.class))).thenAnswer(call -> {
            DoctorSchedule created = call.getArgument(0);
            assertEquals(10, created.getRemainingSlots());
            assertEquals(1, created.getStatus());
            assertEquals(new BigDecimal("9.56"), created.getRegFee());
            created.setScheduleId(6L);
            return 1;
        }).thenThrow(new DuplicateKeyException("duplicate"));
        assertEquals(6L, service.createSchedule(request(tomorrow)));
        fails(2003, () -> service.createSchedule(request(tomorrow)));
    }
}
