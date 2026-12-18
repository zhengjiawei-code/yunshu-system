package com.yunshu.modules.customer.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.customer.dto.SalespersonQuery;
import com.yunshu.modules.customer.dto.SalespersonSaveRequest;
import com.yunshu.modules.customer.entity.BizCustomerSalesperson;
import com.yunshu.modules.customer.entity.BizSalesperson;
import com.yunshu.modules.customer.mapper.BizCustomerSalespersonMapper;
import com.yunshu.modules.customer.mapper.BizSalespersonMapper;
import com.yunshu.modules.customer.vo.SalespersonPageVO;
import com.yunshu.modules.customer.vo.SalespersonVO;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import com.yunshu.modules.system.dept.service.UserOrgService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 业务员主数据：姓名、电话、所属组织；被客户绑定引用时禁止删除 */
@Service
@RequiredArgsConstructor
public class SalespersonService {

    private final BizSalespersonMapper salespersonMapper;
    private final BizCustomerSalespersonMapper customerSalespersonMapper;
    private final SysDeptMapper deptMapper;
    private final UserOrgService userOrgService;
    private final CustomerScopeService scopeService;

    @DS("slave")
    public SalespersonPageVO page(SalespersonQuery query) {
        LambdaQueryWrapper<BizSalesperson> wrapper = buildWrapper(query);
        applySort(wrapper, query);
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 20 : Math.min(query.getPageSize(), 200);
        IPage<BizSalesperson> page = salespersonMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        SalespersonPageVO result = new SalespersonPageVO();
        result.setRecords(page.getRecords().stream().map(this::toVO).toList());
        result.setTotal(page.getTotal());
        return result;
    }

    /** 导出用：按当前筛选全量（不分页） */
    @DS("slave")
    public List<SalespersonVO> listAll(SalespersonQuery query) {
        LambdaQueryWrapper<BizSalesperson> wrapper = buildWrapper(query);
        applySort(wrapper, query);
        Map<Long, SysDept> depts = userOrgService.deptMap();
        return salespersonMapper.selectList(wrapper).stream().map(entity -> {
            SalespersonVO vo = new SalespersonVO();
            vo.setId(entity.getId());
            vo.setSalespersonName(entity.getSalespersonName());
            vo.setPhone(entity.getPhone());
            vo.setDeptId(entity.getDeptId());
            SysDept dept = entity.getDeptId() == null ? null : depts.get(entity.getDeptId());
            vo.setDeptName(dept == null ? null : dept.getDeptName());
            vo.setStatus(entity.getStatus());
            vo.setRemark(entity.getRemark());
            vo.setCreateTime(entity.getCreateTime());
            vo.setUpdateTime(entity.getUpdateTime());
            return vo;
        }).toList();
    }

    /** 列表筛选：关键字 + 各列表头列 + 修改时间区间 + 勾选 ID；数据范围仍按可管理机构收敛 */
    private LambdaQueryWrapper<BizSalesperson> buildWrapper(SalespersonQuery query) {
        Set<Long> manageIds = userOrgService.manageDeptIds();
        LambdaQueryWrapper<BizSalesperson> wrapper = Wrappers.lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(BizSalesperson::getSalespersonName, keyword)
                    .or().like(BizSalesperson::getPhone, keyword));
        }
        if (StringUtils.hasText(query.getSalespersonName())) {
            wrapper.like(BizSalesperson::getSalespersonName, query.getSalespersonName().trim());
        }
        if (StringUtils.hasText(query.getPhone())) {
            wrapper.like(BizSalesperson::getPhone, query.getPhone().trim());
        }
        if (StringUtils.hasText(query.getRemark())) {
            wrapper.like(BizSalesperson::getRemark, query.getRemark().trim());
        }
        if (query.getStatus() != null) {
            wrapper.eq(BizSalesperson::getStatus, query.getStatus());
        }
        if (query.getDeptId() != null && !query.getDeptId().isEmpty()) {
            wrapper.in(BizSalesperson::getDeptId, query.getDeptId());
        }
        if (query.getUpdateTimeStart() != null) {
            wrapper.ge(BizSalesperson::getUpdateTime, query.getUpdateTimeStart().atStartOfDay());
        }
        if (query.getUpdateTimeEnd() != null) {
            wrapper.lt(BizSalesperson::getUpdateTime, query.getUpdateTimeEnd().plusDays(1).atStartOfDay());
        }
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in(BizSalesperson::getId, query.getIds());
        }
        wrapper.in(BizSalesperson::getDeptId, manageIds);
        return wrapper;
    }

    /** 排序白名单：仅列表可排序列参与，未指定时按状态、ID 倒序 */
    private void applySort(LambdaQueryWrapper<BizSalesperson> wrapper, SalespersonQuery query) {
        boolean asc = !"desc".equalsIgnoreCase(query.getSortOrder());
        String sortBy = query.getSortBy() == null ? "" : query.getSortBy();
        switch (sortBy) {
            case "salespersonName" -> wrapper.orderBy(true, asc, BizSalesperson::getSalespersonName);
            case "phone" -> wrapper.orderBy(true, asc, BizSalesperson::getPhone);
            case "status" -> wrapper.orderBy(true, asc, BizSalesperson::getStatus);
            case "updateTime" -> wrapper.orderBy(true, asc, BizSalesperson::getUpdateTime);
            default -> {
                wrapper.orderByDesc(BizSalesperson::getStatus);
                wrapper.orderByDesc(BizSalesperson::getId);
                return;
            }
        }
        wrapper.orderByAsc(BizSalesperson::getId);
    }

    @DS("slave")
    public List<SalespersonVO> options() {
        Set<Long> manageIds = userOrgService.manageDeptIds();
        return salespersonMapper.selectList(Wrappers.<BizSalesperson>lambdaQuery()
                        .eq(BizSalesperson::getStatus, 1)
                        .in(BizSalesperson::getDeptId, manageIds)
                        .orderByAsc(BizSalesperson::getSalespersonName)
                        .orderByAsc(BizSalesperson::getId))
                .stream().map(this::toVO).toList();
    }

    @DS("slave")
    public SalespersonVO detail(Long id) {
        return toVO(requireVisible(id));
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public Long create(SalespersonSaveRequest request) {
        DataScopeContext context = scopeService.requireLogin();
        UserOrgService.UserOrg org = userOrgService.current();
        Long deptId = resolveDept(request.getDeptId(), org);
        BizSalesperson entity = new BizSalesperson();
        entity.setSalespersonName(request.getSalespersonName().trim());
        entity.setPhone(trimToNull(request.getPhone()));
        entity.setDeptId(deptId);
        entity.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        entity.setRemark(trimToNull(request.getRemark()));
        entity.setCreateBy(context.getUserId());
        entity.setCreateTime(LocalDateTime.now());
        entity.setUpdateBy(context.getUserId());
        salespersonMapper.insert(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void update(Long id, SalespersonSaveRequest request) {
        BizSalesperson existing = requireVisible(id);
        UserOrgService.UserOrg org = userOrgService.current();
        Long deptId = resolveDept(request.getDeptId() == null ? existing.getDeptId() : request.getDeptId(), org);
        DataScopeContext context = scopeService.requireLogin();
        BizSalesperson entity = new BizSalesperson();
        entity.setId(id);
        entity.setSalespersonName(request.getSalespersonName().trim());
        entity.setPhone(trimToNull(request.getPhone()));
        entity.setDeptId(deptId);
        entity.setStatus(request.getStatus() == null ? existing.getStatus() : request.getStatus());
        entity.setRemark(trimToNull(request.getRemark()));
        entity.setUpdateBy(context.getUserId());
        entity.setUpdateTime(LocalDateTime.now());
        salespersonMapper.updateById(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void updateStatus(Long id, Integer status) {
        requireVisible(id);
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("业务员状态不合法");
        }
        DataScopeContext context = scopeService.requireLogin();
        salespersonMapper.update(null, Wrappers.<BizSalesperson>lambdaUpdate()
                .eq(BizSalesperson::getId, id)
                .set(BizSalesperson::getStatus, status)
                .set(BizSalesperson::getUpdateBy, context.getUserId())
                .set(BizSalesperson::getUpdateTime, LocalDateTime.now()));
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void delete(Long id) {
        requireVisible(id);
        Long refs = customerSalespersonMapper.selectCount(Wrappers.<BizCustomerSalesperson>lambdaQuery()
                .eq(BizCustomerSalesperson::getSalespersonId, id));
        if (refs != null && refs > 0) {
            throw new BizException("该业务员已被客户绑定，不能删除，请先解除绑定或停用");
        }
        salespersonMapper.deleteById(id);
    }

    private Long resolveDept(Long requested, UserOrgService.UserOrg org) {
        Long deptId = requested == null ? org.deptId() : requested;
        if (!userOrgService.manageDeptIds(org).contains(deptId)) {
            throw new BizException(403, "无权将业务员归属到该机构");
        }
        SysDept dept = deptMapper.selectById(deptId);
        if (dept == null || !Boolean.TRUE.equals(dept.getStatus())) {
            throw new BizException("业务员所属组织不存在或已停用");
        }
        return deptId;
    }

    private BizSalesperson requireVisible(Long id) {
        BizSalesperson entity = id == null ? null : salespersonMapper.selectById(id);
        if (entity == null) {
            throw new BizException(404, "业务员不存在或已删除");
        }
        if (!userOrgService.manageDeptIds().contains(entity.getDeptId())) {
            throw new BizException(403, "无权维护该业务员");
        }
        return entity;
    }

    private SalespersonVO toVO(BizSalesperson entity) {
        SalespersonVO vo = new SalespersonVO();
        vo.setId(entity.getId());
        vo.setSalespersonName(entity.getSalespersonName());
        vo.setPhone(entity.getPhone());
        vo.setDeptId(entity.getDeptId());
        Map<Long, SysDept> depts = userOrgService.deptMap();
        SysDept dept = depts.get(entity.getDeptId());
        vo.setDeptName(dept == null ? null : dept.getDeptName());
        vo.setStatus(entity.getStatus());
        vo.setRemark(entity.getRemark());
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
