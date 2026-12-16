package cn.edu.hebeu.smbp.module.m2;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.result.PageQuery;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import cn.edu.hebeu.smbp.entity.Notice;
import cn.edu.hebeu.smbp.mapper.NoticeMapper;
import cn.edu.hebeu.smbp.module.m2.NoticeController.NoticeForm;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.NoticeStatus.*;
import static cn.edu.hebeu.smbp.common.constant.RedisKeys.BASE_NOTICES;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;

@Service
@RequiredArgsConstructor
public class NoticeService {
    private final NoticeMapper notices;
    private final BaseCache cache;

    public List<Notice> listPublished() {
        return cache.list(BASE_NOTICES, Notice.class, () -> notices.selectList(new QueryWrapper<Notice>()
                .eq("status", PUBLISHED).orderByDesc("published_at", "notice_id")));
    }

    public PageResult<Notice> list(PageQuery query) {
        return PageResult.from(notices.selectPage(query.toPage(), new QueryWrapper<Notice>().orderByDesc("notice_id")));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(NoticeForm req) {
        Notice notice = new Notice();
        notice.setTitle(req.title());
        notice.setContent(req.content());
        notice.setPublisherId(SecurityContextUtil.getCurrentEmpId());
        notice.setStatus(DRAFT);
        invalidate(notices.insert(notice));
        return notice.getNoticeId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void edit(Long id, NoticeForm req) {
        invalidate(notices.update(null, current(id).set("title", req.title()).set("content", req.content())));
    }

    @Transactional(rollbackFor = Exception.class)
    public void publishOrOffline(Long id, int status) {
        UpdateWrapper<Notice> update = current(id).set("status", status);
        if (status == PUBLISHED) {
            update.set("published_at", LocalDateTime.now()).set("publisher_id", SecurityContextUtil.getCurrentEmpId());
        }
        invalidate(notices.update(null, update));
    }

    private UpdateWrapper<Notice> current(Long id) {
        Notice notice = notices.selectById(id);
        if (notice == null) throw new BizException(NOT_FOUND);
        return new UpdateWrapper<Notice>().eq("notice_id", id).eq("status", notice.getStatus());
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        invalidate(notices.delete(current(id)));
    }

    private void invalidate(int rows) {
        if (rows != 1) throw new BizException(CONCURRENT_CONFLICT);
        cache.evictAfterCommit(BASE_NOTICES);
    }
}
