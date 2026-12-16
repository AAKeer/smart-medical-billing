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

    @GetMapping("/notices")
    @PreAuthorize("permitAll()")
    public Result<List<Notice>> published() {
        return Result.ok(service.listPublished());
    }

    @GetMapping("/admin/notices")
    public Result<PageResult<Notice>> list(@Valid PageQuery query) {
        return Result.ok(service.list(query));
    }

    @PostMapping("/admin/notices")
    @AntiRepeat(biz = "notice-create", key = "#req.title()")
    public Result<Long> create(@Valid @RequestBody NoticeForm req) {
        return Result.ok(service.create(req));
    }

    @PutMapping("/admin/notices/{noticeId}")
    @AntiRepeat(biz = "notice-edit", key = "#noticeId")
    public Result<Void> edit(@PathVariable Long noticeId, @Valid @RequestBody NoticeForm req) {
        service.edit(noticeId, req);
        return Result.ok();
    }

    @DeleteMapping("/admin/notices/{noticeId}")
    @AntiRepeat(biz = "notice-delete", key = "#noticeId")
    public Result<Void> delete(@PathVariable Long noticeId) {
        service.delete(noticeId);
        return Result.ok();
    }

    @PutMapping("/admin/notices/{noticeId}/status")
    @AntiRepeat(biz = "notice-status", key = "#noticeId")
    public Result<Void> status(@PathVariable Long noticeId, @Valid @RequestBody NoticeStatusReq req) {
        service.publishOrOffline(noticeId, req.status());
        return Result.ok();
    }
}
