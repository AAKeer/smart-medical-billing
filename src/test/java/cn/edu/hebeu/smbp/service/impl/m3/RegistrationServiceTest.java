package cn.edu.hebeu.smbp.service.impl.m3;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.dto.m2.ScheduleSlotSnapshot;
import cn.edu.hebeu.smbp.dto.m3.RegistrationQuery;
import cn.edu.hebeu.smbp.entity.Registration;
import cn.edu.hebeu.smbp.mapper.RegistrationMapper;
import cn.edu.hebeu.smbp.mapper.m3.RegistrationReadMapper;
import cn.edu.hebeu.smbp.service.m2.ScheduleSlotApi;
import cn.edu.hebeu.smbp.vo.m3.RegistrationVO;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.RegStatus.*;
import static cn.edu.hebeu.smbp.common.constant.BizStatus.RegChannel.*;
import static cn.edu.hebeu.smbp.common.constant.BizStatus.ScheduleStatus.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RegistrationServiceTest {
    final PatientService patients = mock(PatientService.class);
    final RegistrationMapper mapper = mock(RegistrationMapper.class);
    final RegistrationReadMapper reads = mock(RegistrationReadMapper.class);
    final ScheduleSlotApi slots = mock(ScheduleSlotApi.class);
    final RegistrationService service = new RegistrationService(patients, mapper, reads, slots);
    final Registration reg = new Registration();
    final ScheduleSlotSnapshot slot = new ScheduleSlotSnapshot();

    void login(String role) {
        LoginUser user = new LoginUser(1L, "tester", role, 8L, 2L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @BeforeEach
    void setup() {
        login("PATIENT");
        reg.setRegId(7L);
        reg.setPatientId(2L);
        reg.setScheduleId(3L);
        reg.setRegFee(BigDecimal.TEN);
        reg.setStatus(UNPAID);
        reg.setPayExpireAt(LocalDateTime.now().plusMinutes(1));
        slot.setStatus(OPEN);
        slot.setTimeSlot(1);
        slot.setRemainingSlots(2);
        slot.setRegFee(new BigDecimal("10.00"));
        slot.setWorkDate(LocalDate.now().plusDays(1));
        when(slots.getScheduleSnapshot(anyLong())).thenReturn(slot);
        when(mapper.selectOne(any())).thenReturn(reg);
        when(mapper.update(isNull(), any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void lockPatientBeforeConflictAndDeductBeforeQueueIncludingCancelled() {
        reg.setStatus(CANCELLED);
        reg.setQueueNo(6);
        service.book(2L, 3L, null);
        var order = inOrder(patients, reads, slots, mapper);
        order.verify(patients).lock(2L);
        order.verify(reads).conflict(2L, slot.getWorkDate(), 1, null, List.of(UNPAID, WAIT_VISIT));
        order.verify(slots).deductSlot(3L);
        order.verify(mapper).selectOne(argThat(w -> w.getSqlSegment().contains("queue_no DESC")));
        order.verify(mapper).insert(argThat((Registration r) -> r.getQueueNo() == 7 && r.getStatus() == UNPAID
                && r.getRegNo().startsWith("REG") && r.getRegChannel() == ONLINE && r.getOperatorId() == null
                && r.getPayExpireAt().isAfter(LocalDateTime.now().plusMinutes(14))
                && r.getPayExpireAt().isBefore(LocalDateTime.now().plusMinutes(15).plusSeconds(1))));
    }

    @ParameterizedTest
    @ValueSource(ints = {VISITED, CANCEL_WAIT_REFUND})
    void visitedOrPendingRefundDoesNotBlockSameSlot(int existingStatus) {
        reg.setStatus(existingStatus);
        reg.setQueueNo(3);
        when(reads.conflict(eq(2L), eq(slot.getWorkDate()), eq(1), isNull(), any()))
                .thenAnswer(inv -> inv.<List<Integer>>getArgument(4).contains(existingStatus));

        service.book(2L, 3L, null);

        verify(slots).deductSlot(3L);
        verify(mapper).insert(argThat((Registration r) -> r.getQueueNo() == 4 && r.getStatus() == UNPAID));
    }

    @Test
    void windowStoresOperatorAndStartsQueueAtOne() {
        when(mapper.selectOne(any())).thenReturn(null);
        service.book(2L, 3L, 8L);
        verify(mapper).insert(argThat((Registration r) -> r.getQueueNo() == 1 && r.getRegChannel() == WINDOW
                && r.getOperatorId() == 8 && r.getRegFee().equals(slot.getRegFee())));
    }

    @Test
    void duplicateClosedExpiredOrFullDoesNotConsumeSlots() {
        when(reads.conflict(eq(2L), any(), eq(1), isNull(), any())).thenReturn(true, false);
        assertEquals(BIZ_ALREADY_EXISTS, assertThrows(BizException.class, () -> service.book(2L, 3L, null)).getErrorCode());
        slot.setRemainingSlots(0);
        assertEquals(RESOURCE_INSUFFICIENT, assertThrows(BizException.class, () -> service.book(2L, 3L, null)).getErrorCode());
        slot.setStatus(CLOSED);
        assertEquals(BIZ_STATUS_INVALID, assertThrows(BizException.class, () -> service.book(2L, 3L, null)).getErrorCode());
        slot.setStatus(OPEN);
        slot.setWorkDate(LocalDate.now().minusDays(1));
        assertThrows(BizException.class, () -> service.book(2L, 3L, null));
        verify(slots, never()).deductSlot(anyLong());
        verifyNoInteractions(mapper);
    }

    @Test
    void unpaidMoveRefreshesFeeAndDeadlineWithDatabaseGuard() {
        when(mapper.selectOne(any())).thenReturn(reg, (Registration) null);
        slot.setRegFee(BigDecimal.ONE);
        service.reschedule(7L, 5L);
        var order = inOrder(patients, mapper, reads, slots);
        order.verify(patients).lock(2L);
        order.verify(mapper).selectOne(argThat(w -> w.getSqlSegment().contains("FOR UPDATE")));
        order.verify(reads).conflict(2L, slot.getWorkDate(), 1, 7L, List.of(UNPAID, WAIT_VISIT));
        order.verify(slots).releaseSlot(3L);
        order.verify(slots).deductSlot(5L);
        order.verify(mapper).update(isNull(), argThat(w -> w.getSqlSegment().contains("pay_expire_at > NOW()")
                && w.getSqlSet().contains("reg_fee") && w.getSqlSet().contains("pay_expire_at")));
        assertEquals(new BigDecimal("1.00"), reg.getRegFee());
        assertEquals(1, reg.getQueueNo());
    }

    @Test
    void paidMoveIgnoresOldDeadlineAndPreservesFee() {
        reg.setStatus(WAIT_VISIT);
        reg.setPayExpireAt(LocalDateTime.now().minusDays(1));
        when(mapper.selectOne(any())).thenReturn(reg, (Registration) null);
        service.reschedule(7L, 1L);
        var order = inOrder(slots, mapper);
        order.verify(slots).deductSlot(1L);
        order.verify(slots).releaseSlot(3L);
        order.verify(mapper).update(isNull(), argThat(w -> !w.getSqlSegment().contains("pay_expire_at")
                && !w.getSqlSet().contains("reg_fee") && !w.getSqlSet().contains("pay_expire_at")));
    }

    @Test
    void rejectSameExpiredDifferentFeeOrVisitedBeforeMoving() {
        assertThrows(BizException.class, () -> service.reschedule(7L, 3L));
        reg.setPayExpireAt(LocalDateTime.now().minusMinutes(1));
        assertThrows(BizException.class, () -> service.reschedule(7L, 4L));
        reg.setStatus(WAIT_VISIT);
        slot.setRegFee(BigDecimal.ONE);
        assertEquals(BIZ_RULE_INVALID, assertThrows(BizException.class, () -> service.reschedule(7L, 4L)).getErrorCode());
        reg.setStatus(VISITED);
        assertThrows(BizException.class, () -> service.reschedule(7L, 4L));
        assertThrows(BizException.class, () -> service.cancel(7L));
        verify(slots, never()).releaseSlot(anyLong());
        verify(slots, never()).deductSlot(anyLong());
    }

    @Test
    void foreignPatientCannotMoveOrCancel() {
        reg.setPatientId(44L);
        assertEquals(ACCOUNT_DISABLED_OR_FORBIDDEN, assertThrows(BizException.class, () -> service.cancel(7L)).getErrorCode());
        assertEquals(ACCOUNT_DISABLED_OR_FORBIDDEN, assertThrows(BizException.class, () -> service.reschedule(7L, 4L)).getErrorCode());
        verifyNoInteractions(slots);
    }

    private void expectTransition(int from, int to) {
        reg.setStatus(from);
        doAnswer(inv -> {
            UpdateWrapper<Registration> sql = inv.getArgument(1);
            sql.getSqlSegment();
            assertTrue(sql.getParamNameValuePairs().containsValue(from));
            assertTrue(sql.getParamNameValuePairs().containsValue(to));
            return 1;
        }).when(mapper).update(isNull(), any());
    }

    @Test
    void cancelReleasesOnlyOnSuccess() {
        when(mapper.update(isNull(), any())).thenReturn(0);
        assertThrows(BizException.class, () -> service.cancel(7L));
        verifyNoInteractions(slots);
        expectTransition(UNPAID, CANCELLED);
        service.cancel(7L);
        login("CASHIER");
        expectTransition(WAIT_VISIT, CANCEL_WAIT_REFUND);
        service.cancel(7L);
        verify(slots, times(2)).releaseSlot(3L);
    }

    @Test
    void noShowOnlyAfterSlotEndForWaitingPatient() {
        assertThrows(BizException.class, () -> service.noShow(7L));
        expectTransition(WAIT_VISIT, NO_SHOW);
        assertThrows(BizException.class, () -> service.noShow(7L));
        slot.setWorkDate(LocalDate.now().minusDays(1));
        service.noShow(7L);
        verify(slots).releaseSlot(3L);
    }

    @Test
    void overrideSpoofedFiltersAndMaskNames() {
        RegistrationQuery q = new RegistrationQuery();
        q.setDoctorId(77L);
        q.setStatus(VISITED);
        q.setPatientId(55L);
        Page<RegistrationVO> page = new Page<>();
        RegistrationVO row = new RegistrationVO();
        row.setFullName("张小明");
        row.setDoctorName("李医生");
        page.setRecords(List.of(row));
        when(reads.search(any(), eq(q), anyBoolean())).thenReturn(page);
        assertEquals("张*明", service.search(q).getRecords().get(0).getFullName());
        assertEquals("李*生", row.getDoctorName());
        assertEquals(2L, q.getPatientId());
        login("DOCTOR");
        q.setStatus(VISITED);
        service.search(q);
        assertEquals(8L, q.getDoctorId());
        assertEquals(VISITED, q.getStatus());
        q.setStatus(UNPAID);
        service.search(q);
        assertEquals(8L, q.getDoctorId());
        assertEquals(WAIT_VISIT, q.getStatus());
        verify(reads, times(2)).search(any(), eq(q), eq(true));
    }
}
