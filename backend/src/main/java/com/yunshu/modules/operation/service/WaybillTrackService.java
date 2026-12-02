package com.yunshu.modules.operation.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.delivery.constant.DeliveryEnums;
import com.yunshu.modules.delivery.entity.BizDispatch;
import com.yunshu.modules.delivery.entity.BizDispatchItem;
import com.yunshu.modules.delivery.mapper.BizDispatchItemMapper;
import com.yunshu.modules.delivery.mapper.BizDispatchMapper;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.operation.vo.WaybillTrackFieldVO;
import com.yunshu.modules.operation.vo.WaybillTrackMetricsVO;
import com.yunshu.modules.operation.vo.WaybillTrackNodeVO;
import com.yunshu.modules.operation.vo.WaybillTrackSegmentVO;
import com.yunshu.modules.operation.vo.WaybillTrackVO;
import com.yunshu.modules.operation.vo.WaybillTrackWaybillVO;
import com.yunshu.modules.pickup.entity.BizPickupRecord;
import com.yunshu.modules.pickup.mapper.BizPickupRecordMapper;
import com.yunshu.modules.system.user.entity.SysUser;
import com.yunshu.modules.system.user.mapper.SysUserMapper;
import com.yunshu.modules.transfer.entity.BizTransferRecord;
import com.yunshu.modules.transfer.mapper.BizTransferRecordMapper;
import com.yunshu.modules.transport.entity.BizTrip;
import com.yunshu.modules.transport.entity.BizTripDest;
import com.yunshu.modules.transport.entity.BizTripWaybill;
import com.yunshu.modules.transport.mapper.BizTripDestMapper;
import com.yunshu.modules.transport.mapper.BizTripMapper;
import com.yunshu.modules.transport.mapper.BizTripWaybillMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 运单跟踪 Tab：读时拼装，不落事件表。
 * 数据源：开单（biz_waybill）、配载（biz_trip_waybill）、车次/发车（biz_trip）、
 * 到站/卸车（biz_trip_dest）、派送（biz_dispatch/item）、外转（biz_transfer_record）、
 * 提货签收（biz_pickup_record）。同名多段节点合并为一条，segments 内按段展开。
 */
@Service
@RequiredArgsConstructor
public class WaybillTrackService {

    private static final String CODE_FILE = "FILE";
    private static final String CODE_LOAD = "LOAD";
    private static final String CODE_DEPART = "DEPART";
    private static final String CODE_ARRIVE = "ARRIVE";
    private static final String CODE_UNLOAD = "UNLOAD";
    private static final String CODE_DISPATCH = "DISPATCH";
    private static final String CODE_TRANSFER = "TRANSFER";
    private static final String CODE_SIGN = "SIGN";

    private static final Map<String, Integer> NODE_PRIORITY = Map.of(
            CODE_FILE, 0, CODE_LOAD, 1, CODE_DEPART, 2, CODE_ARRIVE, 3,
            CODE_UNLOAD, 4, CODE_DISPATCH, 5, CODE_TRANSFER, 6, CODE_SIGN, 7);

    private final BizWaybillMapper waybillMapper;
    private final BizTripWaybillMapper tripWaybillMapper;
    private final BizTripMapper tripMapper;
    private final BizTripDestMapper tripDestMapper;
    private final BizDispatchMapper dispatchMapper;
    private final BizDispatchItemMapper dispatchItemMapper;
    private final BizTransferRecordMapper transferRecordMapper;
    private final BizPickupRecordMapper pickupRecordMapper;
    private final SysUserMapper userMapper;

    public WaybillTrackVO track(Long id) {
        BizWaybill requested = id == null ? null : waybillMapper.selectById(id);
        if (requested == null) {
            throw new BizException(403, "无权访问该运单");
        }
        boolean childView = isChild(requested);
        BizWaybill parent = requested;
        if (childView && requested.getParentId() != null) {
            BizWaybill loadedParent = waybillMapper.selectById(requested.getParentId());
            if (loadedParent != null) {
                parent = loadedParent;
            }
        }

        List<BizWaybill> children = childView ? List.of() : loadChildren(parent);
        List<BizWaybill> units = new ArrayList<>();
        if (childView) {
            units.add(requested);
        } else {
            units.add(parent);
            units.addAll(children);
        }
        List<Long> unitIds = units.stream().map(BizWaybill::getId).toList();

        List<BizTripWaybill> loads = unitIds.isEmpty() ? List.of()
                : tripWaybillMapper.selectList(new QueryWrapper<BizTripWaybill>()
                .in("waybill_id", unitIds)
                .orderByAsc("load_time")
                .orderByAsc("id"));
        Map<Long, List<BizTripWaybill>> loadsByUnit = new LinkedHashMap<>();
        for (BizTripWaybill load : loads) {
            loadsByUnit.computeIfAbsent(load.getWaybillId(), key -> new ArrayList<>()).add(load);
        }
        loadsByUnit.values().forEach(list -> list.sort(
                Comparator.comparing(WaybillTrackService::loadTime, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(BizTripWaybill::getId)));

        Set<Long> tripIds = loads.stream().map(BizTripWaybill::getTripId)
                .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> destIds = loads.stream().map(BizTripWaybill::getTripDestId)
                .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, BizTrip> trips = tripIds.isEmpty() ? Map.of()
                : tripMapper.selectBatchIds(tripIds).stream()
                .collect(Collectors.toMap(BizTrip::getId, Function.identity()));
        Map<Long, BizTripDest> dests = destIds.isEmpty() ? Map.of()
                : tripDestMapper.selectBatchIds(destIds).stream()
                .collect(Collectors.toMap(BizTripDest::getId, Function.identity()));

        List<BizDispatchItem> dispatchItems = unitIds.isEmpty() ? List.of()
                : dispatchItemMapper.selectList(new QueryWrapper<BizDispatchItem>()
                .in("waybill_id", unitIds)
                .orderByAsc("dispatch_id")
                .orderByAsc("id"));
        Set<Long> dispatchIds = dispatchItems.stream().map(BizDispatchItem::getDispatchId)
                .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, BizDispatch> dispatches = dispatchIds.isEmpty() ? Map.of()
                : dispatchMapper.selectBatchIds(dispatchIds).stream()
                .collect(Collectors.toMap(BizDispatch::getId, Function.identity()));

        List<BizTransferRecord> transfers = unitIds.isEmpty() ? List.of()
                : transferRecordMapper.selectList(new QueryWrapper<BizTransferRecord>()
                .in("waybill_id", unitIds)
                .orderByAsc("transfer_time")
                .orderByAsc("id"));

        List<BizPickupRecord> pickups = loadPickups(unitIds);
        Set<Long> pickupWaybillIds = pickupWaybillIds(pickups);

        Map<Long, List<BizDispatchItem>> itemsByUnit = dispatchItems.stream()
                .collect(Collectors.groupingBy(BizDispatchItem::getWaybillId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, BizTransferRecord> transferByUnit = transfers.stream()
                .collect(Collectors.toMap(BizTransferRecord::getWaybillId, Function.identity(), (a, b) -> b, LinkedHashMap::new));
        Map<Long, List<BizPickupRecord>> pickupsByUnit = new LinkedHashMap<>();
        for (BizPickupRecord pickup : pickups) {
            for (Long waybillId : parseIds(pickup.getWaybillIds())) {
                if (unitIds.contains(waybillId)) {
                    pickupsByUnit.computeIfAbsent(waybillId, key -> new ArrayList<>()).add(pickup);
                }
            }
        }

        Set<Long> signedIds = new HashSet<>();
        for (BizDispatchItem item : dispatchItems) {
            if (Integer.valueOf(1).equals(item.getItemStatus()) && item.getSignTime() != null) {
                signedIds.add(item.getWaybillId());
            }
        }
        for (BizTransferRecord transfer : transfers) {
            if (Integer.valueOf(1).equals(transfer.getRecordStatus()) && transfer.getSignTime() != null) {
                signedIds.add(transfer.getWaybillId());
            }
        }
        signedIds.addAll(pickupWaybillIds);
        for (BizWaybill unit : units) {
            if (Integer.valueOf(WaybillEnums.Status.SIGNED.getCode()).equals(unit.getStatus())) {
                signedIds.add(unit.getId());
            }
        }

        Map<Long, String> userNames = resolveUserNames(dispatchItems, dispatches, transfers, pickups);

        WaybillTrackVO vo = new WaybillTrackVO();
        vo.setParentId(parent.getId());
        vo.setParentNo(parent.getWaybillNo());
        vo.setCurrentWaybillId(requested.getId());
        vo.setMetrics(buildMetrics(parent, units, childView, loadsByUnit, signedIds));

        LocalDateTime lastUpdate = null;
        for (BizWaybill unit : units) {
            WaybillTrackWaybillVO waybillVO = buildWaybill(unit, parent, childView, children, loadsByUnit,
                    trips, dests, dispatches, itemsByUnit, transferByUnit, pickupsByUnit, userNames);
            if (waybillVO.getLastUpdateTime() != null
                    && (lastUpdate == null || waybillVO.getLastUpdateTime().isAfter(lastUpdate))) {
                lastUpdate = waybillVO.getLastUpdateTime();
            }
            vo.getWaybills().add(waybillVO);
        }
        vo.setLastUpdateTime(lastUpdate);
        vo.setDefaultWaybillId(chooseDefault(vo.getWaybills(), requested, childView));
        return vo;
    }

    private List<BizWaybill> loadChildren(BizWaybill parent) {
        return waybillMapper.selectList(new QueryWrapper<BizWaybill>()
                .eq("parent_id", parent.getId())
                // 子单号回收复用，作废墓碑行不计入跟踪
                .ne("status", 900)
                .orderByAsc("child_seq")
                .orderByAsc("id"));
    }

    private WaybillTrackMetricsVO buildMetrics(BizWaybill parent, List<BizWaybill> units, boolean childView,
                                               Map<Long, List<BizTripWaybill>> loadsByUnit, Set<Long> signedIds) {
        BizWaybill base = childView ? units.get(0) : parent;
        int totalQuantity = nvl(base.getQuantity());
        BigDecimal totalWeight = nvl(base.getWeight());
        BigDecimal totalVolume = nvl(base.getVolume());

        int loadedQuantity = 0;
        BigDecimal loadedWeight = BigDecimal.ZERO;
        BigDecimal loadedVolume = BigDecimal.ZERO;
        if (childView) {
            boolean loaded = !loadsByUnit.getOrDefault(base.getId(), List.of()).isEmpty();
            if (loaded) {
                loadedQuantity = totalQuantity;
                loadedWeight = totalWeight;
                loadedVolume = totalVolume;
            }
        } else if (units.size() > 1) {
            // 母单拆单后剩余件留在始发网点，已配载按子单去重汇总，不重复计多段
            for (int i = 1; i < units.size(); i++) {
                BizWaybill child = units.get(i);
                loadedQuantity += nvl(child.getQuantity());
                loadedWeight = loadedWeight.add(nvl(child.getWeight()));
                loadedVolume = loadedVolume.add(nvl(child.getVolume()));
            }
        } else {
            boolean loaded = !loadsByUnit.getOrDefault(parent.getId(), List.of()).isEmpty();
            if (loaded) {
                loadedQuantity = totalQuantity;
                loadedWeight = totalWeight;
                loadedVolume = totalVolume;
            }
        }

        int signedQuantity = 0;
        BigDecimal signedWeight = BigDecimal.ZERO;
        BigDecimal signedVolume = BigDecimal.ZERO;
        for (BizWaybill unit : units) {
            if (signedIds.contains(unit.getId())) {
                signedQuantity += nvl(unit.getQuantity());
                signedWeight = signedWeight.add(nvl(unit.getWeight()));
                signedVolume = signedVolume.add(nvl(unit.getVolume()));
            }
        }

        WaybillTrackMetricsVO metrics = new WaybillTrackMetricsVO();
        metrics.setTotalQuantity(totalQuantity);
        metrics.setTotalWeight(totalWeight);
        metrics.setTotalVolume(totalVolume);
        metrics.setLoadedQuantity(loadedQuantity);
        metrics.setLoadedWeight(loadedWeight);
        metrics.setLoadedVolume(loadedVolume);
        metrics.setUnallocatedQuantity(Math.max(0, totalQuantity - loadedQuantity));
        metrics.setUnallocatedWeight(positive(totalWeight.subtract(loadedWeight)));
        metrics.setUnallocatedVolume(positive(totalVolume.subtract(loadedVolume)));
        metrics.setSignedQuantity(signedQuantity);
        metrics.setSignedWeight(signedWeight);
        metrics.setSignedVolume(signedVolume);
        metrics.setUndeliveredQuantity(Math.max(0, totalQuantity - signedQuantity));
        metrics.setUndeliveredWeight(positive(totalWeight.subtract(signedWeight)));
        metrics.setUndeliveredVolume(positive(totalVolume.subtract(signedVolume)));
        return metrics;
    }

    private WaybillTrackWaybillVO buildWaybill(BizWaybill unit, BizWaybill parent, boolean childView,
                                               List<BizWaybill> children,
                                               Map<Long, List<BizTripWaybill>> loadsByUnit,
                                               Map<Long, BizTrip> trips, Map<Long, BizTripDest> dests,
                                               Map<Long, BizDispatch> dispatches,
                                               Map<Long, List<BizDispatchItem>> itemsByUnit,
                                               Map<Long, BizTransferRecord> transferByUnit,
                                               Map<Long, List<BizPickupRecord>> pickupsByUnit,
                                               Map<Long, String> userNames) {
        WaybillTrackWaybillVO vo = new WaybillTrackWaybillVO();
        vo.setId(unit.getId());
        vo.setWaybillNo(unit.getWaybillNo());
        vo.setParentNo(unit.getParentNo());
        vo.setIsChild(unit.getIsChild());
        vo.setChildSeq(unit.getChildSeq());
        vo.setTag(isChild(unit) ? "子单" : "母单");
        vo.setQuantity(nvl(unit.getQuantity()));
        vo.setWeight(nvl(unit.getWeight()));
        vo.setVolume(nvl(unit.getVolume()));
        vo.setStatus(displayStatus(unit, parent, childView, children));
        vo.setStatusText(WaybillEnums.Status.labelOf(vo.getStatus()));
        vo.setCurrentHubName(unit.getCurrentHubName());
        vo.setLoadStatus(unit.getLoadStatus());
        vo.setDeliveryMethod(unit.getDeliveryMethod());

        List<BizTripWaybill> legs = loadsByUnit.getOrDefault(unit.getId(), List.of());
        vo.setLegCount(legs.size());
        boolean signed = Integer.valueOf(WaybillEnums.Status.SIGNED.getCode()).equals(unit.getStatus())
                || (itemsByUnit.getOrDefault(unit.getId(), List.of()).stream().anyMatch(this::isSignedItem))
                || isSignedTransfer(transferByUnit.get(unit.getId()))
                || !pickupsByUnit.getOrDefault(unit.getId(), List.of()).isEmpty();
        vo.setSignedQuantity(signed ? nvl(unit.getQuantity()) : 0);

        vo.setNodes(buildNodes(unit, parent, legs, trips, dests, dispatches,
                itemsByUnit.getOrDefault(unit.getId(), List.of()),
                transferByUnit.get(unit.getId()),
                pickupsByUnit.getOrDefault(unit.getId(), List.of()),
                userNames));
        vo.setLastUpdateTime(vo.getNodes().stream()
                .map(WaybillTrackNodeVO::getTime)
                .filter(Objects::nonNull)
                .max(LocalDateTime::compareTo)
                .orElse(null));
        return vo;
    }

    private List<WaybillTrackNodeVO> buildNodes(BizWaybill unit, BizWaybill parent,
                                                List<BizTripWaybill> legs,
                                                Map<Long, BizTrip> trips, Map<Long, BizTripDest> dests,
                                                Map<Long, BizDispatch> dispatches,
                                                List<BizDispatchItem> items,
                                                BizTransferRecord transfer,
                                                List<BizPickupRecord> pickups,
                                                Map<Long, String> userNames) {
        List<WaybillTrackNodeVO> nodes = new ArrayList<>();
        nodes.add(fileNode(unit, parent));

        List<WaybillTrackSegmentVO> loadSegments = new ArrayList<>();
        List<WaybillTrackSegmentVO> departSegments = new ArrayList<>();
        List<WaybillTrackSegmentVO> arriveSegments = new ArrayList<>();
        List<WaybillTrackSegmentVO> unloadSegments = new ArrayList<>();
        for (int i = 0; i < legs.size(); i++) {
            BizTripWaybill leg = legs.get(i);
            int legNo = i + 1;
            BizTrip trip = trips.get(leg.getTripId());
            BizTripDest dest = dests.get(leg.getTripDestId());
            LocalDateTime loadTime = loadTime(leg);
            if (loadTime != null) {
                loadSegments.add(segment(legNo, loadTime, leg.getLoadByName(), loadFields(leg, trip, dest), null));
            }
            if (trip != null && trip.getDepartTime() != null) {
                departSegments.add(segment(legNo, trip.getDepartTime(), trip.getDepartByName(),
                        departFields(leg, trip, dest), null));
            }
            if (dest != null && dest.getArriveTime() != null) {
                arriveSegments.add(segment(legNo, dest.getArriveTime(), dest.getArriveByName(),
                        arriveFields(leg, trip, dest), null));
            }
            if (dest != null && dest.getUnloadTime() != null) {
                unloadSegments.add(segment(legNo, dest.getUnloadTime(), dest.getUnloadByName(),
                        unloadFields(leg, trip, dest), null));
            }
        }
        addNode(nodes, CODE_LOAD, "装车配载", loadSegments);
        addNode(nodes, CODE_DEPART, "网点发车", departSegments);
        addNode(nodes, CODE_ARRIVE, "车辆到站", arriveSegments);
        addNode(nodes, CODE_UNLOAD, "车辆卸车", unloadSegments);

        for (BizDispatchItem item : items) {
            BizDispatch dispatch = dispatches.get(item.getDispatchId());
            if (dispatch == null) {
                continue;
            }
            LocalDateTime time = dispatch.getDispatchTime() != null
                    ? dispatch.getDispatchTime() : dispatch.getCreateTime();
            if (time == null) {
                continue;
            }
            String operator = firstText(userNames.get(dispatch.getCreateBy()),
                    userNames.get(item.getUpdateBy()));
            boolean voided = Integer.valueOf(DeliveryEnums.ItemStatus.CANCELLED.getCode()).equals(item.getItemStatus())
                    || Integer.valueOf(DeliveryEnums.TaskStatus.CANCELLED.getCode()).equals(dispatch.getTaskStatus());
            List<WaybillTrackFieldVO> fields = List.of(
                    field("车牌", dispatch.getVehicleNo(), true),
                    field("司机", dispatch.getDriverName(), false),
                    field("送货类型", DeliveryEnums.DeliveryType.labelOf(dispatch.getDeliveryType()), false),
                    field("收货人", joinText(item.getReceiverName(), item.getReceiverPhone()), false),
                    field("派送件数", nvl(item.getQuantity()) + " 件", false));
            String remark = StringUtils.hasText(item.getDeliveryRemark())
                    ? item.getDeliveryRemark() : dispatch.getRemark();
            nodes.add(singleNode(CODE_DISPATCH, "网点派送", time, operator, fields, null,
                    voided, voided ? firstText(dispatch.getRemark(), "派送任务已取消") : null));
        }

        if (transfer != null && transfer.getTransferTime() != null) {
            boolean voided = Integer.valueOf(9).equals(transfer.getRecordStatus());
            List<WaybillTrackFieldVO> fields = List.of(
                    field("承运商", transfer.getCarrierName(), false),
                    field("外转单号", transfer.getTransferNo(), true),
                    field("收货人", joinText(transfer.getReceiverName(), transfer.getReceiverPhone()), false),
                    field("外转件数", nvl(transfer.getQuantity()) + " 件", false));
            nodes.add(singleNode(CODE_TRANSFER, "站点转出", transfer.getTransferTime(),
                    userNames.get(transfer.getCreateBy()), fields, transfer.getTransferRemark(),
                    voided, voided ? "外转已取消" : null));
        }

        for (BizDispatchItem item : items) {
            if (!isSignedItem(item)) {
                continue;
            }
            List<WaybillTrackFieldVO> fields = List.of(
                    field("签收人", firstText(item.getSignName(), item.getReceiverName()), false),
                    field("签收件数", nvl(item.getQuantity()) + " 件", false),
                    field("签收备注", item.getSignRemark(), false));
            nodes.add(singleNode(CODE_SIGN, "客户签收", item.getSignTime(),
                    userNames.get(item.getUpdateBy()), fields, null, false, null));
        }
        if (isSignedTransfer(transfer)) {
            List<WaybillTrackFieldVO> fields = List.of(
                    field("签收人", firstText(transfer.getSignName(), transfer.getReceiverName()), false),
                    field("签收件数", nvl(transfer.getQuantity()) + " 件", false),
                    field("签收备注", transfer.getSignRemark(), false));
            nodes.add(singleNode(CODE_SIGN, "客户签收", transfer.getSignTime(),
                    userNames.get(transfer.getUpdateBy()), fields, null, false, null));
        }
        // 提货记录无状态列：仅当前仍为已签收时展示签收节点，取消签收审批通过后不再展示
        boolean pickupSigned = Integer.valueOf(WaybillEnums.Status.SIGNED.getCode()).equals(unit.getStatus());
        for (BizPickupRecord pickup : pickups) {
            if (!pickupSigned || pickup.getPickupTime() == null) {
                continue;
            }
            List<WaybillTrackFieldVO> fields = List.of(
                    field("签收方式", "客户自提", false),
                    field("提货人", pickup.getPickupName(), false),
                    field("提货备注", pickup.getPickupRemark(), false));
            nodes.add(singleNode(CODE_SIGN, "客户签收", pickup.getPickupTime(),
                    pickup.getOperatorName(), fields, null, false, null));
        }

        nodes.sort(Comparator
                .comparing(WaybillTrackNodeVO::getTime, Comparator.nullsLast(Comparator.<LocalDateTime>naturalOrder()))
                .thenComparing(node -> NODE_PRIORITY.getOrDefault(node.getCode(), 0))
                .reversed());
        return nodes;
    }

    private WaybillTrackNodeVO fileNode(BizWaybill unit, BizWaybill parent) {
        BizWaybill source = isChild(unit) ? parent : unit;
        LocalDateTime time = source.getCreateTime() != null ? source.getCreateTime() : unit.getCreateTime();
        String operator = firstText(source.getCreateByName(), unit.getCreateByName());
        String deptName = firstText(source.getDeptName(), unit.getDeptName());
        List<WaybillTrackFieldVO> fields = List.of(
                field("开单网点", deptName, false),
                field("开单员", operator, false),
                field("件数", nvl(unit.getQuantity()) + " 件", false),
                field("重量", num(unit.getWeight()) + " kg", false),
                field("体积", num(unit.getVolume()) + " m³", false));
        WaybillTrackSegmentVO segment = segment(null, time, operator, fields,
                isChild(unit) ? "开单即揽收；子单继承母单开单时间" : "开单即揽收");
        return singleNode(CODE_FILE, "开单揽收", time, operator, fields, segment.getRemark(), false, null);
    }

    private List<WaybillTrackFieldVO> loadFields(BizTripWaybill leg, BizTrip trip, BizTripDest dest) {
        return List.of(
                field("车次", trip == null ? null : trip.getTripNo(), true),
                field("子车次", leg.getSubTripNo(), true),
                field("车牌", trip == null ? null : trip.getPlateNo(), true),
                field("司机", trip == null ? null : trip.getDriverName(), false),
                field("线路", routeName(trip, dest, leg), false),
                field("配载件数", nvl(leg.getQuantity()) + " 件", false),
                field("重量", num(leg.getWeight()) + " kg", false),
                field("体积", num(leg.getVolume()) + " m³", false));
    }

    private List<WaybillTrackFieldVO> departFields(BizTripWaybill leg, BizTrip trip, BizTripDest dest) {
        return List.of(
                field("车次", trip.getTripNo(), true),
                field("车牌", trip.getPlateNo(), true),
                field("司机", trip.getDriverName(), false),
                field("线路", routeName(trip, dest, leg), false),
                field("发车件数", nvl(leg.getQuantity()) + " 件", false));
    }

    private List<WaybillTrackFieldVO> arriveFields(BizTripWaybill leg, BizTrip trip, BizTripDest dest) {
        return List.of(
                field("车次", trip == null ? null : trip.getTripNo(), true),
                field("子车次", leg.getSubTripNo(), true),
                field("到站网点", dest.getDestDeptName(), false),
                field("到站件数", nvl(leg.getQuantity()) + " 件", false));
    }

    private List<WaybillTrackFieldVO> unloadFields(BizTripWaybill leg, BizTrip trip, BizTripDest dest) {
        return List.of(
                field("车次", trip == null ? null : trip.getTripNo(), true),
                field("子车次", leg.getSubTripNo(), true),
                field("卸车网点", dest.getDestDeptName(), false),
                field("卸车件数", nvl(leg.getQuantity()) + " 件", false),
                field("重量", num(leg.getWeight()) + " kg", false),
                field("体积", num(leg.getVolume()) + " m³", false));
    }

    private String routeName(BizTrip trip, BizTripDest dest, BizTripWaybill leg) {
        String origin = trip == null ? null : trip.getOriginDeptName();
        String target = dest == null ? null : dest.getDestDeptName();
        if (!StringUtils.hasText(target) && leg != null) {
            target = leg.getDestHubName();
        }
        if (!StringUtils.hasText(origin) && !StringUtils.hasText(target)) {
            return null;
        }
        return firstText(origin, "—") + " → " + firstText(target, "—");
    }

    private void addNode(List<WaybillTrackNodeVO> nodes, String code, String name,
                         List<WaybillTrackSegmentVO> segments) {
        if (segments.isEmpty()) {
            return;
        }
        segments.sort(Comparator.comparing(WaybillTrackSegmentVO::getTime));
        WaybillTrackSegmentVO latest = segments.get(segments.size() - 1);
        WaybillTrackNodeVO node = new WaybillTrackNodeVO();
        node.setCode(code);
        node.setName(name);
        node.setTime(latest.getTime());
        node.setOperatorName(latest.getOperatorName());
        node.setVoided(Boolean.FALSE);
        node.setSegments(segments);
        nodes.add(node);
    }

    private WaybillTrackNodeVO singleNode(String code, String name, LocalDateTime time, String operator,
                                          List<WaybillTrackFieldVO> fields, String remark,
                                          boolean voided, String voidReason) {
        WaybillTrackSegmentVO segment = segment(null, time, operator, fields, remark);
        WaybillTrackNodeVO node = new WaybillTrackNodeVO();
        node.setCode(code);
        node.setName(name);
        node.setTime(time);
        node.setOperatorName(operator);
        node.setVoided(voided);
        node.setVoidReason(voidReason);
        node.setSegments(List.of(segment));
        return node;
    }

    private WaybillTrackSegmentVO segment(Integer leg, LocalDateTime time, String operator,
                                          List<WaybillTrackFieldVO> fields, String remark) {
        WaybillTrackSegmentVO segment = new WaybillTrackSegmentVO();
        segment.setLeg(leg);
        segment.setTime(time);
        segment.setOperatorName(operator);
        segment.setFields(fields);
        segment.setRemark(remark);
        return segment;
    }

    private WaybillTrackFieldVO field(String label, String value, boolean mono) {
        return new WaybillTrackFieldVO(label, StringUtils.hasText(value) ? value : "—", mono);
    }

    private Integer displayStatus(BizWaybill unit, BizWaybill parent, boolean childView, List<BizWaybill> children) {
        if (WaybillEnums.Status.isVoided(parent.getStatus())) {
            return WaybillEnums.Status.VOIDED.getCode();
        }
        if (!childView && !isChild(unit) && !children.isEmpty()) {
            // 母单展示子单中最落后的进度；全部作废/未知时保持母单自身状态
            Integer minRank = null;
            for (BizWaybill child : children) {
                Integer rank = WaybillEnums.Status.rankOf(child.getStatus());
                if (rank != null && (minRank == null || rank < minRank)) {
                    minRank = rank;
                }
            }
            Integer aggregated = WaybillEnums.Status.statusOfRank(minRank);
            if (aggregated != null) {
                return aggregated;
            }
        }
        return unit.getStatus();
    }

    private Long chooseDefault(List<WaybillTrackWaybillVO> waybills, BizWaybill requested, boolean childView) {
        if (childView) {
            return requested.getId();
        }
        for (WaybillTrackWaybillVO waybill : waybills) {
            if (Integer.valueOf(1).equals(waybill.getIsChild())
                    && waybill.getNodes().stream().anyMatch(node -> !CODE_FILE.equals(node.getCode()))) {
                return waybill.getId();
            }
        }
        for (WaybillTrackWaybillVO waybill : waybills) {
            if (Integer.valueOf(1).equals(waybill.getIsChild())) {
                return waybill.getId();
            }
        }
        return requested.getId();
    }

    private List<BizPickupRecord> loadPickups(List<Long> unitIds) {
        if (unitIds.isEmpty()) {
            return List.of();
        }
        QueryWrapper<BizPickupRecord> wrapper = new QueryWrapper<>();
        wrapper.and(inner -> {
            for (Long unitId : unitIds) {
                inner.or().apply("FIND_IN_SET({0}, waybill_ids)", unitId);
            }
        });
        wrapper.orderByDesc("pickup_time").orderByDesc("id");
        return pickupRecordMapper.selectList(wrapper);
    }

    private Set<Long> pickupWaybillIds(List<BizPickupRecord> pickups) {
        Set<Long> ids = new HashSet<>();
        for (BizPickupRecord pickup : pickups) {
            ids.addAll(parseIds(pickup.getWaybillIds()));
        }
        return ids;
    }

    private Set<Long> parseIds(String csv) {
        Set<Long> ids = new HashSet<>();
        if (!StringUtils.hasText(csv)) {
            return ids;
        }
        for (String part : csv.split(",")) {
            try {
                if (StringUtils.hasText(part)) {
                    ids.add(Long.valueOf(part.trim()));
                }
            } catch (NumberFormatException ignored) {
                // 历史脏数据跳过，不阻断整条轨迹
            }
        }
        return ids;
    }

    private Map<Long, String> resolveUserNames(List<BizDispatchItem> items,
                                               Map<Long, BizDispatch> dispatches,
                                               List<BizTransferRecord> transfers,
                                               List<BizPickupRecord> pickups) {
        Set<Long> userIds = new HashSet<>();
        for (BizDispatchItem item : items) {
            if (item.getUpdateBy() != null) {
                userIds.add(item.getUpdateBy());
            }
        }
        for (BizDispatch dispatch : dispatches.values()) {
            if (dispatch.getCreateBy() != null) {
                userIds.add(dispatch.getCreateBy());
            }
        }
        for (BizTransferRecord transfer : transfers) {
            if (transfer.getCreateBy() != null) {
                userIds.add(transfer.getCreateBy());
            }
            if (transfer.getUpdateBy() != null) {
                userIds.add(transfer.getUpdateBy());
            }
        }
        for (BizPickupRecord pickup : pickups) {
            if (pickup.getOperatorId() != null) {
                userIds.add(pickup.getOperatorId());
            }
        }
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        for (SysUser user : userMapper.selectBatchIds(userIds)) {
            if (StringUtils.hasText(user.getRealName())) {
                names.put(user.getId(), user.getRealName());
            }
        }
        return names;
    }

    private boolean isSignedItem(BizDispatchItem item) {
        return Integer.valueOf(DeliveryEnums.ItemStatus.SIGNED.getCode()).equals(item.getItemStatus())
                && item.getSignTime() != null;
    }

    private boolean isSignedTransfer(BizTransferRecord transfer) {
        return transfer != null
                && Integer.valueOf(1).equals(transfer.getRecordStatus())
                && transfer.getSignTime() != null;
    }

    private static boolean isChild(BizWaybill waybill) {
        return waybill != null && Integer.valueOf(1).equals(waybill.getIsChild());
    }

    private static LocalDateTime loadTime(BizTripWaybill leg) {
        return leg.getLoadTime() != null ? leg.getLoadTime() : leg.getCreateTime();
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }

    private static BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal positive(BigDecimal value) {
        return value.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : value;
    }

    private static String num(BigDecimal value) {
        return value == null ? "—" : value.stripTrailingZeros().toPlainString();
    }

    private static String firstText(String first, String fallback) {
        return StringUtils.hasText(first) ? first : (StringUtils.hasText(fallback) ? fallback : null);
    }

    private static String joinText(String first, String second) {
        if (StringUtils.hasText(first) && StringUtils.hasText(second)) {
            return first + " " + second;
        }
        return StringUtils.hasText(first) ? first : second;
    }
}
