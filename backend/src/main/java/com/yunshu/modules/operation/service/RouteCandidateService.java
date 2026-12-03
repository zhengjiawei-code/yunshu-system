package com.yunshu.modules.operation.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.operation.vo.RouteCandidateVO;
import com.yunshu.modules.system.carrier.entity.SysCarrier;
import com.yunshu.modules.system.carrier.mapper.SysCarrierMapper;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.service.UserOrgService;
import com.yunshu.modules.system.region.entity.SysRegion;
import com.yunshu.modules.system.region.mapper.SysRegionMapper;
import com.yunshu.modules.system.route.entity.SysRoute;
import com.yunshu.modules.system.route.entity.SysRouteCompany;
import com.yunshu.modules.system.route.entity.SysRouteTransfer;
import com.yunshu.modules.system.route.mapper.SysRouteCompanyMapper;
import com.yunshu.modules.system.route.mapper.SysRouteMapper;
import com.yunshu.modules.system.route.mapper.SysRouteTransferMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 开单路由拼接（方案第 6 章）。
 * 链路支持三种形态：O --E2--> R、O --E1*--> D --E2--> R、O --E1*--> D（网点名命中，直达收尾）。
 * 排序：节点数升序 → 末段直达优先 → 区域匹配深度（街道>区县>市>省）→ 总时效 → 总里程 → 末段排序号 → 末段 id。
 * 路由两表豁免数据权限，公司授权在服务层显式过滤。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RouteCandidateService {

    private static final int MAX_CANDIDATES = 50;
    private static final int MAX_E1_EDGES = 4;
    private static final int MAX_DEST_DISTRICTS = 30;
    private static final int SCOPE_ROUTE = 1;
    private static final int SCOPE_TRANSFER = 2;
    private static final int TYPE_DIRECT = 1;
    /** 无外转路由时的默认提供服务：自提+送货（仅兜底展示，非真实配置） */
    private static final String DEFAULT_SERVICES = "自提+送货";

    private final SysRouteMapper routeMapper;
    private final SysRouteTransferMapper transferMapper;
    private final SysRouteCompanyMapper companyMapper;
    private final SysCarrierMapper carrierMapper;
    private final SysRegionMapper regionMapper;
    private final UserOrgService userOrgService;

    /** 目的地搜索：按街道/区县/市/省名称匹配，展开为「目的地 × 可行路线」 */
    public List<RouteCandidateVO> searchDestinations(String keyword, Long originDeptId) {
        if (!StringUtils.hasText(keyword)) {
            throw new BizException("请输入目的地关键字");
        }
        String kw = keyword.trim();
        LinkedHashSet<String> targetCodes = new LinkedHashSet<>();

        List<SysRegion> towns = regionMapper.selectList(Wrappers.<SysRegion>lambdaQuery()
                .eq(SysRegion::getLevel, 4)
                .eq(SysRegion::getStatus, 1)
                .like(SysRegion::getName, kw)
                .orderByAsc(SysRegion::getCode)
                .last("LIMIT " + MAX_DEST_DISTRICTS));
        towns.forEach(item -> targetCodes.add(item.getCode()));

        List<SysRegion> districts = regionMapper.selectList(Wrappers.<SysRegion>lambdaQuery()
                .eq(SysRegion::getLevel, 3)
                .eq(SysRegion::getStatus, 1)
                .like(SysRegion::getName, kw)
                .orderByAsc(SysRegion::getCode)
                .last("LIMIT " + MAX_DEST_DISTRICTS));
        districts.forEach(item -> targetCodes.add(item.getCode()));

        List<SysRegion> cities = regionMapper.selectList(Wrappers.<SysRegion>lambdaQuery()
                .eq(SysRegion::getLevel, 2)
                .eq(SysRegion::getStatus, 1)
                .like(SysRegion::getName, kw)
                .orderByAsc(SysRegion::getCode)
                .last("LIMIT 10"));
        for (SysRegion city : cities) {
            targetCodes.addAll(childDistricts(city.getCode()));
        }

        List<SysRegion> provinces = regionMapper.selectList(Wrappers.<SysRegion>lambdaQuery()
                .eq(SysRegion::getLevel, 1)
                .eq(SysRegion::getStatus, 1)
                .like(SysRegion::getName, kw)
                .orderByAsc(SysRegion::getCode)
                .last("LIMIT 5"));
        for (SysRegion province : provinces) {
            List<SysRegion> provinceCities = regionMapper.selectList(Wrappers.<SysRegion>lambdaQuery()
                    .eq(SysRegion::getLevel, 2)
                    .eq(SysRegion::getParentCode, province.getCode())
                    .eq(SysRegion::getStatus, 1)
                    .orderByAsc(SysRegion::getCode)
                    .last("LIMIT 30"));
            for (SysRegion city : provinceCities) {
                targetCodes.addAll(childDistricts(city.getCode()));
                if (targetCodes.size() >= MAX_DEST_DISTRICTS) {
                    break;
                }
            }
            if (targetCodes.size() >= MAX_DEST_DISTRICTS) {
                break;
            }
        }

        // 别名也参与目的地关键字匹配：先取有别名的小结果集在内存过滤，不对表做全表 LIKE
        List<SysRouteTransfer> aliasRoutes = transferMapper.selectList(Wrappers.<SysRouteTransfer>lambdaQuery()
                .select(SysRouteTransfer::getId, SysRouteTransfer::getRegionCode, SysRouteTransfer::getAlias));
        for (SysRouteTransfer route : aliasRoutes) {
            if (!StringUtils.hasText(route.getAlias()) || !route.getAlias().contains(kw)) {
                continue;
            }
            String code = route.getRegionCode();
            if (!StringUtils.hasText(code)) {
                continue;
            }
            SysRegion region = regionMapper.selectById(code);
            if (region == null || !Objects.equals(region.getStatus(), 1)) {
                continue;
            }
            if (Objects.equals(region.getLevel(), 4) || Objects.equals(region.getLevel(), 3)) {
                targetCodes.add(code);
            } else if (Objects.equals(region.getLevel(), 2)) {
                targetCodes.addAll(childDistricts(code));
            }
            if (targetCodes.size() >= MAX_DEST_DISTRICTS) {
                break;
            }
        }

        List<String> limited = targetCodes.stream().limit(MAX_DEST_DISTRICTS).toList();
        RouteContext context = loadContext(limited);
        // 目的地等于某网点登记区划（直达区域）时，链路以该网点收尾，不再生成该区划的外转链路
        Map<String, RouteCandidateVO> directByDistrict = directHubCandidates(originDeptId, context);
        List<RouteCandidateVO> result = new ArrayList<>();
        for (String code : limited) {
            RouteCandidateVO direct = directByDistrict.get(code);
            if (direct != null) {
                result.add(direct);
                continue;
            }
            List<RouteCandidateVO> found = candidatesFor(code, originDeptId, context);
            if (found.isEmpty()) {
                result.add(noRouteItem(code, context));
            } else {
                result.addAll(found);
            }
        }
        // 目的地关键字也匹配运达网点名称：命中网点时追加“以网点收尾”的直达候选
        appendHubCandidates(kw, originDeptId, context, result);
        result.sort(candidateComparator());
        result.stream().limit(MAX_CANDIDATES).forEach(item -> item.setRecommended(false));
        List<RouteCandidateVO> limitedResult = result.stream().limit(MAX_CANDIDATES).toList();
        // 推荐只标排序后的第一条：含干线链路已在排序中前置；整批都无干线时自然退回第一条
        limitedResult.stream().filter(item -> !Boolean.TRUE.equals(item.getNoRoute())).findFirst()
                .ifPresent(item -> item.setRecommended(true));
        return limitedResult;
    }

    /** 按目的地编码（区县或街道）返回候选（保存时二次匹配与前端切换共用） */
    public List<RouteCandidateVO> candidates(String destDistrictCode, Long originDeptId) {
        if (!StringUtils.hasText(destDistrictCode)) {
            throw new BizException("请从候选列表中选择唯一目的地");
        }
        String targetCode = destDistrictCode.trim();
        RouteContext context = loadContext(List.of(targetCode));
        // 直达区域只保留以网点收尾的直达链路，与外转链路互斥
        RouteCandidateVO direct = directHubCandidates(originDeptId, context).get(targetCode);
        List<RouteCandidateVO> result;
        if (direct != null) {
            result = new ArrayList<>(List.of(direct));
        } else {
            result = candidatesFor(targetCode, originDeptId, context);
            // 保存/切换线路时同样保留“以网点收尾”的直达候选，保证与下拉选项一致
            RegionChain chain = chainOf(targetCode);
            String hubDistrictCode = chain != null && chain.district() != null
                    ? chain.district().getCode() : targetCode;
            appendHubCandidatesByDistrict(hubDistrictCode, originDeptId, context, result);
        }
        result.sort(candidateComparator());
        List<RouteCandidateVO> limited = result.stream().limit(MAX_CANDIDATES).toList();
        // 与下拉候选同一套规则：排序首条含干线优先，整批无干线时退回第一条
        limited.stream().filter(item -> !Boolean.TRUE.equals(item.getNoRoute())).findFirst()
                .ifPresent(item -> item.setRecommended(true));
        return limited;
    }

    private List<String> childDistricts(String cityCode) {
        return regionMapper.selectList(Wrappers.<SysRegion>lambdaQuery()
                        .eq(SysRegion::getLevel, 3)
                        .eq(SysRegion::getParentCode, cityCode)
                        .eq(SysRegion::getStatus, 1)
                        .orderByAsc(SysRegion::getCode)
                        .last("LIMIT 20"))
                .stream().map(SysRegion::getCode).toList();
    }

    /* ==================== 内部：上下文加载 ==================== */

    private RouteContext loadContext(List<String> targetCodes) {
        UserOrgService.UserOrg org = userOrgService.current();
        Long company = org.hq() ? null : org.companyId();
        Map<Long, SysDept> depts = userOrgService.deptMap();
        Long companyId = company;

        List<SysRoute> allRoutes = routeMapper.selectList(Wrappers.<SysRoute>lambdaQuery()
                .eq(SysRoute::getStatus, true));
        if (allRoutes.size() > 5000) {
            throw new BizException("路由数据量超出匹配上限，请联系管理员");
        }
        List<SysRoute> routes = allRoutes.stream()
                .filter(item -> companyId == null || Objects.equals(1L, item.getOwnerCompanyId())
                        || Objects.equals(companyId, item.getOwnerCompanyId()))
                .filter(item -> activeDept(depts, item.getOriginDeptId()) && activeDept(depts, item.getDestDeptId()))
                .toList();

        Set<String> regionCodes = new HashSet<>();
        for (String code : targetCodes) {
            SysRegion cursor = regionMapper.selectById(code);
            int guard = 0;
            while (cursor != null && guard++ < 6) {
                regionCodes.add(cursor.getCode());
                String parentCode = cursor.getParentCode();
                if (!StringUtils.hasText(parentCode) || "0".equals(parentCode)) {
                    break;
                }
                cursor = regionMapper.selectById(parentCode);
            }
        }
        if (regionCodes.isEmpty()) {
            return new RouteContext(routes, List.of(), depts, Map.of());
        }

        Set<Long> granted = new HashSet<>();
        if (companyId != null) {
            companyMapper.selectList(Wrappers.<SysRouteCompany>lambdaQuery()
                            .eq(SysRouteCompany::getRouteScope, SCOPE_TRANSFER)
                            .in(SysRouteCompany::getCompanyDeptId, List.of(companyId, 0L)))
                    .forEach(item -> granted.add(item.getRouteId()));
        }
        List<SysRouteTransfer> transfers = transferMapper.selectList(Wrappers.<SysRouteTransfer>lambdaQuery()
                        .in(SysRouteTransfer::getRegionCode, regionCodes)
                        .eq(SysRouteTransfer::getStatus, true))
                .stream()
                .filter(item -> companyId == null
                        || Objects.equals(companyId, item.getOwnerCompanyId())
                        || granted.contains(item.getId()))
                .filter(item -> activeDept(depts, item.getApplyDeptId()))
                .toList();
        return new RouteContext(routes, transfers, depts, loadCarriers(transfers));
    }

    private Map<Long, String> loadCarriers(List<SysRouteTransfer> transfers) {
        Set<Long> ids = transfers.stream().map(SysRouteTransfer::getCarrierId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        carrierMapper.selectList(Wrappers.<SysCarrier>lambdaQuery().in(SysCarrier::getId, ids))
                .forEach(item -> names.put(item.getId(), item.getCarrierName()));
        return names;
    }

    private boolean activeDept(Map<Long, SysDept> depts, Long deptId) {
        SysDept dept = deptId == null ? null : depts.get(deptId);
        return dept != null && Boolean.TRUE.equals(dept.getStatus());
    }

    /* ==================== 内部：候选生成 ==================== */

    private List<RouteCandidateVO> candidatesFor(String targetCode, Long originDeptId, RouteContext context) {
        List<RouteCandidateVO> result = new ArrayList<>();
        RegionChain region = chainOf(targetCode);
        if (region == null) {
            return result;
        }

        Map<String, Integer> levelOf = new LinkedHashMap<>();
        levelOf.put(region.target().getCode(), region.target().getLevel());
        if (region.district() != null) {
            levelOf.put(region.district().getCode(), 3);
        }
        if (region.city() != null) {
            levelOf.put(region.city().getCode(), 2);
        }
        if (region.province() != null) {
            levelOf.put(region.province().getCode(), 1);
        }

        Map<Long, List<SysRouteTransfer>> byDept = new HashMap<>();
        Map<Long, Integer> bestLevel = new HashMap<>();
        for (SysRouteTransfer transfer : context.transfers()) {
            Integer level = levelOf.get(transfer.getRegionCode());
            if (level == null) {
                continue;
            }
            int currentBest = bestLevel.getOrDefault(transfer.getApplyDeptId(), 0);
            if (level > currentBest) {
                bestLevel.put(transfer.getApplyDeptId(), level);
                byDept.put(transfer.getApplyDeptId(), new ArrayList<>(List.of(transfer)));
            } else if (level == currentBest) {
                byDept.get(transfer.getApplyDeptId()).add(transfer);
            }
        }

        Long origin = originDeptId;
        if (origin == null || !context.depts().containsKey(origin)) {
            return result;
        }
        Map<Long, List<SysRoute>> adjacency = new HashMap<>();
        context.routes().forEach(route -> adjacency
                .computeIfAbsent(route.getOriginDeptId(), key -> new ArrayList<>()).add(route));

        Set<String> seen = new HashSet<>();
        walk(origin, adjacency, byDept, new ArrayList<>(), new HashSet<>(Set.of(origin)), context,
                region, result, seen);

        result.forEach(item -> item.setRecommended(false));
        result.forEach(item -> item.setNoRoute(false));
        return result;
    }

    /** 目的地编码可能为区县（level=3）或街道/乡镇（level=4），统一解析出完整上级链 */
    private RegionChain chainOf(String code) {
        SysRegion target = regionMapper.selectById(code);
        if (target == null || target.getLevel() == null) {
            return null;
        }
        return switch (target.getLevel()) {
            case 4 -> new RegionChain(target, parentOf(target),
                    parentOf(parentOf(target)), parentOf(parentOf(parentOf(target))));
            case 3 -> new RegionChain(target, target, parentOf(target), parentOf(parentOf(target)));
            case 2 -> new RegionChain(target, null, target, parentOf(target));
            case 1 -> new RegionChain(target, null, null, target);
            default -> null;
        };
    }

    private SysRegion parentOf(SysRegion region) {
        if (region == null || !StringUtils.hasText(region.getParentCode())
                || "0".equals(region.getParentCode())) {
            return null;
        }
        return regionMapper.selectById(region.getParentCode());
    }

    /** 关键字命中网点名：为每个可达网点追加“以网点收尾”的直达候选 */
    private void appendHubCandidates(String keyword, Long originDeptId, RouteContext context,
                                     List<RouteCandidateVO> out) {
        if (originDeptId == null || !context.depts().containsKey(originDeptId)) {
            return;
        }
        List<SysDept> matched = context.depts().values().stream()
                .filter(this::isHubDept)
                .filter(item -> item.getDeptName() != null && item.getDeptName().contains(keyword))
                .filter(item -> !Objects.equals(item.getId(), originDeptId))
                .sorted(Comparator.comparing(SysDept::getId))
                .toList();
        for (SysDept hub : matched) {
            addHubCandidate(originDeptId, hub, context, out);
        }
    }

    /** 保存/切换线路：按目的区县补回该区县下可达网点的直达候选 */
    private void appendHubCandidatesByDistrict(String districtCode, Long originDeptId, RouteContext context,
                                               List<RouteCandidateVO> out) {
        if (originDeptId == null || !context.depts().containsKey(originDeptId)) {
            return;
        }
        List<SysDept> hubs = context.depts().values().stream()
                .filter(this::isHubDept)
                .filter(item -> districtCode.equals(item.getDistrictCode()))
                .filter(item -> !Objects.equals(item.getId(), originDeptId))
                .sorted(Comparator.comparing(SysDept::getId))
                .toList();
        for (SysDept hub : hubs) {
            addHubCandidate(originDeptId, hub, context, out);
        }
    }

    /**
     * 直达候选（以网点收尾）的服务能力配置来源：按「运达网点 + 目的地」匹配外转配置。
     * 查询条件 apply_dept_id=运达网点 + region_code=目标区划 + status 启用 + deleted=0
     * （deleted 由 @TableLogic 自动追加）；同一网点同区划有多条时取 id 最小的一条；
     * 两个条件都命不中返回 null，由调用方按“自提+送货”兜底。
     */
    private SysRouteTransfer findHubTransfer(Long destHubId, String regionCode) {
        if (destHubId == null || !StringUtils.hasText(regionCode)) {
            return null;
        }
        List<SysRouteTransfer> matched = transferMapper.selectList(Wrappers.<SysRouteTransfer>lambdaQuery()
                .eq(SysRouteTransfer::getApplyDeptId, destHubId)
                .eq(SysRouteTransfer::getRegionCode, regionCode)
                .eq(SysRouteTransfer::getStatus, true)
                .orderByAsc(SysRouteTransfer::getId)
                .last("LIMIT 1"));
        return matched.isEmpty() ? null : matched.get(0);
    }

    private RouteCandidateVO addHubCandidate(Long originDeptId, SysDept hub, RouteContext context,
                                             List<RouteCandidateVO> out) {
        List<SysRoute> chain = shortestRouteChain(originDeptId, hub.getId(), context.routes());
        if (chain == null || chain.isEmpty() || hub.getDistrictCode() == null) {
            return null;
        }
        SysRegion district = regionMapper.selectById(hub.getDistrictCode());
        if (district == null || district.getLevel() == null || district.getLevel() != 3) {
            return null;
        }
        SysRegion city = StringUtils.hasText(district.getParentCode())
                ? regionMapper.selectById(district.getParentCode()) : null;
        SysRegion province = city != null && StringUtils.hasText(city.getParentCode())
                ? regionMapper.selectById(city.getParentCode()) : null;

        RouteCandidateVO vo = new RouteCandidateVO();
        List<RouteCandidateVO.Node> nodes = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        List<String> names = new ArrayList<>();
        BigDecimal hours = BigDecimal.ZERO;
        BigDecimal mileage = BigDecimal.ZERO;
        boolean hoursMissing = false;
        boolean mileageMissing = false;
        int seq = 1;
        for (SysRoute route : chain) {
            RouteCandidateVO.Node node = new RouteCandidateVO.Node();
            node.setSeq(seq++);
            node.setRouteScope(SCOPE_ROUTE);
            node.setRouteId(route.getId());
            node.setRouteCode(route.getRouteCode());
            node.setRouteCategory(route.getRouteCategory());
            node.setFromDeptId(route.getOriginDeptId());
            node.setFromDeptName(deptName(context.depts(), route.getOriginDeptId()));
            node.setToDeptId(route.getDestDeptId());
            node.setToDeptName(deptName(context.depts(), route.getDestDeptId()));
            node.setMileage(route.getMileage());
            node.setTransitHours(route.getTransitHours());
            node.setWarehouseArea(route.getWarehouseArea());
            nodes.add(node);
            keys.add(SCOPE_ROUTE + ":" + route.getId());
            if (route.getTransitHours() == null) {
                hoursMissing = true;
            } else {
                hours = hours.add(route.getTransitHours());
            }
            if (route.getMileage() == null) {
                mileageMissing = true;
            } else {
                mileage = mileage.add(route.getMileage());
            }
            if (names.isEmpty()) {
                names.add(deptName(context.depts(), route.getOriginDeptId()));
            }
            names.add(deptName(context.depts(), route.getDestDeptId()));
        }

        // 服务能力与时效/里程均读该网点在该区划的真实外转配置；未配置才用“自提+送货”兜底
        SysRouteTransfer serviceConfig = findHubTransfer(hub.getId(), district.getCode());
        // 直达候选同样按“跨过外转”计：匹配到的外转配置时效/里程计入合计，NULL 按 0
        if (serviceConfig != null) {
            hours = hours.add(nullToZero(serviceConfig.getTransitHours()));
            mileage = mileage.add(nullToZero(serviceConfig.getMileage()));
        }
        boolean pickup = true;
        boolean delivery = true;
        String provideServices = DEFAULT_SERVICES;
        if (serviceConfig != null) {
            pickup = serviceConfig.getPickupEnabled() == null || serviceConfig.getPickupEnabled();
            delivery = serviceConfig.getDeliveryEnabled() == null || serviceConfig.getDeliveryEnabled();
            provideServices = resolveProvideServices(pickup, delivery, serviceConfig.getId());
        }

        vo.setNodes(nodes);
        vo.setRouteKeys(keys);
        vo.setNodeCount(chain.size() + 1);
        vo.setEndType(TYPE_DIRECT);
        vo.setPickupEnabled(pickup);
        vo.setDeliveryEnabled(delivery);
        vo.setProvideServices(provideServices);
        vo.setMatchLevel(3);
        vo.setTotalHours(hoursMissing ? null : hours.setScale(2, java.math.RoundingMode.HALF_UP));
        vo.setTotalMileage(mileageMissing ? null : mileage.setScale(2, java.math.RoundingMode.HALF_UP));
        vo.setChainText(String.join(" → ", names));
        vo.setDistrictCode(district.getCode());
        vo.setDistrictName(district.getName());
        vo.setCityCode(city == null ? null : city.getCode());
        vo.setCityName(city == null ? null : city.getName());
        vo.setProvinceCode(province == null ? null : province.getCode());
        vo.setProvinceName(province == null ? null : province.getName());
        vo.setDestName(joinRegionName(province, city, district));
        // 无外转记录的直达候选：别名取网点区划短名，保证不为空
        vo.setDestAlias(district.getName());
        vo.setDestHubId(hub.getId());
        vo.setDestHubName(hub.getDeptName());
        vo.setNoRoute(false);
        vo.setRecommended(false);
        String key = String.join(",", keys);
        if (out.stream().noneMatch(item -> String.join(",", item.getRouteKeys()).equals(key))) {
            out.add(vo);
        }
        return vo;
    }

    /**
     * 每个区县只取一条“以网点收尾”的最优直达链路：
     * 网点登记区划 = 目的区县，且从开单网点可达；同区县多个网点时取链路最短、id 最小。
     */
    private Map<String, RouteCandidateVO> directHubCandidates(Long originDeptId, RouteContext context) {
        if (originDeptId == null || !context.depts().containsKey(originDeptId)) {
            return Map.of();
        }
        Map<String, SysDept> bestHub = new HashMap<>();
        Map<String, Integer> bestLength = new HashMap<>();
        for (SysDept hub : context.depts().values()) {
            if (!isHubDept(hub) || hub.getDistrictCode() == null
                    || Objects.equals(hub.getId(), originDeptId)) {
                continue;
            }
            List<SysRoute> chain = shortestRouteChain(originDeptId, hub.getId(), context.routes());
            if (chain == null || chain.isEmpty()) {
                continue;
            }
            String districtCode = hub.getDistrictCode();
            SysDept current = bestHub.get(districtCode);
            int length = chain.size();
            if (current == null || length < bestLength.get(districtCode)
                    || (length == bestLength.get(districtCode) && hub.getId() < current.getId())) {
                bestHub.put(districtCode, hub);
                bestLength.put(districtCode, length);
            }
        }
        Map<String, RouteCandidateVO> result = new HashMap<>();
        for (Map.Entry<String, SysDept> entry : bestHub.entrySet()) {
            RouteCandidateVO vo = addHubCandidate(originDeptId, entry.getValue(), context, new ArrayList<>());
            if (vo != null) {
                result.put(entry.getKey(), vo);
            }
        }
        return result;
    }

    /** 广度优先找最短 E1 链路；不可达返回 null */
    private List<SysRoute> shortestRouteChain(Long origin, Long target, List<SysRoute> routes) {
        if (Objects.equals(origin, target)) {
            return null;
        }
        Map<Long, List<SysRoute>> adjacency = new HashMap<>();
        routes.forEach(route -> adjacency
                .computeIfAbsent(route.getOriginDeptId(), key -> new ArrayList<>()).add(route));
        adjacency.values().forEach(list -> list.sort(Comparator.comparing(SysRoute::getId)));

        Map<Long, SysRoute> parent = new HashMap<>();
        Map<Long, Integer> depth = new HashMap<>();
        Set<Long> visited = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        visited.add(origin);
        depth.put(origin, 0);
        queue.add(origin);
        while (!queue.isEmpty()) {
            Long current = queue.poll();
            int currentDepth = depth.getOrDefault(current, 0);
            if (currentDepth >= MAX_E1_EDGES) {
                continue;
            }
            for (SysRoute route : adjacency.getOrDefault(current, List.of())) {
                Long next = route.getDestDeptId();
                if (next == null || !visited.add(next)) {
                    continue;
                }
                parent.put(next, route);
                depth.put(next, currentDepth + 1);
                if (Objects.equals(next, target)) {
                    LinkedList<SysRoute> chain = new LinkedList<>();
                    Long cursor = target;
                    while (!Objects.equals(cursor, origin)) {
                        SysRoute edge = parent.get(cursor);
                        if (edge == null) {
                            return null;
                        }
                        chain.addFirst(edge);
                        cursor = edge.getOriginDeptId();
                    }
                    return chain;
                }
                queue.add(next);
            }
        }
        return null;
    }

    private void walk(Long current, Map<Long, List<SysRoute>> adjacency,
                      Map<Long, List<SysRouteTransfer>> byDept, List<SysRoute> chain, Set<Long> visited,
                      RouteContext context, RegionChain region, List<RouteCandidateVO> out, Set<String> seen) {
        for (SysRouteTransfer transfer : byDept.getOrDefault(current, List.of())) {
            RouteCandidateVO candidate = build(chain, transfer, context, region);
            String key = String.join(",", candidate.getRouteKeys());
            if (seen.add(key)) {
                out.add(candidate);
            }
        }
        if (chain.size() >= MAX_E1_EDGES || out.size() >= MAX_CANDIDATES) {
            return;
        }
        for (SysRoute route : adjacency.getOrDefault(current, List.of())) {
            Long next = route.getDestDeptId();
            if (next == null || !visited.add(next)) {
                continue;
            }
            chain.add(route);
            walk(next, adjacency, byDept, chain, visited, context, region, out, seen);
            chain.remove(chain.size() - 1);
            visited.remove(next);
        }
    }

    private RouteCandidateVO build(List<SysRoute> chain, SysRouteTransfer transfer, RouteContext context,
                                   RegionChain region) {
        RouteCandidateVO vo = new RouteCandidateVO();
        List<RouteCandidateVO.Node> nodes = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        BigDecimal hours = BigDecimal.ZERO;
        BigDecimal mileage = BigDecimal.ZERO;
        boolean hoursMissing = false;
        boolean mileageMissing = false;
        int seq = 1;
        List<String> names = new ArrayList<>();

        for (SysRoute route : chain) {
            RouteCandidateVO.Node node = new RouteCandidateVO.Node();
            node.setSeq(seq++);
            node.setRouteScope(SCOPE_ROUTE);
            node.setRouteId(route.getId());
            node.setRouteCode(route.getRouteCode());
            node.setRouteCategory(route.getRouteCategory());
            node.setFromDeptId(route.getOriginDeptId());
            node.setFromDeptName(deptName(context.depts(), route.getOriginDeptId()));
            node.setToDeptId(route.getDestDeptId());
            node.setToDeptName(deptName(context.depts(), route.getDestDeptId()));
            node.setMileage(route.getMileage());
            node.setTransitHours(route.getTransitHours());
            node.setWarehouseArea(route.getWarehouseArea());
            nodes.add(node);
            keys.add(SCOPE_ROUTE + ":" + route.getId());
            if (route.getTransitHours() == null) {
                hoursMissing = true;
            } else {
                hours = hours.add(route.getTransitHours());
            }
            if (route.getMileage() == null) {
                mileageMissing = true;
            } else {
                mileage = mileage.add(route.getMileage());
            }
            if (names.isEmpty()) {
                names.add(deptName(context.depts(), route.getOriginDeptId()));
            }
            names.add(deptName(context.depts(), route.getDestDeptId()));
        }

        RouteCandidateVO.Node last = new RouteCandidateVO.Node();
        last.setSeq(seq);
        last.setRouteScope(SCOPE_TRANSFER);
        last.setRouteId(transfer.getId());
        last.setRouteCode(transfer.getRouteCode());
        last.setTransferType(transfer.getTransferType());
        last.setFromDeptId(transfer.getApplyDeptId());
        last.setFromDeptName(deptName(context.depts(), transfer.getApplyDeptId()));
        last.setDestRegionCode(transfer.getRegionCode());
        last.setDestRegionName(transfer.getRegionFullName());
        last.setCarrierId(transfer.getCarrierId());
        last.setCarrierName(transfer.getCarrierId() == null ? null
                : context.carrierNames().get(transfer.getCarrierId()));
        last.setMileage(transfer.getMileage());
        last.setTransitHours(transfer.getTransitHours());
        nodes.add(last);
        keys.add(SCOPE_TRANSFER + ":" + transfer.getId());
        if (names.isEmpty()) {
            names.add(deptName(context.depts(), transfer.getApplyDeptId()));
        }
        names.add(regionShortName(transfer, region));

        // 合计 = 短驳段 + 干线段 + 外转段；外转时效/里程未配置(NULL)时按 0 计入
        hours = hours.add(nullToZero(transfer.getTransitHours()));
        mileage = mileage.add(nullToZero(transfer.getMileage()));

        vo.setNodes(nodes);
        vo.setRouteKeys(keys);
        vo.setNodeCount(chain.size() + 2);
        vo.setEndType(transfer.getTransferType());
        boolean pickup = transfer.getPickupEnabled() == null || transfer.getPickupEnabled();
        boolean delivery = transfer.getDeliveryEnabled() == null || transfer.getDeliveryEnabled();
        vo.setPickupEnabled(pickup);
        vo.setDeliveryEnabled(delivery);
        vo.setProvideServices(resolveProvideServices(pickup, delivery, transfer.getId()));
        Integer matchedLevel = matchLevel(transfer, region);
        vo.setMatchLevel(matchedLevel);
        vo.setTotalHours(hoursMissing ? null : hours.setScale(2, java.math.RoundingMode.HALF_UP));
        vo.setTotalMileage(mileageMissing ? null : mileage.setScale(2, java.math.RoundingMode.HALF_UP));
        vo.setChainText(String.join(" → ", names));

        vo.setDistrictCode(region.target().getCode());
        vo.setDistrictName(region.target().getName());
        vo.setCityCode(region.city() == null ? null : region.city().getCode());
        vo.setCityName(region.city() == null ? null : region.city().getName());
        vo.setProvinceCode(region.province() == null ? null : region.province().getCode());
        vo.setProvinceName(region.province() == null ? null : region.province().getName());
        vo.setDestName(regionFullName(region));
        // 选中的是街道但只回退命中到区县路由时，输入框应展示街道名，不能显示上级区县别名
        boolean selectedDeeperThanMatch = region.target().getLevel() != null && matchedLevel != null
                && region.target().getLevel() > matchedLevel;
        vo.setDestAlias(selectedDeeperThanMatch || !StringUtils.hasText(transfer.getAlias())
                ? region.target().getName() : transfer.getAlias());
        SysDept hub = resolveDestHub(region.district() == null
                ? region.target().getCode() : region.district().getCode(), context.depts());
        if (hub == null) {
            // 末段区划本身无归属网点时，再取末段起点/适用机构（若其本身是网点，
            // 如"济南分拨中心 → 广州 → 荔湾区"应取广州网点，而不是链路首节点）
            SysDept applyDept = transfer.getApplyDeptId() == null ? null
                    : context.depts().get(transfer.getApplyDeptId());
            if (isHubDept(applyDept)) {
                hub = applyDept;
            }
        }
        if (hub != null) {
            vo.setDestHubId(hub.getId());
            vo.setDestHubName(hub.getDeptName());
        } else {
            // 末段外转/直达只到区划、无归属网点：运达网点回落为始发网点（链路首节点），
            // 不得取路由中间分拨中心或与始发无关的节点
            RouteCandidateVO.Node originNode = nodes.get(0);
            vo.setDestHubId(originNode.getFromDeptId());
            vo.setDestHubName(originNode.getFromDeptName());
        }
        return vo;
    }

    /** 外转时效/里程未配置时按 0 计入合计，不影响展示与校验 */
    private static BigDecimal nullToZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /** 提供服务唯一来源为 pickup/delivery；均为否属脏数据，记录日志并标记未配置 */
    private String resolveProvideServices(boolean pickup, boolean delivery, Long transferId) {
        if (pickup && delivery) {
            return "自提+送货";
        }
        if (pickup) {
            return "自提";
        }
        if (delivery) {
            return "送货";
        }
        log.warn("外转路由提供服务脏数据：pickup_enabled=0 且 delivery_enabled=0，transferId={}", transferId);
        return "未配置";
    }

    private RouteCandidateVO noRouteItem(String targetCode, RouteContext context) {
        RegionChain region = chainOf(targetCode);
        RouteCandidateVO vo = new RouteCandidateVO();
        vo.setNoRoute(true);
        vo.setRecommended(false);
        vo.setRouteKeys(List.of());
        vo.setNodes(List.of());
        vo.setNodeCount(null);
        if (region != null) {
            vo.setDistrictCode(region.target().getCode());
            vo.setDistrictName(region.target().getName());
            vo.setCityCode(region.city() == null ? null : region.city().getCode());
            vo.setCityName(region.city() == null ? null : region.city().getName());
            vo.setProvinceCode(region.province() == null ? null : region.province().getCode());
            vo.setProvinceName(region.province() == null ? null : region.province().getName());
            String destName = regionFullName(region);
            vo.setDestName(destName);
            vo.setDestAlias(region.target().getName());
            vo.setChainText(destName);
        }
        return vo;
    }

    private String regionShortName(SysRouteTransfer transfer, RegionChain region) {
        String code = transfer.getRegionCode();
        if (StringUtils.hasText(code)) {
            if (region.target() != null && code.equals(region.target().getCode())) {
                return region.target().getName();
            }
            if (region.district() != null && code.equals(region.district().getCode())) {
                return region.district().getName();
            }
            if (region.city() != null && code.equals(region.city().getCode())) {
                return region.city().getName();
            }
            if (region.province() != null && code.equals(region.province().getCode())) {
                return region.province().getName();
            }
        }
        return transfer.getRegionFullName();
    }

    /** 末段外转/直达命中的区划层级：优先取落库的 region_level，历史数据按编码回退 */
    private Integer matchLevel(SysRouteTransfer transfer, RegionChain region) {
        if (transfer.getRegionLevel() != null) {
            return transfer.getRegionLevel();
        }
        String code = transfer.getRegionCode();
        if (!StringUtils.hasText(code)) {
            return 1;
        }
        if (region.target() != null && code.equals(region.target().getCode())) {
            return region.target().getLevel() == null ? 3 : region.target().getLevel();
        }
        if (region.district() != null && code.equals(region.district().getCode())) {
            return 3;
        }
        if (region.city() != null && code.equals(region.city().getCode())) {
            return 2;
        }
        return 1;
    }

    /** 目的地全路径：优先用区划表 full_name，缺失时按省/市/区县/街道逐级拼接 */
    private String regionFullName(RegionChain region) {
        if (StringUtils.hasText(region.target().getFullName())) {
            return region.target().getFullName();
        }
        StringBuilder sb = new StringBuilder();
        if (region.province() != null) {
            sb.append(region.province().getName());
        }
        if (region.city() != null && !region.city().getCode().equals(region.target().getCode())) {
            sb.append(region.city().getName());
        }
        if (region.district() != null && !region.district().getCode().equals(region.target().getCode())) {
            sb.append(region.district().getName());
        }
        sb.append(region.target().getName());
        return sb.toString();
    }

    private String joinRegionName(SysRegion province, SysRegion city, SysRegion district) {
        StringBuilder sb = new StringBuilder();
        if (province != null) {
            sb.append(province.getName());
        }
        if (city != null) {
            sb.append(city.getName());
        }
        if (district != null) {
            sb.append(district.getName());
        }
        return sb.toString();
    }

    private SysDept resolveDestHub(String districtCode, Map<Long, SysDept> depts) {
        return depts.values().stream()
                .filter(this::isHubDept)
                .filter(item -> districtCode.equals(item.getDistrictCode()))
                .min(Comparator.comparing(SysDept::getId))
                .orElse(null);
    }

    private boolean isHubDept(SysDept dept) {
        return dept != null
                && Integer.valueOf(5).equals(dept.getDeptType())
                && Boolean.TRUE.equals(dept.getStatus());
    }

    private String deptName(Map<Long, SysDept> depts, Long deptId) {
        SysDept dept = deptId == null ? null : depts.get(deptId);
        return dept == null ? "" : dept.getDeptName();
    }

    /** 链路是否含干线路由段（routeKeys 中出现 1:<routeId>），纯外转链路只有 2:<transferId> */
    private boolean hasRouteSegment(RouteCandidateVO item) {
        return item.getRouteKeys() != null
                && item.getRouteKeys().stream().anyMatch(key -> key.startsWith(SCOPE_ROUTE + ":"));
    }

    /**
     * 排序规则（依次比较）：
     * 1) 含干线路由段的链路优先于纯外转链路（开单优先走优干线路由）；
     * 2) 同档节点数少优先；
     * 3) 同档同节点数直达优先于外转；
     * 4) 其余沿用原有稳定次序（区域匹配深度、时效、里程、末段 id、目的名称），保证顺序唯一确定。
     */
    private Comparator<RouteCandidateVO> candidateComparator() {
        return Comparator
                .comparing((RouteCandidateVO item) -> Boolean.TRUE.equals(item.getNoRoute()) ? 1 : 0)
                .thenComparing(item -> hasRouteSegment(item) ? 0 : 1)
                .thenComparing(item -> item.getNodeCount() == null ? Integer.MAX_VALUE : item.getNodeCount())
                .thenComparing(item -> item.getEndType() == null || item.getEndType() != TYPE_DIRECT ? 1 : 0)
                .thenComparing(item -> item.getMatchLevel() == null ? 0 : -item.getMatchLevel())
                .thenComparing(item -> item.getTotalHours() == null
                        ? Double.MAX_VALUE : item.getTotalHours().doubleValue())
                .thenComparing(item -> item.getTotalMileage() == null
                        ? Double.MAX_VALUE : item.getTotalMileage().doubleValue())
                .thenComparing(item -> item.getRouteKeys().isEmpty() ? Long.MAX_VALUE
                        : parseTailId(item.getRouteKeys().get(item.getRouteKeys().size() - 1)))
                .thenComparing(item -> item.getDestName() == null ? "" : item.getDestName());
    }

    private long parseTailId(String key) {
        int idx = key.indexOf(':');
        if (idx < 0 || idx == key.length() - 1) {
            return Long.MAX_VALUE;
        }
        try {
            return Long.parseLong(key.substring(idx + 1));
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }

    private record RouteContext(List<SysRoute> routes, List<SysRouteTransfer> transfers,
                                Map<Long, SysDept> depts, Map<Long, String> carrierNames) {
    }

    /** 目的地区划链：target 为实际目的地（可能为街道），district/city/province 为其上级 */
    private record RegionChain(SysRegion target, SysRegion district, SysRegion city, SysRegion province) {
    }
}
