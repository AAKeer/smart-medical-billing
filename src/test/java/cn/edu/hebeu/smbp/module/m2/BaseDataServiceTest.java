package cn.edu.hebeu.smbp.module.m2;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static cn.edu.hebeu.smbp.common.constant.RedisKeys.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BaseDataServiceTest {
    final DepartmentMapper depts = mock();
    final MedicalItemMapper items = mock();
    final NoticeMapper notices = mock();
    final StringRedisTemplate redis = mock();
    final ValueOperations<String, String> values = mock();
    final ObjectMapper json = new ObjectMapper();
    final BaseCache cache = new BaseCache(redis, json);
    final BaseDataService service = new BaseDataService(depts, items, cache);
    final NoticeService news = new NoticeService(notices, cache);

    @BeforeEach
    void setup() {
        when(redis.opsForValue()).thenReturn(values);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void missLoadsMaskedDepartmentThenHitSkipsDatabase() throws Exception {
        Department dept = new Department();
        dept.setDeptId(3L);
        dept.setLeaderName("王明");
        when(depts.selectList(any())).thenReturn(List.of(dept));
        var result = service.listActiveDepts();
        assertEquals("王*", result.get(0).getLeaderName());
        String encoded = json.writeValueAsString(result);
        verify(values).set(BASE_DEPTS, encoded, Duration.ofMinutes(60));
        when(values.get(BASE_DEPTS)).thenReturn(encoded);
        assertEquals(result, service.listActiveDepts());
        verify(depts).selectList(any());
    }

    @Test
    void redisReadAndWriteFailuresStillReturnDatabaseRows() {
        when(values.get(BASE_ITEMS)).thenThrow(new IllegalStateException());
        doThrow(new IllegalStateException()).when(values).set(eq(BASE_ITEMS), anyString(), any(Duration.class));
        var rows = List.of(new MedicalItem());
        when(items.selectList(any())).thenReturn(rows);
        assertSame(rows, service.listActiveItems());
        verify(values).set(eq(BASE_ITEMS), anyString(), eq(Duration.ofMinutes(60)));
    }

    @Test
    void corruptCacheFallsBackAndCachesEmptyNoticeList() {
        when(values.get(BASE_NOTICES)).thenReturn("bad-json");
        assertTrue(news.listPublished().isEmpty());
        verify(notices).selectList(any());
        verify(values).set(BASE_NOTICES, "[]", Duration.ofMinutes(60));
    }

    @Test
    void dataChangesInvalidateOnlyAfterCommit() {
        Department dept = new Department();
        dept.setStatus(1);
        when(depts.selectOne(any())).thenReturn(dept);
        when(depts.insert(any(Department.class))).thenReturn(1);
        service.saveDept(null, new BaseDataController.DepartmentForm("D", "内科", 1, null, null, null));
        when(items.insert(any(MedicalItem.class))).thenAnswer(call -> {
            MedicalItem item = call.getArgument(0);
            assertEquals(new BigDecimal("3.46"), item.getUnitPrice());
            assertEquals(new BigDecimal("0.80"), item.getReimburseRatio());
            return 1;
        });
        var form = new BaseDataController.ItemForm("I", "检查", 1, 3L,
                new BigDecimal("3.455"), 1, new BigDecimal("0.8"), null);
        service.saveItem(null, form);
        dept.setStatus(0);
        assertThrows(BizException.class, () -> service.saveItem(null, form));
        verify(redis, never()).delete(anyString());
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit());
        verify(redis).delete(BASE_ITEMS);
        verify(redis).delete(BASE_DEPTS);
    }

    @Test
    void disabledItemCannotBeBilled() {
        MedicalItem item = new MedicalItem();
        item.setStatus(0);
        when(items.selectById(8L)).thenReturn(item);
        assertEquals(2004, assertThrows(BizException.class,
                () -> service.getActiveItemSnapshot(8L)).getErrorCode().getCode());
        verifyNoInteractions(redis);
    }

    @Test
    void draftThenPublishUsesCurrentEmployeeAndTime() {
        var login = new LoginUser(1L, "admin", "ADMIN", 12L, null);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(login, null, List.of()));
        when(notices.insert(any(Notice.class))).thenAnswer(call -> {
            Notice draft = call.getArgument(0);
            assertEquals(0, draft.getStatus());
            assertEquals(12L, draft.getPublisherId());
            assertNull(draft.getPublishedAt());
            draft.setNoticeId(6L);
            when(notices.selectById(6L)).thenReturn(draft);
            return 1;
        });
        assertEquals(6L, news.create(new NoticeController.NoticeForm("公告", "内容")));
        when(notices.update(isNull(), any())).thenAnswer(call -> {
            UpdateWrapper<Notice> update = call.getArgument(1);
            assertTrue(update.getSqlSet().contains("published_at"));
            var params = update.getParamNameValuePairs().values();
            assertTrue(params.contains(12L));
            assertTrue(params.contains(1));
            assertTrue(params.stream().anyMatch(LocalDateTime.class::isInstance));
            return 1;
        });
        news.publishOrOffline(6L, 1);
        verify(redis, never()).delete(anyString());
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit());
        verify(redis, times(2)).delete(BASE_NOTICES);
    }
}
