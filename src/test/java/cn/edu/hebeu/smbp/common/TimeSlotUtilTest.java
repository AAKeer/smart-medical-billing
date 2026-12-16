package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.util.TimeSlotUtil;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimeSlotUtilTest {

    @Test
    void getSlotEndTimeMatchesFixedBoundaries() {
        LocalDate date = LocalDate.of(2026, 12, 16);
        assertEquals(LocalDateTime.of(2026, 12, 16, 12, 0, 0), TimeSlotUtil.getSlotEndTime(date, 1));
        assertEquals(LocalDateTime.of(2026, 12, 16, 18, 0, 0), TimeSlotUtil.getSlotEndTime(date, 2));
        assertEquals(LocalDateTime.of(2026, 12, 16, 22, 0, 0), TimeSlotUtil.getSlotEndTime(date, 3));
        assertThrows(BizException.class, () -> TimeSlotUtil.getSlotEndTime(date, 4));
    }

    @Test
    void isSlotExpiredChecksExactBoundary() {
        LocalDate date = LocalDate.of(2026, 12, 16);
        assertFalse(TimeSlotUtil.isSlotExpired(date, 1, LocalDateTime.of(2026, 12, 16, 11, 59, 59)));
        assertTrue(TimeSlotUtil.isSlotExpired(date, 1, LocalDateTime.of(2026, 12, 16, 12, 0, 0)));
    }

    @Test
    void calcPayExpireAtCapsAtSlotEnd() {
        LocalDate date = LocalDate.of(2026, 12, 16);
        LocalDateTime earlyNow = LocalDateTime.of(2026, 12, 16, 10, 0, 0);
        assertEquals(LocalDateTime.of(2026, 12, 16, 10, 15, 0), TimeSlotUtil.calcPayExpireAt(date, 1, earlyNow));

        LocalDateTime nearEndNow = LocalDateTime.of(2026, 12, 16, 11, 55, 0);
        assertEquals(LocalDateTime.of(2026, 12, 16, 12, 0, 0), TimeSlotUtil.calcPayExpireAt(date, 1, nearEndNow));
    }
}
