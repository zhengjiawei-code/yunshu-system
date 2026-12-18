package com.yunshu.modules.capacity.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.capacity.constant.UsageScope;
import com.yunshu.modules.capacity.dto.VehicleModelQuery;
import com.yunshu.modules.capacity.dto.VehicleModelSaveRequest;
import com.yunshu.modules.capacity.entity.SysVehicleModel;
import com.yunshu.modules.capacity.mapper.SysVehicleModelMapper;
import com.yunshu.modules.capacity.support.VehicleScopeService;
import com.yunshu.modules.capacity.vo.CapacityPageVO;
import com.yunshu.modules.capacity.vo.VehicleModelOptionVO;
import com.yunshu.modules.capacity.vo.VehicleModelVO;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import com.yunshu.modules.system.dept.service.UserOrgService;
import com.yunshu.modules.transport.entity.SysVehicle;
import com.yunshu.modules.transport.mapper.SysVehicleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 车型管理：查看不受数据范围限制；新增/编辑/删除由前端按钮权限控制。
 * 表已豁免数据权限，归属与审计字段全部由本服务显式写入。
 */
@Service
@RequiredArgsConstructor
public class VehicleModelService {

    private static final int MAX_PAGE_SIZE = 100;

    private final SysVehicleModelMapper modelMapper;

    private final SysVehicleMapper vehicleMapper;

    private final SysDeptMapper deptMapper;

    private final UserOrgService userOrgService;

    private final VehicleScopeService scopeService;

    @DS("slave")
    public CapacityPageVO<VehicleModelVO> page(VehicleModelQuery query) {
        String keyword = trim(query.getKeyword());
        Map<Long, SysDept> depts = userOrgService.deptMap();
        Map<Long, Set<Long>> scopeMap = scopeService.scopeMap(VehicleScopeService.BIZ_MODEL);
        List<SysVehicleModel> all = modelMapper.selectList(Wrappers.<SysVehicleModel>lambdaQuery()
                .orderByAsc(SysVehicleModel::getSortOrder)
                .orderByAsc(SysVehicleModel::getId));
        Map<Long, String> userNames = resolveUserNames(all);

        List<SysVehicleModel> filtered = all.stream()
                .filter(item -> keyword == null || contains(item.getModelName(), keyword))
                .filter(item -> contains(item.getModelName(), query.getModelName()))
                .filter(item -> contains(item.getRemark(), query.getRemark()))
                .filter(item -> query.getUpdateByName() == null
                        || contains(userNames.get(item.getUpdateBy()), query.getUpdateByName()))
                .filter(item -> query.getDeptId() == null || Objects.equals(query.getDeptId(), item.getDeptId()))
                .filter(item -> query.getUsageScope() == null
                        || Objects.equals(query.getUsageScope(), item.getUsageScope()))
                .filter(item -> query.getStatus() == null || Objects.equals(query.getStatus(), item.getStatus()))
                .filter(item -> inRange(item.getLengthM(), query.getLengthMMin(), query.getLengthMMax()))
                .filter(item -> inTimeRange(item.getUpdateTime(),
                        query.getUpdateTimeStart(), query.getUpdateTimeEnd()))
                .filter(item -> query.getIds() == null || query.getIds().isEmpty()
                        || query.getIds().contains(item.getId()))
                .sorted(comparator(query, depts, userNames))
                .toList();

        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 20 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        int from = Math.min((pageNum - 1) * pageSize, filtered.size());
        int to = Math.min(from + pageSize, filtered.size());

        CapacityPageVO<VehicleModelVO> result = new CapacityPageVO<>();
        result.setRecords(filtered.subList(from, to).stream()
                .map(item -> toVO(item, depts, userNames, scopeMap.getOrDefault(item.getId(), Set.of())))
                .toList());
        result.setTotal(filtered.size());
        result.setPage(pageNum);
        result.setPageSize(pageSize);
        return result;
    }

    @DS("slave")
    public List<VehicleModelOptionVO> options() {
        UserOrgService.UserOrg org = userOrgService.current();
        Map<Long, SysDept> depts = userOrgService.deptMap();
        Map<Long, Set<Long>> scopeMap = scopeService.scopeMap(VehicleScopeService.BIZ_MODEL);
        return modelMapper.selectList(Wrappers.<SysVehicleModel>lambdaQuery()
                        .eq(SysVehicleModel::getStatus, true)
                        .orderByAsc(SysVehicleModel::getSortOrder)
                        .orderByAsc(SysVehicleModel::getId))
                .stream()
                .filter(item -> scopeService.available(item.getUsageScope(), item.getDeptId(), org.deptId(),
                        scopeMap.getOrDefault(item.getId(), Set.of()), depts))
                .map(this::toOption)
                .toList();
    }

    @DS("slave")
    public VehicleModelVO detail(Long id) {
        SysVehicleModel model = require(id);
        return toVO(model, userOrgService.deptMap(), resolveUserNames(List.of(model)),
                new HashSet<>(scopeService.scopeDeptIds(VehicleScopeService.BIZ_MODEL, id)));
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public Long create(VehicleModelSaveRequest request) {
        UserOrgService.UserOrg org = userOrgService.current();
        String modelName = trim(request.getModelName());
        if (modelName == null) {
            throw new BizException("车型名称不能为空");
        }
        scopeService.validateScope(request.getUsageScope(), org.deptId(), request.getScopeDeptIds());
        checkUnique(modelName, request, null);

        SysVehicleModel model = new SysVehicleModel();
        model.setModelName(modelName);
        model.setLengthM(request.getLengthM());
        model.setDeptId(org.deptId());
        model.setUsageScope(request.getUsageScope());
        model.setSortOrder(request.getSortOrder() == null ? 0 : request.getSortOrder());
        model.setStatus(request.getStatus() == null || request.getStatus());
        model.setRemark(trim(request.getRemark()));
        model.setCreateBy(org.userId());
        model.setUpdateBy(org.userId());
        modelMapper.insert(model);
        scopeService.replaceScope(VehicleScopeService.BIZ_MODEL, model.getId(),
                request.getUsageScope(), request.getScopeDeptIds());
        return model.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void update(Long id, VehicleModelSaveRequest request) {
        SysVehicleModel existing = require(id);
        String modelName = trim(request.getModelName());
        if (modelName == null) {
            throw new BizException("车型名称不能为空");
        }
        scopeService.validateScope(request.getUsageScope(), existing.getDeptId(), request.getScopeDeptIds());
        checkUnique(modelName, request, id);
        UserOrgService.UserOrg org = userOrgService.current();

        modelMapper.update(null, Wrappers.<SysVehicleModel>lambdaUpdate()
                .eq(SysVehicleModel::getId, id)
                .set(SysVehicleModel::getModelName, modelName)
                .set(SysVehicleModel::getLengthM, request.getLengthM())
                .set(SysVehicleModel::getUsageScope, request.getUsageScope())
                .set(SysVehicleModel::getSortOrder, request.getSortOrder() == null ? 0 : request.getSortOrder())
                .set(SysVehicleModel::getStatus,
                        request.getStatus() == null ? existing.getStatus() : request.getStatus())
                .set(SysVehicleModel::getRemark, trim(request.getRemark()))
                .set(SysVehicleModel::getUpdateBy, org.userId()));
        scopeService.replaceScope(VehicleScopeService.BIZ_MODEL, id,
                request.getUsageScope(), request.getScopeDeptIds());
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void updateStatus(Long id, Boolean status) {
        require(id);
        UserOrgService.UserOrg org = userOrgService.current();
        modelMapper.update(null, Wrappers.<SysVehicleModel>lambdaUpdate()
                .eq(SysVehicleModel::getId, id)
                .set(SysVehicleModel::getStatus, Boolean.TRUE.equals(status))
                .set(SysVehicleModel::getUpdateBy, org.userId()));
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void delete(Long id) {
        require(id);
        Long refs = vehicleMapper.selectCount(Wrappers.<SysVehicle>lambdaQuery()
                .eq(SysVehicle::getModelId, id));
        if (refs != null && refs > 0) {
            throw new BizException("该车型已被车辆引用，不能删除");
        }
        modelMapper.deleteById(id);
        scopeService.replaceScope(VehicleScopeService.BIZ_MODEL, id, UsageScope.ALL, null);
    }

    private SysVehicleModel require(Long id) {
        SysVehicleModel model = id == null ? null : modelMapper.selectById(id);
        if (model == null) {
            throw new BizException(404, "车型不存在或已删除");
        }
        return model;
    }

    private void checkUnique(String modelName, VehicleModelSaveRequest request, Long excludeId) {
        Long count = modelMapper.selectCount(Wrappers.<SysVehicleModel>lambdaQuery()
                .eq(SysVehicleModel::getModelName, modelName)
                .eq(SysVehicleModel::getLengthM, request.getLengthM())
                .ne(excludeId != null, SysVehicleModel::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException("相同车型名称与车长已存在：" + modelName);
        }
    }

    private Comparator<SysVehicleModel> comparator(VehicleModelQuery query, Map<Long, SysDept> depts,
                                                   Map<Long, String> userNames) {
        Comparator<SysVehicleModel> fallback = Comparator.comparing(SysVehicleModel::getSortOrder,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(SysVehicleModel::getId);
        String sortBy = query.getSortBy();
        if (!StringUtils.hasText(sortBy)) {
            return fallback;
        }
        Comparator<SysVehicleModel> comparator = switch (sortBy) {
            case "modelName" -> Comparator.comparing(SysVehicleModel::getModelName,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "lengthM" -> Comparator.comparing(SysVehicleModel::getLengthM,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "deptName" -> Comparator.comparing(item -> deptName(depts, item.getDeptId()),
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "usageScope" -> Comparator.comparing(SysVehicleModel::getUsageScope,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "status" -> Comparator.comparing(SysVehicleModel::getStatus,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "sortOrder" -> Comparator.comparing(SysVehicleModel::getSortOrder,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "updateTime" -> Comparator.comparing(SysVehicleModel::getUpdateTime,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "updateByName" -> Comparator.comparing(item -> userNames.get(item.getUpdateBy()),
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "id" -> Comparator.comparing(SysVehicleModel::getId);
            default -> null;
        };
        if (comparator == null) {
            return fallback;
        }
        if ("desc".equalsIgnoreCase(query.getSortOrder())) {
            comparator = comparator.reversed();
        }
        return comparator.thenComparing(SysVehicleModel::getId);
    }

    private VehicleModelVO toVO(SysVehicleModel model, Map<Long, SysDept> depts,
                                Map<Long, String> userNames, Set<Long> scopeDeptIds) {
        VehicleModelVO vo = new VehicleModelVO();
        vo.setId(model.getId());
        vo.setModelName(model.getModelName());
        vo.setLengthM(model.getLengthM());
        vo.setDeptId(model.getDeptId());
        vo.setDeptName(model.getDeptId() == null ? "全局" : deptName(depts, model.getDeptId()));
        vo.setUsageScope(model.getUsageScope());
        vo.setUsageScopeText(UsageScope.labelOf(model.getUsageScope()));
        vo.setSortOrder(model.getSortOrder());
        vo.setStatus(model.getStatus());
        vo.setRemark(model.getRemark());
        vo.setCreateBy(model.getCreateBy());
        vo.setCreateTime(model.getCreateTime());
        vo.setUpdateBy(model.getUpdateBy());
        vo.setUpdateByName(model.getUpdateBy() == null ? null : userNames.get(model.getUpdateBy()));
        vo.setUpdateTime(model.getUpdateTime());
        vo.setScopeDeptIds(new ArrayList<>(scopeDeptIds));
        return vo;
    }

    private VehicleModelOptionVO toOption(SysVehicleModel model) {
        VehicleModelOptionVO vo = new VehicleModelOptionVO();
        vo.setId(model.getId());
        vo.setModelName(model.getModelName());
        vo.setLengthM(model.getLengthM());
        return vo;
    }

    private Map<Long, String> resolveUserNames(List<SysVehicleModel> models) {
        Set<Long> ids = new HashSet<>();
        models.forEach(item -> {
            if (item.getUpdateBy() != null) {
                ids.add(item.getUpdateBy());
            }
        });
        return resolveUserNames(ids);
    }

    private Map<Long, String> resolveUserNames(Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        deptMapper.selectUserNames(ids).forEach(row -> {
            Object id = row.get("id");
            Object realName = row.get("realName");
            if (id != null) {
                names.put(((Number) id).longValue(), realName == null ? null : String.valueOf(realName));
            }
        });
        return names;
    }

    private String deptName(Map<Long, SysDept> depts, Long deptId) {
        SysDept dept = deptId == null ? null : depts.get(deptId);
        return dept == null ? null : dept.getDeptName();
    }

    private boolean contains(String source, String keyword) {
        return keyword == null || (source != null
                && source.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT)));
    }

    private boolean inRange(BigDecimal value, BigDecimal min, BigDecimal max) {
        if (min == null && max == null) {
            return true;
        }
        if (value == null) {
            return false;
        }
        if (min != null && value.compareTo(min) < 0) {
            return false;
        }
        return max == null || value.compareTo(max) <= 0;
    }

    private boolean inTimeRange(LocalDateTime value, LocalDateTime start, LocalDateTime end) {
        if (start == null && end == null) {
            return true;
        }
        if (value == null) {
            return false;
        }
        return (start == null || !value.isBefore(start)) && (end == null || !value.isAfter(end));
    }

    private String trim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
