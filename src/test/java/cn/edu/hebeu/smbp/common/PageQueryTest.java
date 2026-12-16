package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.result.PageQuery;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageQueryTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void usesDefaultsAndBoundsCorrectly() {
        PageQuery query = new PageQuery();
        assertEquals(1, query.getPageNum());
        assertEquals(10, query.getPageSize());

        Page<Object> page = query.toPage();
        assertEquals(1L, page.getCurrent());
        assertEquals(10L, page.getSize());
        assertTrue(validator.validate(query).isEmpty());
    }

    @Test
    void rejectsOutOfRangePaginationParameters() {
        PageQuery zeroPage = new PageQuery();
        zeroPage.setPageNum(0);
        Set<ConstraintViolation<PageQuery>> v1 = validator.validate(zeroPage);
        assertFalse(v1.isEmpty());

        PageQuery oversized = new PageQuery();
        oversized.setPageSize(101);
        Set<ConstraintViolation<PageQuery>> v2 = validator.validate(oversized);
        assertFalse(v2.isEmpty());
    }
}
