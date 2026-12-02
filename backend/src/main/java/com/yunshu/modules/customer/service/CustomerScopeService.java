package com.yunshu.modules.customer.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.customer.entity.BizCustomer;
import com.yunshu.modules.customer.entity.BizCustomerUseDept;
import com.yunshu.modules.customer.mapper.BizCustomerUseDeptMapper;
import com.yunshu.modules.system.dept.service.UserOrgService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/**
 * 客户可见性：客户表豁免数据权限后，由这里显式计算。
 * 可管理 = 客户归属组织在登录人管理范围；
 * 可使用 = 客户启用且使用范围覆盖登录人主机构。
 */
@Service
@RequiredArgsConstructor
public class CustomerScopeService {

    public static final int SCOPE_ALL = 1;
    public static final int SCOPE_DEPT = 2;
    public static final int SCOPE_SUBTREE = 3;
    public static final int SCOPE_SPECIFIED = 4;

    private final UserOrgService userOrgService;
    private final BizCustomerUseDeptMapper useDeptMapper;

    public DataScopeContext requireLogin() {
        DataScopeContext context = DataScopeContext.current();
        if (context == null || context.getUserId() == null || context.getDeptId() == null) {
            throw new BizException(403, "登录状态失效或未分配主机构");
        }
        return context;
    }

    public boolean canManage(Long deptId) {
        return deptId != null && userOrgService.manageDeptIds().contains(deptId);
    }

    public boolean canUse(BizCustomer customer, DataScopeContext context) {
        if (customer == null || !Integer.valueOf(1).equals(customer.getStatus())) {
            return false;
        }
        int scope = customer.getUseScope() == null ? SCOPE_DEPT : customer.getUseScope();
        Long current = context.getDeptId();
        return switch (scope) {
            case SCOPE_ALL -> true;
            case SCOPE_DEPT -> current != null && current.equals(customer.getDeptId());
            case SCOPE_SUBTREE -> current != null
                    && (current.equals(customer.getDeptId())
                    || context.getSubtreeDeptIds().contains(customer.getDeptId()));
            case SCOPE_SPECIFIED -> current != null && useDeptIds(customer.getId()).contains(current);
            default -> false;
        };
    }

    public boolean canView(BizCustomer customer, DataScopeContext context) {
        return canManage(customer.getDeptId()) || canUse(customer, context);
    }

    /** 列表 SQL 的可见性条件：可管理 OR 可使用 */
    public LambdaQueryWrapper<BizCustomer> visibleWrapper(DataScopeContext context) {
        Set<Long> manageIds = userOrgService.manageDeptIds();
        Long current = context.getDeptId();
        Set<Long> subtree = context.getSubtreeDeptIds();
        LambdaQueryWrapper<BizCustomer> wrapper = Wrappers.lambdaQuery();
        wrapper.and(w -> {
            boolean first = true;
            if (!manageIds.isEmpty()) {
                w.in(BizCustomer::getDeptId, manageIds);
                first = false;
            }
            if (!first) {
                w.or();
            }
            w.eq(BizCustomer::getUseScope, SCOPE_ALL);
            w.or(x -> x.eq(BizCustomer::getUseScope, SCOPE_DEPT).eq(BizCustomer::getDeptId, current));
            if (!subtree.isEmpty()) {
                w.or(x -> x.eq(BizCustomer::getUseScope, SCOPE_SUBTREE).in(BizCustomer::getDeptId, subtree));
            } else {
                w.or(x -> x.eq(BizCustomer::getUseScope, SCOPE_SUBTREE).eq(BizCustomer::getDeptId, current));
            }
            w.or(x -> x.eq(BizCustomer::getUseScope, SCOPE_SPECIFIED).inSql(BizCustomer::getId,
                    "SELECT customer_id FROM biz_customer_use_dept WHERE dept_id = " + current));
        });
        return wrapper;
    }

    public Set<Long> useDeptIds(Long customerId) {
        List<BizCustomerUseDept> rows = useDeptMapper.selectList(Wrappers.<BizCustomerUseDept>lambdaQuery()
                .eq(BizCustomerUseDept::getCustomerId, customerId));
        return rows.stream().map(BizCustomerUseDept::getDeptId).collect(java.util.stream.Collectors.toSet());
    }
}
