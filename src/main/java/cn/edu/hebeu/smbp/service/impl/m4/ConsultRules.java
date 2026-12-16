package cn.edu.hebeu.smbp.service.impl.m4;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.Prescription;
import cn.edu.hebeu.smbp.mapper.PrescriptionMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;

final class ConsultRules {
    private ConsultRules() {}

    static <T> T require(T value) {
        if (value == null) throw new BizException(NOT_FOUND);
        return value;
    }

    static void changed(int rows) {
        if (rows != 1) throw new BizException(CONCURRENT_CONFLICT);
    }

    static void checkId(Long id) {
        if (id == null || id <= 0) throw new BizException(PARAM_INVALID);
    }

    static Prescription lockRx(PrescriptionMapper mapper, Long id) {
        checkId(id);
        return require(mapper.selectOne(new QueryWrapper<Prescription>().eq("rx_id", id).last("FOR UPDATE")));
    }
}
