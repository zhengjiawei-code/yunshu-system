package com.yunshu.modules.transport.service;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import com.yunshu.modules.system.dept.service.UserOrgService;
import com.yunshu.modules.system.route.entity.SysRoute;
import com.yunshu.modules.system.route.mapper.SysRouteMapper;
import com.yunshu.modules.transport.dto.CompanyRatioSaveRequest;
import com.yunshu.modules.transport.dto.VolumeRatioSaveRequest;
import com.yunshu.modules.transport.entity.SysCompanyVolumeRatio;
import com.yunshu.modules.transport.entity.SysConfig;
import com.yunshu.modules.transport.mapper.SysCompanyVolumeRatioMapper;
import com.yunshu.modules.transport.mapper.SysConfigMapper;
import com.yunshu.modules.transport.vo.CompanyRatioVO;
import com.yunshu.modules.transport.vo.VolumeRatioVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 重泡比配置（#31/#32）：全局默认存 sys_config.fee.volume_weight_ratio（默认 333），
 * 线路级存 sys_route.volume_weight_ratio；线路为空或 0 时回落全局。
 */
@Service
@RequiredArgsConstructor
public class VolumeRatioService {

    public static final String CONFIG_KEY = "fee.volume_weight_ratio";
    private static final BigDecimal DEFAULT_RATIO = new BigDecimal("333");
    private static final Integer DEPT_TYPE_HQ = 1;
    private static final Integer DEPT_TYPE_COMPANY = 2;

    private final SysConfigMapper configMapper;
    private final SysRouteMapper routeMapper;
    private final SysCompanyVolumeRatioMapper companyRatioMapper;
    private final SysDeptMapper deptMapper;
    private final UserOrgService userOrgService;

    /* ---------------- 公司级重泡比（V43） ---------------- */

    /** 公司级重泡比列表：总部看全部公司，分公司只看本公司 */
    public CompanyRatioVO companyRatios() {
        UserOrgService.UserOrg org = userOrgService.current();
        BigDecimal platform = globalRatio();
        List<SysDept> companies = userOrgService.allDepts().stream()
                .filter(dept -> Boolean.TRUE.equals(dept.getStatus()))
                .filter(dept -> Objects.equals(DEPT_TYPE_HQ, dept.getDeptType())
                        || Objects.equals(DEPT_TYPE_COMPANY, dept.getDeptType()))
                .filter(dept -> org.hq() || Objects.equals(dept.getId(), org.companyId()))
                .sorted(Comparator.comparing(SysDept::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SysDept::getId))
                .toList();
        Map<Long, BigDecimal> configured = new HashMap<>();
        if (!companies.isEmpty()) {
            List<Long> ids = companies.stream().map(SysDept::getId).toList();
            for (SysCompanyVolumeRatio row : companyRatioMapper.selectList(
                    Wrappers.<SysCompanyVolumeRatio>lambdaQuery()
                            .in(SysCompanyVolumeRatio::getCompanyDeptId, ids))) {
                configured.put(row.getCompanyDeptId(), row.getVolumeWeightRatio());
            }
        }
        List<CompanyRatioVO.CompanyRow> rows = new ArrayList<>();
        for (SysDept company : companies) {
            CompanyRatioVO.CompanyRow row = new CompanyRatioVO.CompanyRow();
            row.setCompanyDeptId(company.getId());
            row.setCompanyName(company.getDeptName());
            BigDecimal value = configured.get(company.getId());
            row.setVolumeWeightRatio(value);
            row.setEffectiveRatio(value == null || value.signum() <= 0 ? platform : value);
            row.setEditable(org.hq() || Objects.equals(company.getId(), org.companyId()));
            rows.add(row);
        }
        CompanyRatioVO vo = new CompanyRatioVO();
        vo.setPlatformRatio(platform);
        vo.setScopeType(org.hq() ? "HQ" : "COMPANY");
        vo.setCompanyId(org.companyId());
        vo.setCompanies(rows);
        return vo;
    }

    /** 保存单个公司重泡比：分公司只能改本公司 */
    @Transactional(rollbackFor = Exception.class)
    public CompanyRatioVO saveCompanyRatio(CompanyRatioSaveRequest request) {
        saveCompanyRatioInternal(request);
        return companyRatios();
    }

    /** 总部批量保存公司重泡比；分公司调用直接拒绝 */
    @Transactional(rollbackFor = Exception.class)
    public CompanyRatioVO saveCompanyRatios(List<CompanyRatioSaveRequest> rows) {
        UserOrgService.UserOrg org = userOrgService.current();
        if (!org.hq()) {
            throw new BizException(403, "仅总部可批量维护公司重泡比");
        }
        for (CompanyRatioSaveRequest row : rows) {
            saveCompanyRatioInternal(row);
        }
        return companyRatios();
    }

    private void saveCompanyRatioInternal(CompanyRatioSaveRequest request) {
        UserOrgService.UserOrg org = userOrgService.current();
        if (request.getCompanyDeptId() == null) {
            throw new BizException(400, "公司ID不能为空");
        }
        if (!org.hq() && !Objects.equals(request.getCompanyDeptId(), org.companyId())) {
            throw new BizException(403, "只能维护本公司的重泡比");
        }
        BigDecimal value = request.getVolumeWeightRatio();
        if (value == null || value.signum() <= 0) {
            throw new BizException(400, "公司重泡比必须大于0");
        }
        SysDept company = deptMapper.selectById(request.getCompanyDeptId());
        if (company == null || !Boolean.TRUE.equals(company.getStatus())) {
            throw new BizException(400, "公司不存在或已停用：" + request.getCompanyDeptId());
        }
        if (!Objects.equals(DEPT_TYPE_HQ, company.getDeptType())
                && !Objects.equals(DEPT_TYPE_COMPANY, company.getDeptType())) {
            throw new BizException(400, "只能为总部或分公司配置重泡比");
        }
        SysCompanyVolumeRatio exists = companyRatioMapper.selectOne(
                Wrappers.<SysCompanyVolumeRatio>lambdaQuery()
                        .eq(SysCompanyVolumeRatio::getCompanyDeptId, company.getId())
                        .last("LIMIT 1"));
        if (exists == null) {
            SysCompanyVolumeRatio row = new SysCompanyVolumeRatio();
            row.setCompanyDeptId(company.getId());
            row.setCompanyName(company.getDeptName());
            row.setVolumeWeightRatio(value);
            row.setRemark("公司重泡比维护");
            companyRatioMapper.insert(row);
        } else {
            companyRatioMapper.update(null, new UpdateWrapper<SysCompanyVolumeRatio>()
                    .eq("id", exists.getId())
                    .set("company_name", company.getDeptName())
                    .set("volume_weight_ratio", value));
        }
    }

    /** 当前账号所属公司的生效重泡比：公司值>0 用公司值，否则平台兜底 */
    public BigDecimal currentCompanyRatio() {
        BigDecimal platform = globalRatio();
        UserOrgService.UserOrg org = userOrgService.current();
        if (org.companyId() == null) {
            return platform;
        }
        BigDecimal value = companyRatioMap(List.of(org.companyId())).get(org.companyId());
        return value == null || value.signum() <= 0 ? platform : value;
    }

    /** 公司重泡比内存映射：key=公司机构ID；缺行或非正数时按平台值处理由调用方负责 */
    public Map<Long, BigDecimal> companyRatioMap(Collection<Long> companyIds) {
        Map<Long, BigDecimal> result = new HashMap<>();
        if (companyIds == null || companyIds.isEmpty()) {
            return result;
        }
        for (SysCompanyVolumeRatio row : companyRatioMapper.selectList(
                Wrappers.<SysCompanyVolumeRatio>lambdaQuery()
                        .in(SysCompanyVolumeRatio::getCompanyDeptId, companyIds))) {
            result.put(row.getCompanyDeptId(), row.getVolumeWeightRatio());
        }
        return result;
    }

    public VolumeRatioVO get() {
        BigDecimal global = globalRatio();
        List<SysRoute> routes = routeMapper.selectList(Wrappers.<SysRoute>lambdaQuery()
                .orderByAsc(SysRoute::getId)
                .last("LIMIT 500"));
        List<VolumeRatioVO.RouteRow> rows = new ArrayList<>();
        for (SysRoute route : routes) {
            VolumeRatioVO.RouteRow row = new VolumeRatioVO.RouteRow();
            row.setRouteId(route.getId());
            row.setRouteCode(route.getRouteCode());
            row.setRouteName(route.getRouteName());
            row.setVolumeWeightRatio(route.getVolumeWeightRatio());
            row.setEffectiveRatio(effective(route.getVolumeWeightRatio(), global));
            rows.add(row);
        }
        VolumeRatioVO vo = new VolumeRatioVO();
        vo.setGlobalRatio(global);
        vo.setRoutes(rows);
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public VolumeRatioVO save(VolumeRatioSaveRequest request) {
        if (!userOrgService.current().hq()) {
            throw new BizException(403, "仅总部可维护平台级重泡比与线路覆盖");
        }
        BigDecimal global = request.getGlobalRatio();
        if (global == null || global.signum() <= 0) {
            throw new BizException(400, "全局重泡比必须大于0");
        }
        if (request.getRoutes() != null) {
            for (VolumeRatioSaveRequest.RouteItem item : request.getRoutes()) {
                if (item.getVolumeWeightRatio() != null && item.getVolumeWeightRatio().signum() <= 0) {
                    throw new BizException(400, "线路重泡比必须大于0或留空");
                }
                long exists = routeMapper.selectCount(Wrappers.<SysRoute>lambdaQuery()
                        .eq(SysRoute::getId, item.getRouteId()));
                if (exists == 0) {
                    throw new BizException(400, "线路不存在：" + item.getRouteId());
                }
                routeMapper.update(null, new UpdateWrapper<SysRoute>()
                        .eq("id", item.getRouteId())
                        .set("volume_weight_ratio", item.getVolumeWeightRatio()));
            }
        }

        SysConfig config = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                .eq(SysConfig::getConfigKey, CONFIG_KEY)
                .last("LIMIT 1"));
        String value = global.stripTrailingZeros().toPlainString();
        if (config == null) {
            config = new SysConfig();
            config.setConfigKey(CONFIG_KEY);
            config.setConfigValue(value);
            config.setConfigName("全局默认重泡比(kg/m³)");
            config.setValueType("number");
            config.setRemark("取值>0；线路未配置时回落此值");
            configMapper.insert(config);
        } else {
            configMapper.update(null, new UpdateWrapper<SysConfig>()
                    .eq("id", config.getId())
                    .set("config_value", value));
        }
        return get();
    }

    public BigDecimal globalRatio() {
        SysConfig config = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                .eq(SysConfig::getConfigKey, CONFIG_KEY)
                .last("LIMIT 1"));
        if (config == null || !StringUtils.hasText(config.getConfigValue())) {
            return DEFAULT_RATIO;
        }
        try {
            BigDecimal value = new BigDecimal(config.getConfigValue().trim());
            return value.signum() <= 0 ? DEFAULT_RATIO : value;
        } catch (NumberFormatException ex) {
            return DEFAULT_RATIO;
        }
    }

    private BigDecimal effective(BigDecimal routeRatio, BigDecimal global) {
        return routeRatio == null || routeRatio.signum() <= 0 ? global : routeRatio;
    }
}
