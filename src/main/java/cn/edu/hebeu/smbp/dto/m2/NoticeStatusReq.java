package cn.edu.hebeu.smbp.dto.m2;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.NoticeStatus.OFFLINE;
import static cn.edu.hebeu.smbp.common.constant.BizStatus.NoticeStatus.PUBLISHED;

public record NoticeStatusReq(@NotNull @Min(PUBLISHED) @Max(OFFLINE) Integer status) {
}
