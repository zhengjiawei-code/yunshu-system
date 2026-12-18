package com.yunshu.modules.capacity.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.capacity.constant.DriverVehicleClass;
import com.yunshu.modules.capacity.constant.UsageScope;
import com.yunshu.modules.capacity.constant.VehicleDocType;
import com.yunshu.modules.capacity.dto.DriverQuery;
import com.yunshu.modules.capacity.dto.DriverSaveRequest;
import com.yunshu.modules.capacity.entity.SysVehicleFile;
import com.yunshu.modules.capacity.mapper.SysVehicleFileMapper;
import com.yunshu.modules.capacity.support.VehicleScopeService;
import com.yunshu.modules.capacity.vo.CapacityPageVO;
import com.yunshu.modules.capacity.vo.DeptOptionVO;
import com.yunshu.modules.capacity.vo.DictOptionVO;
import com.yunshu.modules.capacity.vo.DriverFormOptionsVO;
import com.yunshu.modules.capacity.vo.DriverVO;
import com.yunshu.modules.capacity.vo.VehicleFileVO;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import com.yunshu.modules.system.dept.service.UserOrgService;
import com.yunshu.modules.transport.entity.SysDriver;
import com.yunshu.modules.transport.mapper.SysDriverMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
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
 * 司机管理：查看不受数据范围限制；证件/照片复用运力文件表与上传接口。
 * 身份证与驾驶证正反面为必传，使用范围支持「指定机构」自定义清单。
 */
@Service
@RequiredArgsConstructor
public class DriverService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final Pattern ID_CARD = Pattern.compile("^\\d{17}[\\dX]$");

    private final SysDriverMapper driverMapper;

    private final SysVehicleFileMapper fileMapper;

    private final SysDeptMapper deptMapper;

    private final UserOrgService userOrgService;

    private final VehicleScopeService scopeService;

    @DS("slave")
    public CapacityPageVO<DriverVO> page(DriverQuery query) {
        String keyword = trim(query.getKeyword());
        Map<Long, SysDept> depts = userOrgService.deptMap();
        Map<Long, Set<Long>> scopeMap = scopeService.scopeMap(VehicleScopeService.BIZ_DRIVER);
        List<SysDriver> all = driverMapper.selectList(Wrappers.<SysDriver>lambdaQuery()
                .orderByAsc(SysDriver::getId));
        Map<Long, String> userNames = resolveUserNames(all);

        LocalDate expiryStart = parseDate(query.getLicenseExpiryStart());
        LocalDate expiryEnd = parseDate(query.getLicenseExpiryEnd());

        List<SysDriver> filtered = all.stream()
                .filter(item -> keyword == null
                        || contains(item.getDriverName(), keyword)
                        || contains(item.getDriverPhone(), keyword)
                        || contains(item.getIdCardNo(), keyword))
                .filter(item -> contains(item.getDriverName(), query.getDriverName()))
                .filter(item -> contains(item.getDriverPhone(), query.getDriverPhone()))
                .filter(item -> contains(item.getIdCardNo(), query.getIdCardNo()))
                .filter(item -> contains(item.getVehicleClass(), query.getVehicleClass()))
                .filter(item -> query.getUpdateByName() == null
                        || contains(userNames.get(item.getUpdateBy()), query.getUpdateByName()))
                .filter(item -> query.getUsageScope() == null
                        || Objects.equals(query.getUsageScope(), item.getUsageScope()))
                .filter(item -> query.getStatus() == null || Objects.equals(query.getStatus(), item.getStatus()))
                .filter(item -> query.getDeptId() == null || Objects.equals(query.getDeptId(), item.getDeptId()))
                .filter(item -> inExpiryRange(item.getLicenseExpiryDate(), expiryStart, expiryEnd))
                .filter(item -> query.getIds() == null || query.getIds().isEmpty()
                        || query.getIds().contains(item.getId()))
                .sorted(comparator(query, depts, userNames))
                .toList();

        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 20 : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        int from = Math.min((pageNum - 1) * pageSize, filtered.size());
        int to = Math.min(from + pageSize, filtered.size());

        CapacityPageVO<DriverVO> result = new CapacityPageVO<>();
        result.setRecords(filtered.subList(from, to).stream()
                .map(item -> toVO(item, depts, userNames,
                        scopeMap.getOrDefault(item.getId(), Set.of()), List.of()))
                .toList());
        result.setTotal(filtered.size());
        result.setPage(pageNum);
        result.setPageSize(pageSize);
        return result;
    }

    @DS("slave")
    public DriverFormOptionsVO formOptions() {
        DriverFormOptionsVO vo = new DriverFormOptionsVO();
        vo.setUsageScopes(List.of(
                new DictOptionVO(UsageScope.ALL, "全部机构"),
                new DictOptionVO(UsageScope.OWN, "本机构"),
                new DictOptionVO(UsageScope.SUBTREE, "本机构及下级"),
                new DictOptionVO(UsageScope.CUSTOM, "指定机构")));
        vo.setVehicleClasses(DriverVehicleClass.OPTIONS);

        Map<Long, SysDept> depts = userOrgService.deptMap();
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
    public DriverVO detail(Long id) {
        SysDriver driver = require(id);
        return toVO(driver, userOrgService.deptMap(), resolveUserNames(List.of(driver)),
                new HashSet<>(scopeService.scopeDeptIds(VehicleScopeService.BIZ_DRIVER, id)),
                loadFiles(driver));
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public Long create(DriverSaveRequest request) {
        UserOrgService.UserOrg org = userOrgService.current();
        SysDept dept = requireDept(request.getDeptId());
        scopeService.validateScope(request.getUsageScope(), dept.getId(), request.getScopeDeptIds());
        validateNumbers(request);
        validatePhotos(request, null);
        validateFiles(request);

        SysDriver driver = new SysDriver();
        apply(driver, request, dept.getId(), org.userId());
        driver.setCreateTime(LocalDateTime.now());
        driverMapper.insert(driver);
        scopeService.replaceScope(VehicleScopeService.BIZ_DRIVER, driver.getId(),
                request.getUsageScope(), request.getScopeDeptIds());
        return driver.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void update(Long id, DriverSaveRequest request) {
        SysDriver existing = require(id);
        SysDept dept = requireDept(request.getDeptId());
        scopeService.validateScope(request.getUsageScope(), dept.getId(), request.getScopeDeptIds());
        validateNumbers(request);
        validatePhotos(request, existing);
        validateFiles(request);
        UserOrgService.UserOrg org = userOrgService.current();

        driverMapper.update(null, Wrappers.<SysDriver>lambdaUpdate()
                .eq(SysDriver::getId, id)
                .set(SysDriver::getDriverName, request.getDriverName().trim())
                .set(SysDriver::getDriverPhone, request.getDriverPhone().trim())
                .set(SysDriver::getDeptId, dept.getId())
                .set(SysDriver::getUsageScope, request.getUsageScope())
                .set(SysDriver::getIdCardNo, normalizeIdCard(request.getIdCardNo()))
                .set(SysDriver::getLicenseExpiryDate, request.getLicenseExpiryDate())
                .set(SysDriver::getVehicleClass, DriverVehicleClass.normalize(request.getVehicleClass()))
                .set(SysDriver::getIdCardFrontFileId, request.getIdCardFrontFileId())
                .set(SysDriver::getIdCardBackFileId, request.getIdCardBackFileId())
                .set(SysDriver::getLicenseFrontFileId, request.getLicenseFrontFileId())
                .set(SysDriver::getLicenseBackFileId, request.getLicenseBackFileId())
                .set(SysDriver::getStatus,
                        request.getStatus() == null ? existing.getStatus() : request.getStatus())
                .set(SysDriver::getUpdateBy, org.userId())
                .set(SysDriver::getUpdateTime, LocalDateTime.now()));
        scopeService.replaceScope(VehicleScopeService.BIZ_DRIVER, id,
                request.getUsageScope(), request.getScopeDeptIds());
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void updateStatus(Long id, Boolean status) {
        require(id);
        UserOrgService.UserOrg org = userOrgService.current();
        driverMapper.update(null, Wrappers.<SysDriver>lambdaUpdate()
                .eq(SysDriver::getId, id)
                .set(SysDriver::getStatus, Boolean.TRUE.equals(status))
                .set(SysDriver::getUpdateBy, org.userId())
                .set(SysDriver::getUpdateTime, LocalDateTime.now()));
    }

    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void delete(Long id) {
        require(id);
        driverMapper.deleteById(id);
        scopeService.replaceScope(VehicleScopeService.BIZ_DRIVER, id, UsageScope.ALL, null);
    }

    /* ---------------- 内部实现 ---------------- */

    private void apply(SysDriver driver, DriverSaveRequest request, Long deptId, Long userId) {
        driver.setDriverName(request.getDriverName().trim());
        driver.setDriverPhone(request.getDriverPhone().trim());
        driver.setDeptId(deptId);
        driver.setUsageScope(request.getUsageScope());
        driver.setIdCardNo(normalizeIdCard(request.getIdCardNo()));
        driver.setLicenseExpiryDate(request.getLicenseExpiryDate());
        driver.setVehicleClass(DriverVehicleClass.normalize(request.getVehicleClass()));
        driver.setIdCardFrontFileId(request.getIdCardFrontFileId());
        driver.setIdCardBackFileId(request.getIdCardBackFileId());
        driver.setLicenseFrontFileId(request.getLicenseFrontFileId());
        driver.setLicenseBackFileId(request.getLicenseBackFileId());
        driver.setStatus(request.getStatus() == null || request.getStatus());
        driver.setCreateBy(userId);
        driver.setUpdateBy(userId);
    }

    private void validateNumbers(DriverSaveRequest request) {
        String idCard = normalizeIdCard(request.getIdCardNo());
        if (idCard != null && !ID_CARD.matcher(idCard).matches()) {
            throw new BizException("身份证号需为 18 位，最后一位可为 X");
        }
        if (!DriverVehicleClass.isValid(request.getVehicleClass())) {
            throw new BizException("准驾车型仅支持 A1、A2、B1、B2、C1");
        }
    }

    /**
     * 司机证件照片口径：新增必传四张；存量编辑不强制补图，但一旦补图必须四张齐全。
     * existing 为空表示新增。
     */
    private void validatePhotos(DriverSaveRequest request, SysDriver existing) {
        int filled = (request.getIdCardFrontFileId() == null ? 0 : 1)
                + (request.getIdCardBackFileId() == null ? 0 : 1)
                + (request.getLicenseFrontFileId() == null ? 0 : 1)
                + (request.getLicenseBackFileId() == null ? 0 : 1);
        if (existing == null) {
            if (filled != 4) {
                throw new BizException("请上传身份证正反面与驾驶证正反面共四张照片");
            }
            return;
        }
        if (filled != 0 && filled != 4) {
            throw new BizException("身份证正反面、驾驶证正反面需四张齐全后再保存");
        }
    }

    private void validateFiles(DriverSaveRequest request) {
        List<Long> ids = new ArrayList<>();
        addIfPresent(ids, request.getIdCardFrontFileId());
        addIfPresent(ids, request.getIdCardBackFileId());
        addIfPresent(ids, request.getLicenseFrontFileId());
        addIfPresent(ids, request.getLicenseBackFileId());
        if (ids.isEmpty()) {
            return;
        }
        List<SysVehicleFile> files = fileMapper.selectBatchIds(ids);
        if (files.size() != new HashSet<>(ids).size()) {
            throw new BizException("证件照片不存在或已删除，请重新上传");
        }
        boolean docTypeValid = files.stream().allMatch(item ->
                VehicleDocType.DRIVER_ID_CARD.equals(item.getDocType())
                        || VehicleDocType.DRIVER_LICENSE.equals(item.getDocType()));
        if (!docTypeValid) {
            throw new BizException("证件照片类型不合法，请重新上传");
        }
    }

    private void addIfPresent(List<Long> ids, Long id) {
        if (id != null) {
            ids.add(id);
        }
    }

    private SysDept requireDept(Long deptId) {
        if (deptId == null) {
            throw new BizException("请选择所属机构");
        }
        SysDept dept = deptMapper.selectById(deptId);
        if (dept == null || !Boolean.TRUE.equals(dept.getStatus())) {
            throw new BizException("所属机构不存在或已停用");
        }
        return dept;
    }

    private SysDriver require(Long id) {
        SysDriver driver = id == null ? null : driverMapper.selectById(id);
        if (driver == null) {
            throw new BizException(404, "司机不存在或已删除");
        }
        return driver;
    }

    private List<VehicleFileVO> loadFiles(SysDriver driver) {
        List<Long> ids = new ArrayList<>();
        addIfPresent(ids, driver.getIdCardFrontFileId());
        addIfPresent(ids, driver.getIdCardBackFileId());
        addIfPresent(ids, driver.getLicenseFrontFileId());
        addIfPresent(ids, driver.getLicenseBackFileId());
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

    private DriverVO toVO(SysDriver driver, Map<Long, SysDept> depts, Map<Long, String> userNames,
                          Set<Long> scopeDeptIds, List<VehicleFileVO> files) {
        DriverVO vo = new DriverVO();
        vo.setId(driver.getId());
        vo.setDriverName(driver.getDriverName());
        vo.setDriverPhone(driver.getDriverPhone());
        vo.setDeptId(driver.getDeptId());
        SysDept dept = driver.getDeptId() == null ? null : depts.get(driver.getDeptId());
        vo.setDeptName(dept == null ? null : dept.getDeptName());
        vo.setUsageScope(driver.getUsageScope());
        vo.setUsageScopeText(usageScopeText(driver.getUsageScope()));
        vo.setScopeDeptIds(new ArrayList<>(scopeDeptIds));
        vo.setIdCardNo(driver.getIdCardNo());
        vo.setLicenseExpiryDate(driver.getLicenseExpiryDate());
        vo.setVehicleClass(driver.getVehicleClass());
        vo.setIdCardFrontFileId(driver.getIdCardFrontFileId());
        vo.setIdCardBackFileId(driver.getIdCardBackFileId());
        vo.setLicenseFrontFileId(driver.getLicenseFrontFileId());
        vo.setLicenseBackFileId(driver.getLicenseBackFileId());
        vo.setStatus(driver.getStatus());
        vo.setCreateBy(driver.getCreateBy());
        vo.setCreateTime(driver.getCreateTime());
        vo.setUpdateBy(driver.getUpdateBy());
        vo.setUpdateByName(driver.getUpdateBy() == null ? null : userNames.get(driver.getUpdateBy()));
        vo.setUpdateTime(driver.getUpdateTime());
        vo.setFiles(files);
        return vo;
    }

    private String usageScopeText(Integer value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case UsageScope.ALL -> "全部机构";
            case UsageScope.OWN -> "本机构";
            case UsageScope.SUBTREE -> "本机构及下级";
            case UsageScope.CUSTOM -> "指定机构";
            default -> null;
        };
    }

    private Comparator<SysDriver> comparator(DriverQuery query, Map<Long, SysDept> depts,
                                             Map<Long, String> userNames) {
        Comparator<SysDriver> fallback = Comparator.comparing(SysDriver::getId);
        String sortBy = query.getSortBy();
        if (!StringUtils.hasText(sortBy)) {
            return fallback;
        }
        Comparator<SysDriver> comparator = switch (sortBy) {
            case "driverName" -> Comparator.comparing(SysDriver::getDriverName,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "driverPhone" -> Comparator.comparing(SysDriver::getDriverPhone,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "deptName" -> Comparator.comparing(item -> deptName(depts, item.getDeptId()),
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "usageScope" -> Comparator.comparing(SysDriver::getUsageScope,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "vehicleClass" -> Comparator.comparing(SysDriver::getVehicleClass,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "licenseExpiryDate" -> Comparator.comparing(SysDriver::getLicenseExpiryDate,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "idCardNo" -> Comparator.comparing(SysDriver::getIdCardNo,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "status" -> Comparator.comparing(SysDriver::getStatus,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "updateTime" -> Comparator.comparing(SysDriver::getUpdateTime,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "updateByName" -> Comparator.comparing(item -> userNames.get(item.getUpdateBy()),
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "id" -> Comparator.comparing(SysDriver::getId);
            default -> null;
        };
        if (comparator == null) {
            return fallback;
        }
        if ("desc".equalsIgnoreCase(query.getSortOrder())) {
            comparator = comparator.reversed();
        }
        return comparator.thenComparing(SysDriver::getId);
    }

    private Map<Long, String> resolveUserNames(List<SysDriver> drivers) {
        Set<Long> ids = new HashSet<>();
        drivers.forEach(item -> {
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

    private boolean inExpiryRange(LocalDate value, LocalDate start, LocalDate end) {
        if (start == null && end == null) {
            return true;
        }
        if (value == null) {
            return false;
        }
        if (start != null && value.isBefore(start)) {
            return false;
        }
        return end == null || !value.isAfter(end);
    }

    private LocalDate parseDate(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.length() > 10 ? value.substring(0, 10) : value);
        } catch (Exception ex) {
            return null;
        }
    }

    private String normalizeIdCard(String value) {
        String text = trim(value);
        return text == null ? null : text.toUpperCase(Locale.ROOT);
    }

    private String deptName(Map<Long, SysDept> depts, Long deptId) {
        SysDept dept = deptId == null ? null : depts.get(deptId);
        return dept == null ? null : dept.getDeptName();
    }

    private boolean contains(String source, String keyword) {
        return keyword == null || (source != null
                && source.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT)));
    }

    private String trim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
