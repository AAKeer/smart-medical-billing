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

    /**
     * 方法描述: 按发布时间倒序查询并缓存已发布公告
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 已发布公告列表
     **/
    public List<Notice> listPublished() {
        return cache.list(BASE_NOTICES, Notice.class, () -> notices.selectList(new QueryWrapper<Notice>()
                .eq("status", PUBLISHED).orderByDesc("published_at", "notice_id")));
    }

    /**
     * 方法描述: 分页查询管理端公告
     * @param query 分页条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 公告分页结果
     **/
    public PageResult<Notice> list(PageQuery query) {
        return PageResult.from(notices.selectPage(query.toPage(), new QueryWrapper<Notice>().orderByDesc("notice_id")));
    }

    /**
     * 方法描述: 以当前员工作为发布人保存公告草稿
     * @param req 公告标题和正文
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新公告 ID
     **/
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

    /**
     * 方法描述: 按原状态更新公告标题与正文
     * @param id 公告 ID
     * @param req 公告标题和正文
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void edit(Long id, NoticeForm req) {
        invalidate(notices.update(null, current(id).set("title", req.title()).set("content", req.content())));
    }

    /**
     * 方法描述: 变更公告状态，发布时记录发布人和时间
     * @param id 公告 ID
     * @param status 目标状态
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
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

    /**
     * 方法描述: 按原状态删除公告并在提交后清除缓存
     * @param id 公告 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        invalidate(notices.delete(current(id)));
    }

    private void invalidate(int rows) {
        if (rows != 1) throw new BizException(CONCURRENT_CONFLICT);
        cache.evictAfterCommit(BASE_NOTICES);
    }
}
