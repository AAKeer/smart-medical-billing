package cn.edu.hebeu.smbp.module.m2;

import cn.edu.hebeu.smbp.api.m2.*;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import cn.edu.hebeu.smbp.entity.Department;
import cn.edu.hebeu.smbp.entity.MedicalItem;
import cn.edu.hebeu.smbp.mapper.DepartmentMapper;
import cn.edu.hebeu.smbp.mapper.MedicalItemMapper;
import cn.edu.hebeu.smbp.module.m2.BaseDataController.*;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.RoundingMode;
import java.util.List;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.ENABLE;
import static cn.edu.hebeu.smbp.common.constant.RedisKeys.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;

@Service
@RequiredArgsConstructor
public class BaseDataService implements BaseDataQueryApi {
    private final DepartmentMapper departments;
    private final MedicalItemMapper items;
    private final BaseCache cache;

    public List<Department> listActiveDepts() {
        return cache.list(BASE_DEPTS, Department.class, () -> {
            List<Department> rows = departments.selectList(new QueryWrapper<Department>()
                    .eq("status", ENABLE).orderByAsc("dept_id"));
            for (Department dept : rows) {
                dept.setLeaderName(DesensitizeUtil.maskName(dept.getLeaderName()));
                dept.setContactPhone(DesensitizeUtil.maskPhone(dept.getContactPhone()));
            }
            return rows;
        });
    }

    public List<MedicalItem> listActiveItems() {
        return cache.list(BASE_ITEMS, MedicalItem.class, () -> items.selectList(
                new QueryWrapper<MedicalItem>().eq("status", ENABLE).orderByAsc("item_id")));
    }

    @Override
    public MedicalItemSnapshot getActiveItemSnapshot(Long itemId) {
        MedicalItem i = items.selectById(itemId);
        if (i == null) throw new BizException(NOT_FOUND);
        if (i.getStatus() != ENABLE) throw new BizException(BIZ_STATUS_INVALID);
        return new MedicalItemSnapshot(i.getItemId(), i.getItemCode(), i.getItemName(), i.getCategory(),
                i.getDeptId(), i.getUnitPrice(), i.getIsReimbursable(), i.getReimburseRatio(), i.getStatus());
    }

    @Override
    public List<DeptBaseInfoDTO> getDeptStatsSummary() {
        return departments.selectList(new QueryWrapper<Department>().orderByAsc("dept_id")).stream()
                .map(d -> new DeptBaseInfoDTO(d.getDeptId(), d.getDeptCode(), d.getDeptName(),
                        d.getDeptType(), d.getStatus())).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveDept(Long id, DepartmentForm req) {
        Department d = id == null ? new Department() : departments.selectOne(
                new QueryWrapper<Department>().eq("dept_id", id).last("FOR UPDATE"));
        if (d == null) throw new BizException(NOT_FOUND);
        Integer oldStatus = d.getStatus();
        if (id == null) d.setStatus(ENABLE);
        if (req.deptCode() != null) d.setDeptCode(req.deptCode());
        if (req.deptName() != null) d.setDeptName(req.deptName());
        if (req.deptType() != null) d.setDeptType(req.deptType());
        if (req.leaderName() != null) d.setLeaderName(req.leaderName());
        if (req.contactPhone() != null) d.setContactPhone(req.contactPhone());
        if (req.status() != null) d.setStatus(req.status());
        if (!StringUtils.hasText(d.getDeptCode()) || !StringUtils.hasText(d.getDeptName()) || d.getDeptType() == null) {
            throw new BizException(PARAM_INVALID);
        }
        int rows = id == null ? departments.insert(d) : departments.update(d,
                new UpdateWrapper<Department>().eq("dept_id", id).eq("status", oldStatus));
        if (rows != 1) throw new BizException(CONCURRENT_CONFLICT);
        cache.evictAfterCommit(BASE_DEPTS);
        return d.getDeptId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveItem(Long id, ItemForm req) {
        MedicalItem item = id == null ? new MedicalItem() : items.selectOne(
                new QueryWrapper<MedicalItem>().eq("item_id", id).last("FOR UPDATE"));
        if (item == null) throw new BizException(NOT_FOUND);
        Integer oldStatus = item.getStatus();
        if (id == null) item.setStatus(ENABLE);
        if (req.itemCode() != null) item.setItemCode(req.itemCode());
        if (req.itemName() != null) item.setItemName(req.itemName());
        if (req.category() != null) item.setCategory(req.category());
        if (req.deptId() != null) item.setDeptId(req.deptId());
        if (req.unitPrice() != null) item.setUnitPrice(req.unitPrice().setScale(2, RoundingMode.HALF_UP));
        if (req.isReimbursable() != null) item.setIsReimbursable(req.isReimbursable());
        if (req.reimburseRatio() != null) item.setReimburseRatio(req.reimburseRatio().setScale(2, RoundingMode.HALF_UP));
        if (req.status() != null) item.setStatus(req.status());
        if (!StringUtils.hasText(item.getItemCode()) || !StringUtils.hasText(item.getItemName())
                || item.getDeptId() == null || item.getCategory() == null || item.getUnitPrice() == null
                || item.getIsReimbursable() == null || item.getReimburseRatio() == null) {
            throw new BizException(PARAM_INVALID);
        }
        Department dept = departments.selectOne(new QueryWrapper<Department>()
                .eq("dept_id", item.getDeptId()).last("FOR SHARE"));
        if (dept == null || dept.getStatus() != ENABLE) throw new BizException(BIZ_RULE_INVALID, "执行科室无效");
        int rows = id == null ? items.insert(item) : items.update(item,
                new UpdateWrapper<MedicalItem>().eq("item_id", id).eq("status", oldStatus));
        if (rows != 1) throw new BizException(CONCURRENT_CONFLICT);
        cache.evictAfterCommit(BASE_ITEMS);
        return item.getItemId();
    }
}
