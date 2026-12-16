package cn.edu.hebeu.smbp.common.result;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 全局统一分页查询入参（默认 pageNum=1, pageSize=10, 最大 100）。
 */
@Data
public class PageQuery {

    @Min(value = 1, message = "页码不能小于 1")
    private Integer pageNum = 1;

    @Min(value = 1, message = "每页条数不能小于 1")
    @Max(value = 100, message = "每页条数不能超过 100")
    private Integer pageSize = 10;

    public <T> Page<T> toPage() {
        long current = (pageNum == null || pageNum < 1) ? 1L : pageNum;
        long size = (pageSize == null || pageSize < 1) ? 10L : Math.min(pageSize, 100);
        return new Page<>(current, size);
    }
}
