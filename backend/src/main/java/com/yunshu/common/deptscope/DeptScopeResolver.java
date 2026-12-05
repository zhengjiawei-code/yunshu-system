package com.yunshu.common.deptscope;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * 使用范围判定的公共逻辑（与存储/ORM 解耦，便于单测和跨模块复用）。
 *
 * <p>输入：范围类型、指定机构明细、范围锚点机构（资源归属机构或当前登录人机构）、
 * 全量机构 ID、机构子节点加载器；输出：该范围配置下可见的机构 ID 集合。</p>
 *
 * <p>锚点说明：配置类资源（收支方式、运力等）的「本机构」应传资源归属机构；
 * 用户自身可见范围可传当前登录人机构。不要在消费端混用。</p>
 */
public final class DeptScopeResolver {

    private DeptScopeResolver() {
    }

    /**
     * 计算可见机构集合。
     *
     * @param type             范围类型，null 按「全部机构」处理（兼容存量）
     * @param specifiedDeptIds 指定机构明细，仅 {@link DeptScopeType#SPECIFIED} 使用
     * @param anchorDeptId     范围锚点机构，{@link DeptScopeType#SELF} / {@link DeptScopeType#SELF_AND_CHILDREN} 使用
     * @param allDeptIds       全量机构 ID，{@link DeptScopeType#ALL} 使用
     * @param childrenLoader   按父机构加载直接子机构，{@link DeptScopeType#SELF_AND_CHILDREN} 递归使用
     */
    public static Set<Long> visibleDeptIds(DeptScopeType type,
                                           Collection<Long> specifiedDeptIds,
                                           Long anchorDeptId,
                                           Collection<Long> allDeptIds,
                                           Function<Long, Collection<Long>> childrenLoader) {
        DeptScopeType scope = type == null ? DeptScopeType.ALL : type;
        Set<Long> result = new LinkedHashSet<>();
        switch (scope) {
            case ALL -> {
                if (allDeptIds != null) {
                    allDeptIds.stream().filter(Objects::nonNull).forEach(result::add);
                }
            }
            case SELF -> {
                if (anchorDeptId != null) {
                    result.add(anchorDeptId);
                }
            }
            case SELF_AND_CHILDREN -> collectSubtree(anchorDeptId, childrenLoader, result);
            case SPECIFIED -> {
                if (specifiedDeptIds != null) {
                    specifiedDeptIds.stream().filter(Objects::nonNull).forEach(result::add);
                }
            }
        }
        return result;
    }

    /**
     * 判断目标机构是否落在范围配置内。
     */
    public static boolean covers(DeptScopeType type,
                                 Collection<Long> specifiedDeptIds,
                                 Long anchorDeptId,
                                 Long targetDeptId,
                                 Function<Long, Collection<Long>> childrenLoader) {
        if (targetDeptId == null) {
            return false;
        }
        DeptScopeType scope = type == null ? DeptScopeType.ALL : type;
        return switch (scope) {
            case ALL -> true;
            case SELF -> Objects.equals(anchorDeptId, targetDeptId);
            case SELF_AND_CHILDREN -> {
                Set<Long> subtree = new LinkedHashSet<>();
                collectSubtree(anchorDeptId, childrenLoader, subtree);
                yield subtree.contains(targetDeptId);
            }
            case SPECIFIED -> specifiedDeptIds != null && specifiedDeptIds.contains(targetDeptId);
        };
    }

    private static void collectSubtree(Long rootDeptId,
                                       Function<Long, Collection<Long>> childrenLoader,
                                       Set<Long> result) {
        if (rootDeptId == null) {
            return;
        }
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(rootDeptId);
        while (!queue.isEmpty()) {
            Long current = queue.poll();
            if (current == null || !result.add(current)) {
                continue;
            }
            Collection<Long> children = childrenLoader == null ? null : childrenLoader.apply(current);
            if (children == null) {
                continue;
            }
            children.stream().filter(Objects::nonNull).forEach(queue::add);
        }
    }
}
