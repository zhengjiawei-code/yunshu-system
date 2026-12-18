package com.yunshu.modules.capacity.support;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.capacity.constant.UsageScope;
import com.yunshu.modules.capacity.entity.SysVehicleScopeDept;
import com.yunshu.modules.capacity.mapper.SysVehicleScopeDeptMapper;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.service.UserOrgService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 使用范围判定与自定义机构清单维护。
 * 判定口径：2 本机构、3 本机构及下级（沿 parent_id 上溯）、4 自定义清单；null 归属部门仅允许 1/4。
 */
@Service
@RequiredArgsConstructor
public class VehicleScopeService {

    public static final String BIZ_VEHICLE = "VEHICLE";

    public static final String BIZ_MODEL = "MODEL";

    /** 司机档案：与车辆共用 sys_vehicle_scope_dept 自定义机构清单 */
    public static final String BIZ_DRIVER = "DRIVER";

    private final SysVehicleScopeDeptMapper scopeMapper;

    private final UserOrgService userOrgService;

    /** 一次加载某类业务全部自定义清单，供列表批量过滤 */
    public Map<Long, Set<Long>> scopeMap(String bizType) {
        List<SysVehicleScopeDept> rows = scopeMapper.selectList(Wrappers.<SysVehicleScopeDept>lambdaQuery()
                .eq(SysVehicleScopeDept::getBizType, bizType));
        Map<Long, Set<Long>> result = new HashMap<>();
        for (SysVehicleScopeDept row : rows) {
            if (row.getBizId() == null || row.getDeptId() == null) {
                continue;
            }
            result.computeIfAbsent(row.getBizId(), key -> new HashSet<>()).add(row.getDeptId());
        }
        return result;
    }

    public List<Long> scopeDeptIds(String bizType, Long bizId) {
        if (bizId == null) {
            return List.of();
        }
        return scopeMapper.selectList(Wrappers.<SysVehicleScopeDept>lambdaQuery()
                        .eq(SysVehicleScopeDept::getBizType, bizType)
                        .eq(SysVehicleScopeDept::getBizId, bizId)
                        .orderByAsc(SysVehicleScopeDept::getDeptId))
                .stream()
                .map(SysVehicleScopeDept::getDeptId)
                .toList();
    }

    /** 使用范围非 4 时清空清单；4 时按入参重建 */
    public void replaceScope(String bizType, Long bizId, Integer usageScope, List<Long> deptIds) {
        scopeMapper.delete(Wrappers.<SysVehicleScopeDept>lambdaQuery()
                .eq(SysVehicleScopeDept::getBizType, bizType)
                .eq(SysVehicleScopeDept::getBizId, bizId));
        if (!Integer.valueOf(UsageScope.CUSTOM).equals(usageScope)) {
            return;
        }
        Set<Long> unique = new LinkedHashSet<>();
        if (deptIds != null) {
            deptIds.stream().filter(id -> id != null).forEach(unique::add);
        }
        LocalDateTime now = LocalDateTime.now();
        for (Long deptId : unique) {
            SysVehicleScopeDept row = new SysVehicleScopeDept();
            row.setBizType(bizType);
            row.setBizId(bizId);
            row.setDeptId(deptId);
            row.setCreateTime(now);
            scopeMapper.insert(row);
        }
    }

    public boolean available(Integer usageScope, Long ownerDeptId, Long currentDeptId,
                             Set<Long> customDeptIds) {
        return available(usageScope, ownerDeptId, currentDeptId, customDeptIds, userOrgService.deptMap());
    }

    public boolean available(Integer usageScope, Long ownerDeptId, Long currentDeptId,
                             Set<Long> customDeptIds, Map<Long, SysDept> deptMap) {
        int scope = usageScope == null ? UsageScope.ALL : usageScope;
        if (scope == UsageScope.ALL) {
            return true;
        }
        if (currentDeptId == null) {
            return false;
        }
        Set<Long> custom = customDeptIds == null ? Set.of() : customDeptIds;
        if (ownerDeptId == null) {
            return scope == UsageScope.CUSTOM && custom.contains(currentDeptId);
        }
        if (scope == UsageScope.OWN) {
            return ownerDeptId.equals(currentDeptId);
        }
        if (scope == UsageScope.SUBTREE) {
            return inSubtree(currentDeptId, ownerDeptId, deptMap);
        }
        if (scope == UsageScope.CUSTOM) {
            return custom.contains(currentDeptId);
        }
        return false;
    }

    /** 保存前校验：范围合法、自定义清单非空、全局车型不得用 2/3 */
    public void validateScope(Integer usageScope, Long ownerDeptId, List<Long> deptIds) {
        if (!UsageScope.isValid(usageScope)) {
            throw new BizException("使用范围不合法");
        }
        if (ownerDeptId == null
                && (usageScope == UsageScope.OWN || usageScope == UsageScope.SUBTREE)) {
            throw new BizException("全局车型只能选择「全部」或「自定义机构」使用范围");
        }
        if (usageScope != UsageScope.CUSTOM) {
            return;
        }
        if (deptIds == null || deptIds.stream().noneMatch(id -> id != null)) {
            throw new BizException("自定义机构使用范围至少选择一个机构");
        }
        Map<Long, SysDept> depts = userOrgService.deptMap();
        List<Long> invalid = new ArrayList<>();
        for (Long deptId : deptIds) {
            if (deptId != null && !depts.containsKey(deptId)) {
                invalid.add(deptId);
            }
        }
        if (!invalid.isEmpty()) {
            throw new BizException("所选机构不存在：" + invalid);
        }
    }

    private boolean inSubtree(Long currentDeptId, Long ownerDeptId, Map<Long, SysDept> deptMap) {
        Long cursor = currentDeptId;
        Set<Long> visited = new HashSet<>();
        while (cursor != null && cursor != 0L && visited.add(cursor)) {
            if (cursor.equals(ownerDeptId)) {
                return true;
            }
            SysDept dept = deptMap.get(cursor);
            if (dept == null) {
                return false;
            }
            cursor = dept.getParentId();
        }
        return false;
    }
}
