package cn.edu.hebeu.smbp.module.m2;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.*;
import cn.edu.hebeu.smbp.entity.Notice;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.NoticeStatus.*;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class NoticeController {
    private final NoticeService service;

    public record NoticeForm(@NotBlank @Size(max = 120) String title, @NotBlank String content) {}
    public record NoticeStatusReq(@NotNull @Min(PUBLISHED) @Max(OFFLINE) Integer status) {}

    /**
     * 方法描述: 公开查询已发布公告
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 已发布公告列表
     **/
    @GetMapping("/notices")
    @PreAuthorize("permitAll()")
    public Result<List<Notice>> published() {
        return Result.ok(service.listPublished());
    }

    /**
     * 方法描述: 分页查询各状态公告
     * @param query 分页条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 公告分页结果
     **/
    @GetMapping("/admin/notices")
    public Result<PageResult<Notice>> list(@Valid PageQuery query) {
        return Result.ok(service.list(query));
    }

    /**
     * 方法描述: 新增公告草稿
     * @param req 公告标题和正文
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新公告 ID
     **/
    @PostMapping("/admin/notices")
    @AntiRepeat(biz = "notice-create", key = "#req.title()")
    public Result<Long> create(@Valid @RequestBody NoticeForm req) {
        return Result.ok(service.create(req));
    }

    /**
     * 方法描述: 编辑公告内容
     * @param noticeId 公告 ID
     * @param req 公告标题和正文
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 编辑结果
     **/
    @PutMapping("/admin/notices/{noticeId}")
    @AntiRepeat(biz = "notice-edit", key = "#noticeId")
    public Result<Void> edit(@PathVariable Long noticeId, @Valid @RequestBody NoticeForm req) {
        service.edit(noticeId, req);
        return Result.ok();
    }

    /**
     * 方法描述: 删除指定公告
     * @param noticeId 公告 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 删除结果
     **/
    @DeleteMapping("/admin/notices/{noticeId}")
    @AntiRepeat(biz = "notice-delete", key = "#noticeId")
    public Result<Void> delete(@PathVariable Long noticeId) {
        service.delete(noticeId);
        return Result.ok();
    }

    /**
     * 方法描述: 发布或下架公告
     * @param noticeId 公告 ID
     * @param req 目标状态
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 公告状态变更结果
     **/
    @PutMapping("/admin/notices/{noticeId}/status")
    @AntiRepeat(biz = "notice-status", key = "#noticeId")
    public Result<Void> status(@PathVariable Long noticeId, @Valid @RequestBody NoticeStatusReq req) {
        service.publishOrOffline(noticeId, req.status());
        return Result.ok();
    }
}
