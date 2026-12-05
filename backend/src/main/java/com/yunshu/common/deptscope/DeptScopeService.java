package com.yunshu.common.deptscope;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 使用范围公共能力：统一从机构树计算「四档范围」可见机构集合。
 *
 * <p>后续运力、客户、收支方式等所有带范围配置的模块直接注入本服务，
 * 不允许各自实现部门树递归。</p>
 */
@Service
@RequiredArgsConstructor
public class DeptScopeService {

    private final SysDeptMapper deptMapper;

    /**
     * 按范围配置 + 锚点机构计算可见机构集合。
     *
     * <p>配置类资源（收支方式、运力等）的「本机构」传资源归属机构；
     * 需要按当前登录人计算时使用 {@link #visibleDeptIdsForCurrentUser}。</p>
     */
    public Set<Long> visibleDeptIds(DeptScopeType type,
                                    Collection<Long> specifiedDeptIds,
                                    Long anchorDeptId) {
        List<SysDept> depts = deptMapper.selectList(
                Wrappers.<SysDept>lambdaQuery().select(SysDept::getId, SysDept::getParentId));
        if (depts == null || depts.isEmpty()) {
            return new LinkedHashSet<>();
        }
        List<Long> allIds = depts.stream().map(SysDept::getId).toList();
        Map<Long, List<Long>> childrenByParent = new HashMap<>();
        for (SysDept dept : depts) {
            if (dept.getParentId() == null || dept.getId() == null) {
                continue;
            }
            childrenByParent.computeIfAbsent(dept.getParentId(), key -> new java.util.ArrayList<>())
                    .add(dept.getId());
        }
        return DeptScopeResolver.visibleDeptIds(
                type,
                specifiedDeptIds,
                anchorDeptId,
                allIds,
                parentId -> childrenByParent.getOrDefault(parentId, java.util.List.of()));
    }

    /**
     * 以当前登录人机构为锚点计算可见机构集合；无登录上下文时按空集合返回。
     */
    public Set<Long> visibleDeptIdsForCurrentUser(DeptScopeType type,
                                                  Collection<Long> specifiedDeptIds) {
        return visibleDeptIds(type, specifiedDeptIds, currentDeptId());
    }

    /**
     * 判断目标机构是否在范围配置内。
     */
    public boolean covers(DeptScopeType type,
                          Collection<Long> specifiedDeptIds,
                          Long anchorDeptId,
                          Long targetDeptId) {
        List<SysDept> depts = deptMapper.selectList(
                Wrappers.<SysDept>lambdaQuery().select(SysDept::getId, SysDept::getParentId));
        Map<Long, List<Long>> childrenByParent = depts == null ? Map.of() : depts.stream()
                .filter(dept -> dept.getParentId() != null && dept.getId() != null)
                .collect(Collectors.groupingBy(SysDept::getParentId,
                        Collectors.mapping(SysDept::getId, Collectors.toList())));
        return DeptScopeResolver.covers(
                type,
                specifiedDeptIds,
                anchorDeptId,
                targetDeptId,
                parentId -> childrenByParent.getOrDefault(parentId, List.of()));
    }

    /**
     * 以当前登录人机构为锚点判断目标机构是否在范围内。
     */
    public boolean coversForCurrentUser(DeptScopeType type,
                                        Collection<Long> specifiedDeptIds,
                                        Long targetDeptId) {
        return covers(type, specifiedDeptIds, currentDeptId(), targetDeptId);
    }

    /**
     * 当前登录人机构；无上下文（定时任务、系统任务）时返回 null。
     */
    public Long currentDeptId() {
        DataScopeContext context = DataScopeContext.current();
        return context == null ? null : context.getDeptId();
    }
}
