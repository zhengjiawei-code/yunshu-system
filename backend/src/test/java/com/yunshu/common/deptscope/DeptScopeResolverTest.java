package com.yunshu.common.deptscope;

import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeptScopeResolverTest {

    /** 1 总部 → 10 分公司 → 100 网点；1 还下挂 20 分公司 */
    private static final Map<Long, List<Long>> TREE = Map.of(
            1L, List.of(10L, 20L),
            10L, List.of(100L),
            20L, List.of(),
            100L, List.of());

    private static final List<Long> ALL_IDS = List.of(1L, 10L, 20L, 100L);

    private static final Function<Long, Collection<Long>> CHILDREN =
            id -> TREE.getOrDefault(id, List.of());

    @Test
    void fromCodeFallsBackToAllForLegacyOrUnknown() {
        assertEquals(DeptScopeType.ALL, DeptScopeType.fromCode(null));
        assertEquals(DeptScopeType.ALL, DeptScopeType.fromCode(99));
        assertEquals(DeptScopeType.SELF, DeptScopeType.fromCode(2));
        assertEquals(DeptScopeType.SELF_AND_CHILDREN, DeptScopeType.fromCode(3));
        assertEquals(DeptScopeType.SPECIFIED, DeptScopeType.fromCode(4));
    }

    @Test
    void allReturnsEveryDept() {
        Set<Long> ids = DeptScopeResolver.visibleDeptIds(
                DeptScopeType.ALL, List.of(), 10L, ALL_IDS, CHILDREN);
        assertEquals(Set.copyOf(ALL_IDS), ids);
    }

    @Test
    void selfReturnsCurrentDeptOnly() {
        Set<Long> ids = DeptScopeResolver.visibleDeptIds(
                DeptScopeType.SELF, List.of(), 10L, ALL_IDS, CHILDREN);
        assertEquals(Set.of(10L), ids);
    }

    @Test
    void selfAndChildrenRecursesWholeSubtree() {
        Set<Long> ids = DeptScopeResolver.visibleDeptIds(
                DeptScopeType.SELF_AND_CHILDREN, List.of(), 1L, ALL_IDS, CHILDREN);
        assertEquals(Set.of(1L, 10L, 20L, 100L), ids);

        assertEquals(Set.of(20L), DeptScopeResolver.visibleDeptIds(
                DeptScopeType.SELF_AND_CHILDREN, List.of(), 20L, ALL_IDS, CHILDREN));
    }

    @Test
    void specifiedUsesConfiguredDeptsOnly() {
        assertEquals(Set.of(20L, 100L), DeptScopeResolver.visibleDeptIds(
                DeptScopeType.SPECIFIED, List.of(20L, 100L), 1L, ALL_IDS, CHILDREN));
        assertTrue(DeptScopeResolver.visibleDeptIds(
                DeptScopeType.SPECIFIED, null, 1L, ALL_IDS, CHILDREN).isEmpty());
    }

    @Test
    void subtreeHandlesCyclesWithoutHanging() {
        Map<Long, List<Long>> cyclic = Map.of(1L, List.of(10L), 10L, List.of(1L));
        Set<Long> ids = DeptScopeResolver.visibleDeptIds(
                DeptScopeType.SELF_AND_CHILDREN, List.of(), 1L, List.of(1L, 10L),
                id -> cyclic.getOrDefault(id, List.of()));
        assertEquals(Set.of(1L, 10L), ids);
    }

    @Test
    void coversRespectsEachMode() {
        assertTrue(DeptScopeResolver.covers(DeptScopeType.ALL, null, null, 100L, CHILDREN));
        assertTrue(DeptScopeResolver.covers(DeptScopeType.SELF, null, 10L, 10L, CHILDREN));
        assertFalse(DeptScopeResolver.covers(DeptScopeType.SELF, null, 10L, 100L, CHILDREN));
        assertTrue(DeptScopeResolver.covers(DeptScopeType.SELF_AND_CHILDREN, null, 1L, 100L, CHILDREN));
        assertFalse(DeptScopeResolver.covers(DeptScopeType.SELF_AND_CHILDREN, null, 10L, 20L, CHILDREN));
        assertTrue(DeptScopeResolver.covers(DeptScopeType.SPECIFIED, List.of(100L), 1L, 100L, CHILDREN));
        assertFalse(DeptScopeResolver.covers(DeptScopeType.SPECIFIED, List.of(20L), 1L, 100L, CHILDREN));
        assertFalse(DeptScopeResolver.covers(DeptScopeType.ALL, null, null, null, CHILDREN));
    }
}
