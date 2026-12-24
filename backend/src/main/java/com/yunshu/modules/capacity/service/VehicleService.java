package com.yunshu.modules.capacity.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.capacity.constant.FleetOwnership;
import com.yunshu.modules.capacity.constant.UsageScope;
import com.yunshu.modules.capacity.constant.VehicleCategory;
import com.yunshu.modules.capacity.dto.VehicleQuery;
import com.yunshu.modules.capacity.dto.VehicleSaveRequest;
import com.yunshu.modules.capacity.entity.SysVehicleFile;
import com.yunshu.modules.capacity.entity.SysVehicleModel;
import com.yunshu.modules.capacity.mapper.SysVehicleFileMapper;
import com.yunshu.modules.capacity.mapper.SysVehicleModelMapper;
import com.yunshu.modules.capacity.support.VehicleScopeService;
import com.yunshu.modules.capacity.vo.CapacityPageVO;
import com.yunshu.modules.capacity.vo.DeptOptionVO;
import com.yunshu.modules.capacity.vo.DictOptionVO;
import com.yunshu.modules.capacity.vo.VehicleFileVO;
import com.yunshu.modules.capacity.vo.VehicleFormOptionsVO;
import com.yunshu.modules.capacity.vo.VehicleModelOptionVO;
import com.yunshu.modules.capacity.vo.VehicleOptionVO;
import com.yunshu.modules.capacity.vo.VehicleVO;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import com.yunshu.modules.system.dept.service.UserOrgService;
import com.yunshu.modules.transport.entity.SysDriver;
import com.yunshu.modules.transport.entity.SysVehicle;
import com.yunshu.modules.transport.mapper.SysDriverMapper;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 车辆管理：查看不受数据范围限制；下拉按使用范围 + 当前登录人部门过滤。
 * 证件只存储与鉴权查看，编号手填；OCR 状态固定 3=未配置。
 */
@Service
@RequiredArgsConstructor
public class VehicleService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final Pattern VIN = Pattern.compile("^[A-HJ-NPR-Z0-9]{17}$");

    private static final Pattern TRANSPORT_PERMIT = Pattern.compile("^[A-Za-z0-9\\u4e00-\\u9fa5-]{5,40}$");

    private static final int OCR_NOT_CONFIGURED = 3;

    private final SysVehicleMapper vehicleMapper;

    private final SysVehicleModelMapper modelMapper;

    private final SysVehicleFileMapper fileMapper;

    private final SysDriverMapper driverMapper;

    private final SysDeptMapper deptMapper;

    private final UserOrgService userOrgService;

    private final VehicleScopeService scopeService;

    @DS("slave")
    public CapacityPageVO<VehicleVO> page(VehicleQuery query) {
        String keyword = trim(query.getKeyword());
        Map<Long, SysDept> depts = userOrgService.deptMap();
        Map<Long, SysVehicleModel> models = modelMap();
        Map<Long, Set<Long>> scopeMap = scopeService.scopeMap(VehicleScopeService.BIZ_VEHICLE);
        List<SysVehicle> all = vehicleMapper.selectList(Wrappers.<SysVehicle>lambdaQuery()
                .orderByAsc(SysVehicle::getId));
        Map<Long, String> userNames = resolveUserNames(all);
        Map<Long, SysDriver> drivers = driverMap(all);

        List<SysVehicle> filtered = all.stream()
                .filter(item -> keyword == null
                        || contains(item.getPlateNo(), keyword)
                        || contains(item.getVehicleType(), keyword)
                        || contains(driverName(drivers, item), keyword))
                .filter(item -> contains(item.getPlateNo(), query.getPlateNo()))
                .filter(item -> contains(item.getVehicleType(), query.getVehicleType())
                        || contains(modelName(models, item.getModelId()), query.getVehicleType()))
                .filter(item -> contains(driverName(drivers, item), query.getDriverName()))
                .filter(item -> contains(driverPhone(drivers, item), query.getDriverPhone()))
                .filter(item -> contains(item.getRemark(), query.getRemark()))
                .filter(item -> query.getUpdateByName() == null
                        || contains(userNames.get(item.getUpdateBy()), query.getUpdateByName()))
                .filter(item -> query.getVehicleCategory() == null
                        || Objects.equals(query.getVehicleCategory(), item.getVehicleCategory()))
                .filter(item -> query.getStatus() == null || Objects.equals(query.getStatus(), item.getStatus()))
                .filter(item -> query.getFleetOwnership() == null
                        || Objects.equals(query.getFleetOwnership(), item.getFleetOwnership()))
                .filter(item -> query.getUsageScope() == null
                        || Objects.equals(query.getUsageScope(), item.getUsageScope()))
                .filter(item -> query.getDeptId() == null || Objects.equals(query.getDeptId(), item.getDeptId()))
                .filter(item -> inRange(item.getVehicleLoad(), query.getVehicleLoadMin(), query.getVehicleLoadMax()))
                .filter(item -> inRange(item.getVehicleVolume(), query.getVehicleVolumeMin(),
                        query.getVehicleVolumeMax()))
                .filter(item -> inRange(modelLength(models, item.getModelId()),
                        query.getModelLengthMin(), query.getModelLengthMax()))
                .filter(item -> inTimeRange(item.getUpdateTime(),
                        query.getUpdateTimeStart(), query.getUpdateTimeEnd()))
                .filter(item -> query.getIds() == null || query.getIds().isEmpty()
                        || query.getIds().contains(item.getId()))
                .sorted(comparator(query, depts, models, userNames))
                .toList();

        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 20 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        int from = Math.min((pageNum - 1) * pageSize, filtered.size());
        int to = Math.min(from + pageSize, filtered.size());

        CapacityPageVO<VehicleVO> result = new CapacityPageVO<>();
        result.setRecords(filtered.subList(from, to).stream()
                .map(item -> toVO(item, depts, models, userNames, drivers,
                        scopeMap.getOrDefault(item.getId(), Set.of()), List.of()))
                .toList());
        result.setTotal(filtered.size());
        result.setPage(pageNum);
        result.setPageSize(pageSize);
        return result;
    }

    @DS("slave")
    public VehicleFormOptionsVO formOptions() {
        VehicleFormOptionsVO vo = new VehicleFormOptionsVO();
        vo.setCategories(List.of(
                new DictOptionVO(VehicleCategory.PICKUP, "提货车"),
                new DictOptionVO(VehicleCategory.TRUNK, "干线车"),
                new DictOptionVO(VehicleCategory.DELIVERY, "送货车")));
        vo.setEnergyTypes(List.of(new DictOptionVO(1, "燃油"), new DictOptionVO(2, "新能源")));
        vo.setFleetOwnerships(List.of(
                new DictOptionVO(FleetOwnership.SELF, "自有车"),
                new DictOptionVO(FleetOwnership.EXTERNAL, "外调车")));
        vo.setUsageScopes(List.of(
                new DictOptionVO(UsageScope.ALL, "全部"),
                new DictOptionVO(UsageScope.OWN, "本机构"),
                new DictOptionVO(UsageScope.SUBTREE, "本机构及下级"),
                new DictOptionVO(UsageScope.CUSTOM, "自定义机构")));

        UserOrgService.UserOrg org = userOrgService.current();
        Map<Long, SysDept> depts = userOrgService.deptMap();
        Map<Long, Set<Long>> scopeMap = scopeService.scopeMap(VehicleScopeService.BIZ_MODEL);
        List<VehicleModelOptionVO> models = modelMapper.selectList(Wrappers.<SysVehicleModel>lambdaQuery()
                        .eq(SysVehicleModel::getStatus, true)
                        .orderByAsc(SysVehicleModel::getSortOrder)
                        .orderByAsc(SysVehicleModel::getId))
                .stream()
                .filter(item -> scopeService.available(item.getUsageScope(), item.getDeptId(), org.deptId(),
                        scopeMap.getOrDefault(item.getId(), Set.of()), depts))
                .map(item -> {
                    VehicleModelOptionVO option = new VehicleModelOptionVO();
                    option.setId(item.getId());
                    option.setModelName(item.getModelName());
                    option.setLengthM(item.getLengthM());
                    return option;
                })
                .toList();
        vo.setModels(models);

        List<DeptOptionVO> deptOptions = new ArrayList<>();
        depts.values().stream()
                .filter(item -> Boolean.TRUE.equals(item.getStatus()))
                .sorted(Comparator.comparing(SysDept::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SysDept::getId))
                .forEach(item -> {
                    DeptOptionVO option = new DeptOptionVO();
                    option.setId(item.getId());
                    option.setDeptName(item.getDeptName());
                    option.setParentId(item.getParentId());
                    deptOptions.add(option);
                });
        vo.setDepts(deptOptions);
        return vo;
    }

    @DS("slave")
    public List<VehicleOptionVO> options(Integer category) {
        UserOrgService.UserOrg org = userOrgService.current();
        Map<Long, SysDept> depts = userOrgService.deptMap();
        Map<Long, SysVehicleModel> models = modelMap();
        Map<Long, Set<Long>> scopeMap = scopeService.scopeMap(VehicleScopeService.BIZ_VEHICLE);
        List<SysVehicle> vehicles = vehicleMapper.selectList(Wrappers.<SysVehicle>lambdaQuery()
                        .eq(SysVehicle::getStatus, true)
                        .eq(category != null, SysVehicle::getVehicleCategory, category)
                        .orderByAsc(SysVehicle::getPlateNo))
                .stream()
                .filter(item -> scopeService.available(item.getUsageScope(), item.getDeptId(), org.deptId(),
                        scopeMap.getOrDefault(item.getId(), Set.of()), depts))
                .toList();
        Map<Long, SysDriver> drivers = driverMap(vehicles);
        return vehicles.stream()
                .map(item -> toOption(item, models, drivers))
                .toList();
    }

    @DS("slave")
    public VehicleVO detail(Long id) {
        SysVehicle vehicle = require(id);
        Map<Long, SysVehicleModel> models = modelMap();
        List<VehicleFileVO> files = loadFiles(vehicle);
        Map<Long, SysDriver> drivers = driverMap(List.of(vehicle));
        return toVO(vehicle, userOrgService.deptMap(), models, resolveUserNames(List.of(vehicle)), drivers,
                new HashSet<>(scopeService.scopeDeptIds(VehicleScopeService.BIZ_VEHICLE, id)), files);
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public Long create(VehicleSaveRequest request) {
        UserOrgService.UserOrg org = userOrgService.current();
        if (request.getEnergyType() == null) {
            throw new BizException("请选择能源类型");
        }
        String plateNo = normalizePlate(request.getPlateNo());
        checkPlateUnique(plateNo, null);
        SysDept dept = requireDept(request.getDeptId());
        scopeService.validateScope(request.getUsageScope(), dept.getId(), request.getScopeDeptIds());
        SysVehicleModel model = resolveModel(request.getModelId());
        validateDriver(request.getDriverId(), null);
        validateNumbers(request, null);
        validatePhotos(request, null);
        validateFiles(request);

        SysVehicle vehicle = new SysVehicle();
        apply(vehicle, request, plateNo, dept.getId(), model, true, org.userId());
        vehicle.setVehicleLicenseOcrStatus(OCR_NOT_CONFIGURED);
        vehicle.setTransportPermitOcrStatus(OCR_NOT_CONFIGURED);
        vehicleMapper.insert(vehicle);
        scopeService.replaceScope(VehicleScopeService.BIZ_VEHICLE, vehicle.getId(),
                request.getUsageScope(), request.getScopeDeptIds());
        return vehicle.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void update(Long id, VehicleSaveRequest request) {
        SysVehicle existing = require(id);
        String plateNo = normalizePlate(request.getPlateNo());
        checkPlateUnique(plateNo, id);
        SysDept dept = requireDept(request.getDeptId());
        scopeService.validateScope(request.getUsageScope(), dept.getId(), request.getScopeDeptIds());
        SysVehicleModel model = resolveModel(request.getModelId());
        validateDriver(request.getDriverId(), existing.getDriverId());
        validateNumbers(request, id);
        validatePhotos(request, existing);
        validateFiles(request);
        UserOrgService.UserOrg org = userOrgService.current();

        vehicleMapper.update(null, Wrappers.<SysVehicle>lambdaUpdate()
                .eq(SysVehicle::getId, id)
                .set(SysVehicle::getPlateNo, plateNo)
                .set(SysVehicle::getVehicleCategory, request.getVehicleCategory())
                .set(SysVehicle::getModelId, request.getModelId())
                .set(SysVehicle::getVehicleType, model == null ? trim(request.getVehicleType())
                        : model.getModelName())
                .set(SysVehicle::getVehicleLoad, request.getVehicleLoad())
                .set(SysVehicle::getVehicleVolume, request.getVehicleVolume())
                .set(SysVehicle::getEnergyType, request.getEnergyType() == null
                        ? existing.getEnergyType() : request.getEnergyType())
                .set(SysVehicle::getFleetOwnership, request.getFleetOwnership())
                .set(SysVehicle::getUsageScope, request.getUsageScope())
                .set(SysVehicle::getDeptId, dept.getId())
                .set(SysVehicle::getDriverId, request.getDriverId())
                .set(SysVehicle::getStatus,
                        request.getStatus() == null ? existing.getStatus() : request.getStatus())
                .set(SysVehicle::getRemark, trim(request.getRemark()))
                .set(SysVehicle::getFrontPhotoFileId, request.getFrontPhotoFileId())
                .set(SysVehicle::getRearPhotoFileId, request.getRearPhotoFileId())
                .set(SysVehicle::getWholePhotoFileId, request.getWholePhotoFileId())
                .set(SysVehicle::getVehicleLicenseFrontFileId, request.getVehicleLicenseFrontFileId())
                .set(SysVehicle::getVehicleLicenseBackFileId, request.getVehicleLicenseBackFileId())
                .set(SysVehicle::getVehicleLicenseNo, normalizeVin(request.getVehicleLicenseNo()))
                .set(SysVehicle::getTransportPermitFileId, request.getTransportPermitFileId())
                .set(SysVehicle::getTransportPermitNo, trim(request.getTransportPermitNo()))
                .set(SysVehicle::getUpdateBy, org.userId()));
        scopeService.replaceScope(VehicleScopeService.BIZ_VEHICLE, id,
                request.getUsageScope(), request.getScopeDeptIds());
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void updateStatus(Long id, Boolean status) {
        require(id);
        UserOrgService.UserOrg org = userOrgService.current();
        vehicleMapper.update(null, Wrappers.<SysVehicle>lambdaUpdate()
                .eq(SysVehicle::getId, id)
                .set(SysVehicle::getStatus, Boolean.TRUE.equals(status))
                .set(SysVehicle::getUpdateBy, org.userId()));
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void delete(Long id) {
        require(id);
        vehicleMapper.deleteById(id);
        scopeService.replaceScope(VehicleScopeService.BIZ_VEHICLE, id, UsageScope.ALL, null);
    }

    /* ---------------- 内部实现 ---------------- */

    private void apply(SysVehicle vehicle, VehicleSaveRequest request, String plateNo, Long deptId,
                       SysVehicleModel model, boolean create, Long userId) {
        vehicle.setPlateNo(plateNo);
        vehicle.setVehicleCategory(request.getVehicleCategory());
        vehicle.setModelId(request.getModelId());
        vehicle.setVehicleType(model == null ? trim(request.getVehicleType()) : model.getModelName());
        vehicle.setVehicleLoad(request.getVehicleLoad());
        vehicle.setVehicleVolume(request.getVehicleVolume());
        vehicle.setEnergyType(request.getEnergyType());
        vehicle.setFleetOwnership(request.getFleetOwnership());
        vehicle.setUsageScope(request.getUsageScope());
        vehicle.setDeptId(deptId);
        vehicle.setDriverId(request.getDriverId());
        vehicle.setStatus(request.getStatus() == null || request.getStatus());
        vehicle.setRemark(trim(request.getRemark()));
        vehicle.setFrontPhotoFileId(request.getFrontPhotoFileId());
        vehicle.setRearPhotoFileId(request.getRearPhotoFileId());
        vehicle.setWholePhotoFileId(request.getWholePhotoFileId());
        vehicle.setVehicleLicenseFrontFileId(request.getVehicleLicenseFrontFileId());
        vehicle.setVehicleLicenseBackFileId(request.getVehicleLicenseBackFileId());
        vehicle.setVehicleLicenseNo(normalizeVin(request.getVehicleLicenseNo()));
        vehicle.setTransportPermitFileId(request.getTransportPermitFileId());
        vehicle.setTransportPermitNo(trim(request.getTransportPermitNo()));
        if (create) {
            vehicle.setCreateBy(userId);
        }
        vehicle.setUpdateBy(userId);
    }

    private void validateNumbers(VehicleSaveRequest request, Long excludeId) {
        String vin = normalizeVin(request.getVehicleLicenseNo());
        if (vin != null) {
            if (!VIN.matcher(vin).matches()) {
                throw new BizException("VIN 需为 17 位字母数字（不含 I/O/Q）");
            }
            Long count = vehicleMapper.selectCount(Wrappers.<SysVehicle>lambdaQuery()
                    .eq(SysVehicle::getVehicleLicenseNo, vin)
                    .ne(excludeId != null, SysVehicle::getId, excludeId));
            if (count != null && count > 0) {
                throw new BizException("VIN 已存在：" + vin);
            }
        }
        String permitNo = trim(request.getTransportPermitNo());
        if (permitNo != null && !TRANSPORT_PERMIT.matcher(permitNo).matches()) {
            throw new BizException("营运许可证号需为 5-40 位汉字、字母、数字或短横线");
        }
    }

    /**
     * 车辆三图口径：新增必传三张；存量编辑不强制补图，但一旦补图必须三张齐全。
     * existing 为空表示新增。
     */
    private void validatePhotos(VehicleSaveRequest request, SysVehicle existing) {
        int filled = (request.getFrontPhotoFileId() == null ? 0 : 1)
                + (request.getRearPhotoFileId() == null ? 0 : 1)
                + (request.getWholePhotoFileId() == null ? 0 : 1);
        if (existing == null) {
            if (filled != 3) {
                throw new BizException("请上传车头、车尾、整车三张照片");
            }
            return;
        }
        if (filled != 0 && filled != 3) {
            throw new BizException("车头、车尾、整车照片需三张齐全后再保存");
        }
    }

    private void validateFiles(VehicleSaveRequest request) {
        List<Long> ids = new ArrayList<>();
        addIfPresent(ids, request.getFrontPhotoFileId());
        addIfPresent(ids, request.getRearPhotoFileId());
        addIfPresent(ids, request.getWholePhotoFileId());
        addIfPresent(ids, request.getVehicleLicenseFrontFileId());
        addIfPresent(ids, request.getVehicleLicenseBackFileId());
        addIfPresent(ids, request.getTransportPermitFileId());
        if (ids.isEmpty()) {
            return;
        }
        List<SysVehicleFile> files = fileMapper.selectBatchIds(ids);
        if (files.size() != new HashSet<>(ids).size()) {
            throw new BizException("证件文件不存在或已删除，请重新上传");
        }
    }

    private void addIfPresent(List<Long> ids, Long id) {
        if (id != null) {
            ids.add(id);
        }
    }

    private SysVehicleModel resolveModel(Long modelId) {
        if (modelId == null) {
            return null;
        }
        SysVehicleModel model = modelMapper.selectById(modelId);
        if (model == null) {
            throw new BizException("所选车型不存在或已删除");
        }
        return model;
    }

    private SysDept requireDept(Long deptId) {
        if (deptId == null) {
            throw new BizException("请选择归属部门");
        }
        SysDept dept = deptMapper.selectById(deptId);
        if (dept == null || !Boolean.TRUE.equals(dept.getStatus())) {
            throw new BizException("归属部门不存在或已停用");
        }
        return dept;
    }

    private SysVehicle require(Long id) {
        SysVehicle vehicle = id == null ? null : vehicleMapper.selectById(id);
        if (vehicle == null) {
            throw new BizException(404, "车辆不存在或已删除");
        }
        return vehicle;
    }

    private void checkPlateUnique(String plateNo, Long excludeId) {
        Long count = vehicleMapper.selectCount(Wrappers.<SysVehicle>lambdaQuery()
                .eq(SysVehicle::getPlateNo, plateNo)
                .ne(excludeId != null, SysVehicle::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException("车牌号已存在：" + plateNo);
        }
    }

    private Map<Long, SysVehicleModel> modelMap() {
        Map<Long, SysVehicleModel> map = new HashMap<>();
        modelMapper.selectList(Wrappers.<SysVehicleModel>lambdaQuery())
                .forEach(item -> map.put(item.getId(), item));
        return map;
    }

    private List<VehicleFileVO> loadFiles(SysVehicle vehicle) {
        List<Long> ids = new ArrayList<>();
        addIfPresent(ids, vehicle.getFrontPhotoFileId());
        addIfPresent(ids, vehicle.getRearPhotoFileId());
        addIfPresent(ids, vehicle.getWholePhotoFileId());
        addIfPresent(ids, vehicle.getVehicleLicenseFrontFileId());
        addIfPresent(ids, vehicle.getVehicleLicenseBackFileId());
        addIfPresent(ids, vehicle.getTransportPermitFileId());
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, SysVehicleFile> files = new LinkedHashMap<>();
        fileMapper.selectBatchIds(ids).forEach(item -> files.put(item.getId(), item));
        List<VehicleFileVO> result = new ArrayList<>();
        files.values().forEach(item -> {
            VehicleFileVO vo = new VehicleFileVO();
            vo.setId(item.getId());
            vo.setDocType(item.getDocType());
            vo.setSide(item.getSide());
            vo.setOriginalName(item.getOriginalName());
            vo.setContentType(item.getContentType());
            vo.setFileSize(item.getFileSize());
            vo.setOcrStatus(item.getOcrStatus());
            vo.setCreateTime(item.getCreateTime());
            result.add(vo);
        });
        return result;
    }

    private Comparator<SysVehicle> comparator(VehicleQuery query, Map<Long, SysDept> depts,
                                              Map<Long, SysVehicleModel> models,
                                              Map<Long, String> userNames) {
        Comparator<SysVehicle> fallback = Comparator.comparing(SysVehicle::getId);
        String sortBy = query.getSortBy();
        if (!StringUtils.hasText(sortBy)) {
            return fallback;
        }
        Comparator<SysVehicle> comparator = switch (sortBy) {
            case "plateNo" -> Comparator.comparing(SysVehicle::getPlateNo,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "vehicleCategory" -> Comparator.comparing(SysVehicle::getVehicleCategory,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "vehicleType" -> Comparator.comparing(SysVehicle::getVehicleType,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "vehicleLoad" -> Comparator.comparing(SysVehicle::getVehicleLoad,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "vehicleVolume" -> Comparator.comparing(SysVehicle::getVehicleVolume,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "energyType" -> Comparator.comparing(SysVehicle::getEnergyType,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "fleetOwnership" -> Comparator.comparing(SysVehicle::getFleetOwnership,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "deptName" -> Comparator.comparing(item -> deptName(depts, item.getDeptId()),
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "status" -> Comparator.comparing(SysVehicle::getStatus,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "updateTime" -> Comparator.comparing(SysVehicle::getUpdateTime,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "updateByName" -> Comparator.comparing(item -> userNames.get(item.getUpdateBy()),
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "modelLengthM" -> Comparator.comparing(item -> modelLength(models, item.getModelId()),
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "id" -> Comparator.comparing(SysVehicle::getId);
            default -> null;
        };
        if (comparator == null) {
            return fallback;
        }
        if ("desc".equalsIgnoreCase(query.getSortOrder())) {
            comparator = comparator.reversed();
        }
        return comparator.thenComparing(SysVehicle::getId);
    }

    private VehicleVO toVO(SysVehicle vehicle, Map<Long, SysDept> depts, Map<Long, SysVehicleModel> models,
                           Map<Long, String> userNames, Map<Long, SysDriver> drivers,
                           Set<Long> scopeDeptIds, List<VehicleFileVO> files) {
        SysVehicleModel model = vehicle.getModelId() == null ? null : models.get(vehicle.getModelId());
        VehicleVO vo = new VehicleVO();
        vo.setId(vehicle.getId());
        vo.setPlateNo(vehicle.getPlateNo());
        vo.setVehicleCategory(vehicle.getVehicleCategory());
        vo.setVehicleCategoryText(VehicleCategory.labelOf(vehicle.getVehicleCategory()));
        vo.setModelId(vehicle.getModelId());
        vo.setModelName(model == null ? null : model.getModelName());
        vo.setModelLengthM(model == null ? null : model.getLengthM());
        vo.setVehicleType(vehicle.getVehicleType());
        vo.setVehicleLoad(vehicle.getVehicleLoad());
        vo.setVehicleVolume(vehicle.getVehicleVolume());
        vo.setEnergyType(vehicle.getEnergyType());
        vo.setEnergyTypeText(energyLabel(vehicle.getEnergyType()));
        vo.setFleetOwnership(vehicle.getFleetOwnership());
        vo.setFleetOwnershipText(FleetOwnership.labelOf(vehicle.getFleetOwnership()));
        vo.setUsageScope(vehicle.getUsageScope());
        vo.setUsageScopeText(UsageScope.labelOf(vehicle.getUsageScope()));
        vo.setDeptId(vehicle.getDeptId());
        vo.setDeptName(deptName(depts, vehicle.getDeptId()));
        vo.setDriverId(vehicle.getDriverId());
        SysDriver driver = vehicle.getDriverId() == null ? null : drivers.get(vehicle.getDriverId());
        vo.setDriverName(driver == null ? driverName(drivers, vehicle) : driver.getDriverName());
        vo.setDriverPhone(driver == null ? vehicle.getDriverPhone() : driver.getDriverPhone());
        vo.setStatus(vehicle.getStatus());
        vo.setRemark(vehicle.getRemark());
        vo.setVehicleLicenseNo(vehicle.getVehicleLicenseNo());
        vo.setTransportPermitNo(vehicle.getTransportPermitNo());
        vo.setFrontPhotoFileId(vehicle.getFrontPhotoFileId());
        vo.setRearPhotoFileId(vehicle.getRearPhotoFileId());
        vo.setWholePhotoFileId(vehicle.getWholePhotoFileId());
        vo.setVehicleLicenseFrontFileId(vehicle.getVehicleLicenseFrontFileId());
        vo.setVehicleLicenseBackFileId(vehicle.getVehicleLicenseBackFileId());
        vo.setTransportPermitFileId(vehicle.getTransportPermitFileId());
        vo.setVehicleLicenseOcrStatus(vehicle.getVehicleLicenseOcrStatus());
        vo.setTransportPermitOcrStatus(vehicle.getTransportPermitOcrStatus());
        vo.setCreateBy(vehicle.getCreateBy());
        vo.setCreateTime(vehicle.getCreateTime());
        vo.setUpdateBy(vehicle.getUpdateBy());
        vo.setUpdateByName(vehicle.getUpdateBy() == null ? null : userNames.get(vehicle.getUpdateBy()));
        vo.setUpdateTime(vehicle.getUpdateTime());
        vo.setScopeDeptIds(new ArrayList<>(scopeDeptIds));
        vo.setFiles(files);
        return vo;
    }

    private VehicleOptionVO toOption(SysVehicle vehicle, Map<Long, SysVehicleModel> models,
                                     Map<Long, SysDriver> drivers) {
        SysVehicleModel model = vehicle.getModelId() == null ? null : models.get(vehicle.getModelId());
        VehicleOptionVO vo = new VehicleOptionVO();
        vo.setId(vehicle.getId());
        vo.setPlateNo(vehicle.getPlateNo());
        vo.setVehicleCategory(vehicle.getVehicleCategory());
        vo.setModelId(vehicle.getModelId());
        vo.setModelName(model == null ? null : model.getModelName());
        vo.setVehicleType(vehicle.getVehicleType());
        vo.setVehicleLoad(vehicle.getVehicleLoad());
        vo.setVehicleVolume(vehicle.getVehicleVolume());
        vo.setDriverId(vehicle.getDriverId());
        vo.setDriverName(driverName(drivers, vehicle));
        vo.setDriverPhone(driverPhone(drivers, vehicle));
        return vo;
    }

    private String energyLabel(Integer value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case 1 -> "燃油";
            case 2 -> "新能源";
            default -> null;
        };
    }

    private String normalizePlate(String value) {
        String text = trim(value);
        if (text == null) {
            throw new BizException("车牌号不能为空");
        }
        return text.toUpperCase(Locale.ROOT);
    }

    private String normalizeVin(String value) {
        String text = trim(value);
        return text == null ? null : text.toUpperCase(Locale.ROOT);
    }

    /** 车辆司机关联：按 driver_id 批量取司机档案，供实时姓名/电话与筛选使用 */
    private Map<Long, SysDriver> driverMap(List<SysVehicle> vehicles) {
        Set<Long> ids = new HashSet<>();
        vehicles.forEach(item -> {
            if (item.getDriverId() != null) {
                ids.add(item.getDriverId());
            }
        });
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, SysDriver> result = new HashMap<>();
        driverMapper.selectBatchIds(ids).forEach(item -> result.put(item.getId(), item));
        return result;
    }

    /** 司机姓名：有司机档案取实时值，无关联时回退历史冗余值（V64 假删列） */
    private String driverName(Map<Long, SysDriver> drivers, SysVehicle vehicle) {
        if (vehicle.getDriverId() == null) {
            return vehicle.getDriverName();
        }
        SysDriver driver = drivers.get(vehicle.getDriverId());
        return driver == null ? vehicle.getDriverName() : driver.getDriverName();
    }

    /** 司机电话：有司机档案取实时值，无关联时回退历史冗余值（V64 假删列） */
    private String driverPhone(Map<Long, SysDriver> drivers, SysVehicle vehicle) {
        if (vehicle.getDriverId() == null) {
            return vehicle.getDriverPhone();
        }
        SysDriver driver = drivers.get(vehicle.getDriverId());
        return driver == null ? vehicle.getDriverPhone() : driver.getDriverPhone();
    }

    /** 司机必须存在；新选或换人要求启用，沿用已停用的原司机允许保存 */
    private void validateDriver(Long driverId, Long currentDriverId) {
        if (driverId == null) {
            return;
        }
        SysDriver driver = driverMapper.selectById(driverId);
        if (driver == null) {
            throw new BizException("所选司机不存在或已删除");
        }
        if (!Boolean.TRUE.equals(driver.getStatus()) && !Objects.equals(driverId, currentDriverId)) {
            throw new BizException("所选司机已停用，请重新选择");
        }
    }

    private Map<Long, String> resolveUserNames(List<SysVehicle> vehicles) {
        Set<Long> ids = new HashSet<>();
        vehicles.forEach(item -> {
            if (item.getUpdateBy() != null) {
                ids.add(item.getUpdateBy());
            }
        });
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

    private String modelName(Map<Long, SysVehicleModel> models, Long modelId) {
        SysVehicleModel model = modelId == null ? null : models.get(modelId);
        return model == null ? null : model.getModelName();
    }

    private BigDecimal modelLength(Map<Long, SysVehicleModel> models, Long modelId) {
        SysVehicleModel model = modelId == null ? null : models.get(modelId);
        return model == null ? null : model.getLengthM();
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

    private boolean contains(String source, String keyword) {
        return keyword == null || (source != null
                && source.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT)));
    }

    private String trim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
