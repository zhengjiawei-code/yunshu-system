package com.yunshu.modules.finance.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.deptscope.DeptScopeService;
import com.yunshu.common.deptscope.DeptScopeType;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.dto.PayChannelListQuery;
import com.yunshu.modules.finance.dto.PayChannelRequest;
import com.yunshu.modules.finance.entity.SysPayChannel;
import com.yunshu.modules.finance.entity.SysPayChannelScope;
import com.yunshu.modules.finance.mapper.SysPayChannelMapper;
import com.yunshu.modules.finance.mapper.SysPayChannelScopeMapper;
import com.yunshu.modules.finance.vo.PayChannelPageVO;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import com.yunshu.modules.system.dept.service.UserOrgService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 收支方式：按机构维护，停用不可被新账单引用；历史账单保留快照不受影响 */
@Service
@RequiredArgsConstructor
public class PayChannelService {

    private static final int MAX_PAGE_SIZE = 100;

    private final SysPayChannelMapper channelMapper;
    private final SysPayChannelScopeMapper scopeMapper;
    private final SysDeptMapper deptMapper;
    private final UserOrgService userOrgService;
    private final DeptScopeService deptScopeService;

    public PayChannelPageVO page(PayChannelListQuery query) {
        QueryWrapper<SysPayChannel> wrapper = new QueryWrapper<>();
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in("id", query.getIds());
        }
        applyFilters(wrapper, query.getFilters());
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        int pageNum = Math.max(query.getPage(), 1);
        int pageSize = query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        Page<SysPayChannel> page = channelMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        fillScopes(page.getRecords());
        PayChannelPageVO vo = new PayChannelPageVO();
        vo.setRecords(page.getRecords());
        vo.setTotal(page.getTotal());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);
        return vo;
    }

    public List<SysPayChannel> listAll(PayChannelListQuery query) {
        QueryWrapper<SysPayChannel> wrapper = new QueryWrapper<>();
        if (query.getIds() != null && !query.getIds().isEmpty()) {
            wrapper.in("id", query.getIds());
        }
        applyFilters(wrapper, query.getFilters());
        applySort(wrapper, query.getSortBy(), query.getSortOrder());
        return channelMapper.selectList(wrapper);
    }

    /**
     * 核销下拉：只返回启用且使用范围覆盖目标单据机构的收支方式。
     * deptId 为空时保持旧行为（不按范围过滤），供非核销调用方兼容。
     */
    public List<SysPayChannel> options(Integer payDirection, Long deptId) {
        QueryWrapper<SysPayChannel> wrapper = new QueryWrapper<SysPayChannel>()
                .eq("status", 1)
                .orderByAsc("id");
        if (payDirection != null) {
            if (payDirection == 1) {
                wrapper.in("usage_type", 1, 3);
            } else if (payDirection == 2) {
                wrapper.in("usage_type", 2, 3);
            }
        }
        List<SysPayChannel> channels = channelMapper.selectList(wrapper);
        if (deptId == null || channels.isEmpty()) {
            return channels;
        }
        Map<Long, List<Long>> scopeMap = loadScopeIds(channels.stream().map(SysPayChannel::getId).toList());
        return channels.stream()
                .filter(channel -> deptScopeService.covers(
                        DeptScopeType.fromCode(channel.getScopeType()),
                        scopeMap.getOrDefault(channel.getId(), List.of()),
                        channel.getDeptId(),
                        deptId))
                .toList();
    }

    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public SysPayChannel create(PayChannelRequest request) {
        DataScopeContext context = DataScopeContext.require("新增收支方式");
        UserOrgService.UserOrg org = userOrgService.current();
        validate(request);
        int scopeType = resolveScopeType(request, org);
        ensureNameUnique(request.getChannelName(), context.getDeptId(), null);
        SysPayChannel entity = new SysPayChannel();
        copy(request, entity);
        entity.setDeptId(context.getDeptId());
        entity.setScopeType(scopeType);
        entity.setStatus(1);
        channelMapper.insert(entity);
        replaceScope(entity.getId(), scopeType, request.getScopeDeptIds());
        return entity;
    }

    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public SysPayChannel update(Long id, PayChannelRequest request) {
        SysPayChannel entity = requireChannel(id);
        UserOrgService.UserOrg org = userOrgService.current();
        validate(request);
        int scopeType = resolveScopeType(request, org);
        ensureNameUnique(request.getChannelName(), entity.getDeptId(), id);
        copy(request, entity);
        entity.setScopeType(scopeType);
        channelMapper.updateById(entity);
        replaceScope(entity.getId(), scopeType, request.getScopeDeptIds());
        return entity;
    }

    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public SysPayChannel toggle(Long id, Integer status) {
        SysPayChannel entity = requireChannel(id);
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(400, "状态值非法");
        }
        entity.setStatus(status);
        channelMapper.updateById(entity);
        return entity;
    }

    private SysPayChannel requireChannel(Long id) {
        SysPayChannel entity = channelMapper.selectById(id);
        if (entity == null) {
            throw new BizException(403, "收支方式不存在或无权访问");
        }
        return entity;
    }

    /**
     * 校验并归一化使用范围：
     * - 四档固定编码，默认 3=本机构及下级；
     * - 「全部机构」仅总部可配置；
     * - 「指定机构」只能选当前登录人管理范围内的机构。
     */
    private int resolveScopeType(PayChannelRequest request, UserOrgService.UserOrg org) {
        int code = request.getScopeType() == null
                ? DeptScopeType.SELF_AND_CHILDREN.getCode()
                : request.getScopeType();
        DeptScopeType type = DeptScopeType.fromCode(code);
        if (type.getCode() != code) {
            throw new BizException(400, "使用范围取值非法");
        }
        if (type == DeptScopeType.ALL && !org.hq()) {
            throw new BizException(403, "仅总部可配置「全部机构」使用范围");
        }
        if (type == DeptScopeType.SPECIFIED) {
            Set<Long> ids = normalizeDeptIds(request.getScopeDeptIds());
            if (ids.isEmpty()) {
                throw new BizException(400, "使用范围为「指定机构」时，请至少选择一个机构");
            }
            Set<Long> manageDeptIds = userOrgService.manageDeptIds(org);
            for (Long deptId : ids) {
                if (!manageDeptIds.contains(deptId)) {
                    throw new BizException(403, "指定机构超出当前账号管理范围，请重新选择");
                }
            }
        }
        return code;
    }

    private Set<Long> normalizeDeptIds(List<Long> deptIds) {
        if (deptIds == null) {
            return Set.of();
        }
        return deptIds.stream().filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** 指定机构明细先删后插，主表 scope_type 与实际明细保持一致 */
    private void replaceScope(Long channelId, int scopeType, List<Long> deptIds) {
        scopeMapper.delete(new LambdaQueryWrapper<SysPayChannelScope>()
                .eq(SysPayChannelScope::getChannelId, channelId));
        if (scopeType != DeptScopeType.SPECIFIED.getCode()) {
            return;
        }
        for (Long deptId : normalizeDeptIds(deptIds)) {
            SysPayChannelScope scope = new SysPayChannelScope();
            scope.setChannelId(channelId);
            scope.setDeptId(deptId);
            scopeMapper.insert(scope);
        }
    }

    /** 列表/详情回填指定机构明细与名称 */
    private void fillScopes(List<SysPayChannel> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        Map<Long, List<Long>> scopeMap = loadScopeIds(records.stream().map(SysPayChannel::getId).toList());
        Set<Long> deptIds = scopeMap.values().stream().flatMap(List::stream).collect(Collectors.toSet());
        Map<Long, String> deptNames = new HashMap<>();
        if (!deptIds.isEmpty()) {
            List<SysDept> depts = deptMapper.selectBatchIds(deptIds);
            depts.forEach(dept -> deptNames.put(dept.getId(), dept.getDeptName()));
        }
        for (SysPayChannel channel : records) {
            if (DeptScopeType.SPECIFIED.getCode() == (channel.getScopeType() == null ? 0 : channel.getScopeType())) {
                List<Long> ids = scopeMap.getOrDefault(channel.getId(), List.of());
                channel.setScopeDeptIds(ids);
                channel.setScopeDeptNames(ids.stream().map(deptNames::get)
                        .filter(Objects::nonNull).toList());
            } else {
                channel.setScopeDeptIds(List.of());
                channel.setScopeDeptNames(List.of());
            }
        }
    }

    private Map<Long, List<Long>> loadScopeIds(List<Long> channelIds) {
        if (channelIds == null || channelIds.isEmpty()) {
            return Map.of();
        }
        List<SysPayChannelScope> rows = scopeMapper.selectList(
                new LambdaQueryWrapper<SysPayChannelScope>()
                        .in(SysPayChannelScope::getChannelId, channelIds)
                        .orderByAsc(SysPayChannelScope::getId));
        return rows.stream().collect(Collectors.groupingBy(SysPayChannelScope::getChannelId,
                Collectors.mapping(SysPayChannelScope::getDeptId, Collectors.toList())));
    }

    private void validate(PayChannelRequest request) {
        if (!StringUtils.hasText(request.getChannelName())) {
            throw new BizException(400, "请填写收支名称");
        }
        if (request.getChannelName().trim().length() > 64) {
            throw new BizException(400, "收支名称不能超过 64 字");
        }
        if (request.getChannelType() == null || request.getChannelType() < 1 || request.getChannelType() > 5) {
            throw new BizException(400, "请选择收支方式");
        }
        if (request.getUsageType() == null || request.getUsageType() < 1 || request.getUsageType() > 3) {
            throw new BizException(400, "请选择用途");
        }
        if (request.getChannelType() == 3) {
            if (!StringUtils.hasText(request.getBankName())) {
                throw new BizException(400, "银行卡必须填写开户银行");
            }
            if (!StringUtils.hasText(request.getAccountNo())) {
                throw new BizException(400, "银行卡必须填写银行账号");
            }
        }
    }

    private void ensureNameUnique(String name, Long deptId, Long excludeId) {
        QueryWrapper<SysPayChannel> wrapper = new QueryWrapper<SysPayChannel>()
                .eq("channel_name", name.trim());
        if (deptId != null) {
            wrapper.eq("dept_id", deptId);
        }
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        if (channelMapper.selectCount(wrapper) > 0) {
            throw new BizException(400, "同一机构下收支名称不能重复");
        }
    }

    private void copy(PayChannelRequest request, SysPayChannel entity) {
        entity.setChannelType(request.getChannelType());
        entity.setChannelName(request.getChannelName().trim());
        entity.setUsageType(request.getUsageType());
        entity.setAccountName(request.getAccountName());
        entity.setBankName(request.getBankName());
        entity.setAccountNo(request.getAccountNo());
        entity.setRemark(request.getRemark());
    }

    private void applyFilters(QueryWrapper<SysPayChannel> wrapper, Map<String, String> filters) {
        if (filters == null) {
            return;
        }
        filters.forEach((key, value) -> {
            if (!StringUtils.hasText(value)) {
                return;
            }
            String text = value.trim();
            switch (key) {
                case "channelName" -> wrapper.like("channel_name", text);
                case "channelType" -> applyIn(wrapper, "channel_type", text);
                case "usageType" -> applyIn(wrapper, "usage_type", text);
                case "status" -> applyIn(wrapper, "status", text);
                case "deptId" -> applyIn(wrapper, "dept_id", text);
                case "accountName" -> wrapper.like("account_name", text);
                case "bankName" -> wrapper.like("bank_name", text);
                case "accountNo" -> wrapper.like("account_no", text);
                case "remark" -> wrapper.like("remark", text);
                default -> {
                }
            }
        });
    }

    private void applyIn(QueryWrapper<SysPayChannel> wrapper, String column, String value) {
        List<Long> values = numbers(value);
        if (!values.isEmpty()) {
            wrapper.in(column, values);
        }
    }

    private List<Long> numbers(String value) {
        return java.util.Arrays.stream(value.split("[,，]"))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .map(item -> {
                    try {
                        return Long.parseLong(item);
                    } catch (NumberFormatException ex) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private void applySort(QueryWrapper<SysPayChannel> wrapper, String sortBy, String sortOrder) {
        String column = switch (sortBy == null ? "" : sortBy) {
            case "channelName" -> "channel_name";
            case "channelType" -> "channel_type";
            case "usageType" -> "usage_type";
            case "status" -> "status";
            case "createTime" -> "create_time";
            default -> "id";
        };
        boolean asc = !"desc".equalsIgnoreCase(sortOrder);
        wrapper.orderBy(true, asc, column);
    }
}
