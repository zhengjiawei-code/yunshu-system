package com.yunshu.modules.delivery.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.delivery.constant.DeliveryEnums;
import com.yunshu.modules.delivery.dto.DispatchFinalUnitDTO;
import com.yunshu.modules.delivery.dto.DispatchItemRequest;
import com.yunshu.modules.delivery.dto.DispatchRemoveRequest;
import com.yunshu.modules.delivery.dto.DispatchSaveRequest;
import com.yunshu.modules.delivery.dto.DispatchSignRequest;
import com.yunshu.modules.delivery.entity.BizDispatch;
import com.yunshu.modules.delivery.entity.BizDispatchItem;
import com.yunshu.modules.delivery.mapper.BizDispatchItemMapper;
import com.yunshu.modules.delivery.mapper.BizDispatchMapper;
import com.yunshu.modules.delivery.mapper.DispatchFeeMapper;
import com.yunshu.modules.delivery.vo.DispatchDetailVO;
import com.yunshu.modules.delivery.vo.DispatchItemVO;
import com.yunshu.modules.delivery.vo.DispatchSaveVO;
import com.yunshu.modules.delivery.vo.DispatchSignVO;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.entity.BizWaybillLog;
import com.yunshu.modules.operation.mapper.BizWaybillLogMapper;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.system.user.entity.SysUser;
import com.yunshu.modules.system.user.mapper.SysUserMapper;
import com.yunshu.modules.transport.entity.SysVehicle;
import com.yunshu.modules.transport.mapper.SysVehicleMapper;
import com.yunshu.modules.transport.service.FeeLedgerService;
import com.yunshu.modules.transport.service.TripFeeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 货物派送写操作：新建、修改、取消（逐票移出）、签收。
 * <p>
 * 口径：
 * 1. 新建仅允许「送货方式=1 且 状态=110 到站待送 且 派送状态=待派送」的运单；
 * 2. 修改不可增减运单，已签收明细只允许原值回传；
 * 3. 取消派送 = 把勾选运单移出任务，运单回待派送，送货登记字段清零；
 * 4. 签收要求同一任务、同一收货人，运单状态 110 → 130，派送状态 → 派送完成；
 * 5. 派送费/派送其他费不落运单金额列，统一写 biz_waybill_fee（FEE0022 / FEE0026），
 *    按「运单 + 科目」更新，不新增重复行；取消派送或金额归零时假删（deleted=1）保留审计。
 */
@Service
@RequiredArgsConstructor
public class DispatchService {

    private static final int DELIVERY = WaybillEnums.DeliveryMethod.DELIVERY.getCode();

    private static final int DIRECT = WaybillEnums.RouteEndType.DIRECT.getCode();

    private static final int WAIT_DELIVERY = WaybillEnums.Status.ARRIVED_WAIT_DELIVERY.getCode();

    private static final int SIGNED = WaybillEnums.Status.SIGNED.getCode();

    private static final int ITEM_SHIPPING = DeliveryEnums.ItemStatus.SHIPPING.getCode();

    private static final int ITEM_SIGNED = DeliveryEnums.ItemStatus.SIGNED.getCode();

    private static final int ITEM_CANCELLED = DeliveryEnums.ItemStatus.CANCELLED.getCode();

    private static final int TASK_SHIPPING = DeliveryEnums.TaskStatus.SHIPPING.getCode();

    private static final int TASK_FINISHED = DeliveryEnums.TaskStatus.FINISHED.getCode();

    private static final int TASK_CANCELLED = DeliveryEnums.TaskStatus.CANCELLED.getCode();

    private static final int DISPATCH_WAITING = DeliveryEnums.DispatchStatus.WAITING.getCode();

    private static final int DISPATCH_SHIPPING = DeliveryEnums.DispatchStatus.SHIPPING.getCode();

    private static final int DISPATCH_FINISHED = DeliveryEnums.DispatchStatus.FINISHED.getCode();

    private final BizDispatchMapper dispatchMapper;

    private final BizDispatchItemMapper itemMapper;

    private final BizWaybillMapper waybillMapper;

    private final BizWaybillLogMapper logMapper;

    private final SysUserMapper userMapper;

    private final SysVehicleMapper vehicleMapper;

    private final DispatchFeeMapper dispatchFeeMapper;

    private final FeeLedgerService feeLedger;

    private final TripFeeService tripFeeService;

    private final ObjectMapper objectMapper;

    // ============================================================
    // 新建派送
    // ============================================================
    @Transactional(rollbackFor = Exception.class)
    public DispatchSaveVO create(DispatchSaveRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);

        Integer deliveryType = request.getDeliveryType();
        if (!DeliveryEnums.DeliveryType.isValid(deliveryType)) {
            throw new BizException("送货类型不合法（仅支持 专车配送 / 拼车配送）");
        }
        String vehicleType = trimToNull(request.getDeliveryVehicleType());
        if (vehicleType == null) {
            throw new BizException("请填写送货车型");
        }
        List<DispatchItemRequest> items = request.getItems();
        if (items == null || items.isEmpty()) {
            throw new BizException("请至少选择一个运单");
        }

        List<Long> ids = distinctIds(items.stream().map(DispatchItemRequest::getWaybillId).toList());
        Map<Long, BizWaybill> waybillMap = loadWaybills(ids);

        for (BizWaybill waybill : waybillMap.values()) {
            if (!Objects.equals(waybill.getDeliveryMethod(), DELIVERY)) {
                throw new BizException("运单 " + waybill.getWaybillNo() + " 非送货方式，不能派送");
            }
            if (!Objects.equals(waybill.getRouteEndType(), DIRECT)) {
                throw new BizException("运单 " + waybill.getWaybillNo() + " 非直达路由，不能派送");
            }
            if (!Objects.equals(waybill.getStatus(), WAIT_DELIVERY)) {
                throw new BizException("运单 " + waybill.getWaybillNo() + " 当前状态不允许新建派送（需为到站待送）");
            }
            int dispatchStatus = waybill.getDispatchStatus() == null ? DISPATCH_WAITING : waybill.getDispatchStatus();
            if (dispatchStatus != DISPATCH_WAITING) {
                throw new BizException("运单 " + waybill.getWaybillNo() + " 已在派送任务中，请勿重复派送");
            }
        }
        ensureNotOccupied(ids, waybillMap);

        Map<Long, DispatchItemRequest> itemMap = new HashMap<>();
        for (DispatchItemRequest item : items) {
            if (item.getWaybillId() == null || item.getDispatchFee() == null) {
                throw new BizException("派送费不能为空");
            }
            if (item.getDispatchFee().compareTo(BigDecimal.ZERO) < 0
                    || nvl(item.getDispatchOtherFee()).compareTo(BigDecimal.ZERO) < 0) {
                throw new BizException("派送费/派送其他费不能为负数");
            }
            itemMap.put(item.getWaybillId(), item);
        }
        LocalDateTime now = LocalDateTime.now();
        BizDispatch dispatch = new BizDispatch();
        dispatch.setDeliveryType(deliveryType);
        dispatch.setDeliveryVehicleType(vehicleType);
        dispatch.setVehicleNo(trimToNull(request.getVehicleNo()));
        dispatch.setVehicleId(request.getVehicleId());
        validateVehicle(request.getVehicleId());
        dispatch.setDriverName(trimToNull(request.getDriverName()));
        dispatch.setDriverPhone(trimToNull(request.getDriverPhone()));
        dispatch.setTaskStatus(TASK_SHIPPING);
        dispatch.setWaybillCount(ids.size());
        dispatch.setTotalDispatchFee(sumRequestFee(items, false));
        dispatch.setTotalDispatchOtherFee(sumRequestFee(items, true));
        dispatch.setDispatchTime(now);
        dispatchMapper.insert(dispatch);

        for (Long waybillId : ids) {
            BizWaybill waybill = waybillMap.get(waybillId);
            DispatchItemRequest item = itemMap.get(waybillId);
            String remark = normalizeRemark(item.getDeliveryRemark());

            BizDispatchItem row = new BizDispatchItem();
            row.setDispatchId(dispatch.getId());
            row.setWaybillId(waybill.getId());
            row.setWaybillNo(waybill.getWaybillNo());
            row.setDispatchFee(item.getDispatchFee());
            row.setDispatchOtherFee(nvl(item.getDispatchOtherFee()));
            row.setDeliveryRemark(remark);
            row.setReceiverName(waybill.getReceiverName());
            row.setReceiverPhone(waybill.getReceiverPhone());
            row.setReceiverAddress(waybill.getReceiverAddress());
            row.setQuantity(waybill.getQuantity());
            row.setWeight(waybill.getWeight());
            row.setVolume(waybill.getVolume());
            row.setItemStatus(ITEM_SHIPPING);
            itemMapper.insert(row);

            int rows = waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                    .eq("id", waybill.getId())
                    .eq("status", WAIT_DELIVERY)
                    .eq("dispatch_status", DISPATCH_WAITING)
                    .set("dispatch_status", DISPATCH_SHIPPING)
                    .set("delivery_type", deliveryType)
                    .set("delivery_vehicle_type", vehicleType)
                    .set("delivery_remark", remark)
                    .set("update_by", userId));
            if (rows == 0) {
                throw new BizException(409, "运单状态已变化，请刷新后重试");
            }
            feeLedger.replaceDispatchFacts(waybill, item.getDispatchFee(),
                    item.getDispatchOtherFee(), userId);

            writeLog(waybill, WaybillEnums.LogAction.DISPATCH, "新建派送",
                    waybill.getStatus(), waybill.getStatus(), context, operator);
        }

        recalcFinalTripGross(ids);
        return saveResult(dispatch);
    }

    // ============================================================
    // 修改派送
    // ============================================================
    @Transactional(rollbackFor = Exception.class)
    public DispatchSaveVO update(Long dispatchId, DispatchSaveRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);

        BizDispatch dispatch = requireDispatch(dispatchId);
        if (!Objects.equals(dispatch.getTaskStatus(), TASK_SHIPPING)) {
            throw new BizException("派送任务已完成或已取消，不能修改");
        }

        Integer deliveryType = request.getDeliveryType();
        if (!DeliveryEnums.DeliveryType.isValid(deliveryType)) {
            throw new BizException("送货类型不合法（仅支持 专车配送 / 拼车配送）");
        }
        String vehicleType = trimToNull(request.getDeliveryVehicleType());
        if (vehicleType == null) {
            throw new BizException("请填写送货车型");
        }

        List<BizDispatchItem> rows = activeItems(dispatchId);
        Map<Long, BizDispatchItem> rowMap = new LinkedHashMap<>();
        for (BizDispatchItem row : rows) {
            rowMap.put(row.getWaybillId(), row);
        }
        List<DispatchItemRequest> items = request.getItems();
        if (items == null || items.isEmpty()) {
            throw new BizException("请至少保留一个运单");
        }
        Set<Long> requestIds = new LinkedHashSet<>();
        for (DispatchItemRequest item : items) {
            if (item.getWaybillId() == null || !requestIds.add(item.getWaybillId())) {
                throw new BizException("运单重复或为空");
            }
        }
        if (!requestIds.equals(rowMap.keySet())) {
            throw new BizException("修改派送不可增减运单，如需调整请先取消派送后重新派送");
        }

        Map<Long, BizWaybill> waybillMap = loadWaybills(new ArrayList<>(requestIds));
        for (DispatchItemRequest item : items) {
            BizDispatchItem row = rowMap.get(item.getWaybillId());
            BizWaybill waybill = waybillMap.get(item.getWaybillId());
            BigDecimal fee = item.getDispatchFee();
            BigDecimal otherFee = nvl(item.getDispatchOtherFee());
            if (fee == null) {
                throw new BizException("派送费不能为空");
            }
            if (fee.compareTo(BigDecimal.ZERO) < 0 || otherFee.compareTo(BigDecimal.ZERO) < 0) {
                throw new BizException("派送费/派送其他费不能为负数");
            }
            String remark = normalizeRemark(item.getDeliveryRemark());

            // 已签收明细只允许原值回传
            if (Objects.equals(waybill.getStatus(), SIGNED)) {
                boolean feeSame = fee.compareTo(nvl(row.getDispatchFee())) == 0;
                boolean otherSame = otherFee.compareTo(nvl(row.getDispatchOtherFee())) == 0;
                boolean remarkSame = Objects.equals(remark, row.getDeliveryRemark());
                if (!feeSame || !otherSame || !remarkSame) {
                    throw new BizException("运单 " + waybill.getWaybillNo() + " 已签收，不能修改派送信息");
                }
                continue;
            }
            if (!Objects.equals(waybill.getStatus(), WAIT_DELIVERY)
                    || !Objects.equals(waybill.getDispatchStatus(), DISPATCH_SHIPPING)) {
                throw new BizException("运单 " + waybill.getWaybillNo() + " 当前状态不允许修改派送（需为派送中）");
            }

            row.setDispatchFee(fee);
            row.setDispatchOtherFee(otherFee);
            row.setDeliveryRemark(remark);
            row.setUpdateBy(userId);
            itemMapper.updateById(row);

            int updated = waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                    .eq("id", waybill.getId())
                    .eq("status", WAIT_DELIVERY)
                    .eq("dispatch_status", DISPATCH_SHIPPING)
                    .set("dispatch_status", DISPATCH_SHIPPING)
                    .set("delivery_type", deliveryType)
                    .set("delivery_vehicle_type", vehicleType)
                    .set("delivery_remark", remark)
                    .set("update_by", userId));
            if (updated == 0) {
                throw new BizException(409, "运单状态已变化，请刷新后重试");
            }
            feeLedger.replaceDispatchFacts(waybill, fee, otherFee, userId);

            writeLog(waybill, WaybillEnums.LogAction.DISPATCH_UPDATE, "修改派送",
                    waybill.getStatus(), waybill.getStatus(), context, operator);
        }

        dispatch.setDeliveryType(deliveryType);
        dispatch.setDeliveryVehicleType(vehicleType);
        dispatch.setVehicleNo(trimToNull(request.getVehicleNo()));
        dispatch.setVehicleId(request.getVehicleId());
        validateVehicle(request.getVehicleId());
        dispatch.setDriverName(trimToNull(request.getDriverName()));
        dispatch.setDriverPhone(trimToNull(request.getDriverPhone()));
        dispatch.setWaybillCount(rows.size());
        dispatch.setTotalDispatchFee(sumRowFee(rows, false));
        dispatch.setTotalDispatchOtherFee(sumRowFee(rows, true));
        dispatch.setUpdateBy(userId);
        dispatchMapper.updateById(dispatch);

        recalcFinalTripGross(new ArrayList<>(requestIds));
        return saveResult(dispatch);
    }

    // ============================================================
    // 取消派送（逐票移出任务）
    // ============================================================
    @Transactional(rollbackFor = Exception.class)
    public DispatchSaveVO removeItems(Long dispatchId, DispatchRemoveRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);

        BizDispatch dispatch = requireDispatch(dispatchId);
        if (!Objects.equals(dispatch.getTaskStatus(), TASK_SHIPPING)) {
            throw new BizException("派送任务已完成或已取消，不能取消派送");
        }
        List<Long> ids = distinctIds(request.getWaybillIds());
        List<BizDispatchItem> rows = activeItems(dispatchId);
        Map<Long, BizDispatchItem> rowMap = new LinkedHashMap<>();
        for (BizDispatchItem row : rows) {
            rowMap.put(row.getWaybillId(), row);
        }
        for (Long id : ids) {
            if (!rowMap.containsKey(id)) {
                throw new BizException("所选运单不在该派送任务中（可能已被移出）");
            }
        }
        List<String> signedNos = new ArrayList<>();
        for (Long id : ids) {
            if (Objects.equals(rowMap.get(id).getItemStatus(), ITEM_SIGNED)) {
                signedNos.add(rowMap.get(id).getWaybillNo());
            }
        }
        if (!signedNos.isEmpty()) {
            throw new BizException("运单 " + String.join(", ", signedNos) + " 已签收，不能取消派送");
        }

        Map<Long, BizWaybill> waybillMap = loadWaybills(ids);
        String reason = trimToNull(request.getReason());
        String logReason = reason == null ? "取消派送" : reason;
        for (Long id : ids) {
            BizDispatchItem row = rowMap.get(id);
            BizWaybill waybill = waybillMap.get(id);
            if (!Objects.equals(waybill.getStatus(), WAIT_DELIVERY)
                    || !Objects.equals(waybill.getDispatchStatus(), DISPATCH_SHIPPING)) {
                throw new BizException("运单 " + waybill.getWaybillNo()
                        + " 当前状态不允许取消派送（需为派送中）");
            }

            row.setItemStatus(ITEM_CANCELLED);
            row.setDeliveryRemark(null);
            // 取消即清零金额，明细留档，避免孤儿金额
            row.setDispatchFee(BigDecimal.ZERO);
            row.setDispatchOtherFee(BigDecimal.ZERO);
            row.setUpdateBy(userId);
            itemMapper.updateById(row);

            int updated = waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                    .eq("id", waybill.getId())
                    .eq("status", WAIT_DELIVERY)
                    .eq("dispatch_status", DISPATCH_SHIPPING)
                    .set("dispatch_status", DISPATCH_WAITING)
                    .set("delivery_type", null)
                    .set("delivery_vehicle_type", null)
                    .set("delivery_remark", null)
                    .set("update_by", userId));
            if (updated == 0) {
                throw new BizException(409, "运单状态已变化，请刷新后重试");
            }
            feeLedger.replaceDispatchFacts(waybill, BigDecimal.ZERO, BigDecimal.ZERO, userId);
            writeLog(waybill, WaybillEnums.LogAction.DISPATCH_CANCEL, logReason,
                    waybill.getStatus(), waybill.getStatus(), context, operator);
        }

        recalcTask(dispatch, userId);
        recalcFinalTripGross(ids);
        return saveResult(dispatch);
    }

    // ============================================================
    // 签收派送
    // ============================================================
    @Transactional(rollbackFor = Exception.class)
    public DispatchSignVO sign(DispatchSignRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);

        String signName = trimToNull(request.getSignName());
        if (signName == null) {
            throw new BizException("请输入签收人姓名");
        }
        String idCard = trimToNull(request.getSignIdCard());
        String signRemark = trimToNull(request.getSignRemark());
        List<Long> ids = distinctIds(request.getWaybillIds());
        Map<Long, BizWaybill> waybillMap = loadWaybills(ids);

        BizWaybill first = waybillMap.get(ids.get(0));
        for (BizWaybill waybill : waybillMap.values()) {
            if (!Objects.equals(waybill.getStatus(), WAIT_DELIVERY)
                    || !Objects.equals(waybill.getDispatchStatus(), DISPATCH_SHIPPING)) {
                throw new BizException("运单 " + waybill.getWaybillNo()
                        + " 当前状态不允许签收（需为派送中）");
            }
            if (!Objects.equals(waybill.getReceiverName(), first.getReceiverName())
                    || !Objects.equals(waybill.getReceiverPhone(), first.getReceiverPhone())) {
                throw new BizException("所选运单的收货人（姓名+电话）必须一致");
            }
        }

        List<BizDispatchItem> rows = itemMapper.selectList(new QueryWrapper<BizDispatchItem>()
                .in("waybill_id", ids)
                .in("item_status", ITEM_SHIPPING, ITEM_SIGNED));
        Map<Long, BizDispatchItem> rowMap = new HashMap<>();
        for (BizDispatchItem row : rows) {
            rowMap.put(row.getWaybillId(), row);
        }
        Set<Long> dispatchIds = new LinkedHashSet<>();
        List<String> missing = new ArrayList<>();
        for (Long id : ids) {
            BizDispatchItem row = rowMap.get(id);
            if (row == null) {
                missing.add(waybillMap.get(id).getWaybillNo());
            } else {
                dispatchIds.add(row.getDispatchId());
            }
        }
        if (!missing.isEmpty()) {
            throw new BizException("运单 " + String.join(", ", missing) + " 没有有效的派送任务，不能签收");
        }
        if (dispatchIds.size() != 1) {
            throw new BizException("请选择同一派送任务的运单进行签收");
        }
        Long dispatchId = dispatchIds.iterator().next();
        BizDispatch dispatch = requireDispatch(dispatchId);
        if (!Objects.equals(dispatch.getTaskStatus(), TASK_SHIPPING)) {
            throw new BizException("派送任务状态不是派送中，不能签收");
        }

        LocalDateTime now = LocalDateTime.now();
        int updated = waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                .in("id", ids)
                .eq("status", WAIT_DELIVERY)
                .eq("dispatch_status", DISPATCH_SHIPPING)
                .set("status", SIGNED)
                .set("dispatch_status", DISPATCH_FINISHED)
                .set("update_by", userId));
        if (updated != ids.size()) {
            throw new BizException(409, "运单状态已变化，请刷新后重试");
        }

        itemMapper.update(null, new UpdateWrapper<BizDispatchItem>()
                .in("waybill_id", ids)
                .eq("dispatch_id", dispatchId)
                .eq("item_status", ITEM_SHIPPING)
                .set("item_status", ITEM_SIGNED)
                .set("sign_time", now)
                .set("sign_name", signName)
                .set("sign_id_card", idCard)
                .set("sign_remark", signRemark)
                .set("update_by", userId));

        for (BizWaybill waybill : waybillMap.values()) {
            writeLog(waybill, WaybillEnums.LogAction.DISPATCH_SIGN, "签收人：" + signName,
                    WAIT_DELIVERY, SIGNED, context, operator);
        }

        recalcTask(dispatch, userId);

        DispatchSignVO vo = new DispatchSignVO();
        vo.setSignName(signName);
        vo.setSignTime(now);
        vo.setWaybillCount(ids.size());
        vo.setReceiverName(first.getReceiverName());
        vo.setWaybillNos(waybillMap.values().stream().map(BizWaybill::getWaybillNo).toList());
        return vo;
    }

    // ============================================================
    // 详情
    // ============================================================
    public DispatchDetailVO detail(Long dispatchId) {
        BizDispatch dispatch = requireDispatch(dispatchId);
        List<BizDispatchItem> rows = activeItems(dispatchId);

        DispatchDetailVO vo = new DispatchDetailVO();
        vo.setId(dispatch.getId());
        vo.setDeliveryType(dispatch.getDeliveryType());
        vo.setDeliveryTypeText(DeliveryEnums.DeliveryType.labelOf(dispatch.getDeliveryType()));
        vo.setDeliveryVehicleType(dispatch.getDeliveryVehicleType());
        vo.setVehicleNo(dispatch.getVehicleNo());
        vo.setVehicleId(dispatch.getVehicleId());
        vo.setDriverName(dispatch.getDriverName());
        vo.setDriverPhone(dispatch.getDriverPhone());
        vo.setTaskStatus(dispatch.getTaskStatus());
        vo.setTaskStatusText(DeliveryEnums.TaskStatus.labelOf(dispatch.getTaskStatus()));
        vo.setWaybillCount(dispatch.getWaybillCount());
        vo.setTotalDispatchFee(dispatch.getTotalDispatchFee());
        vo.setTotalDispatchOtherFee(dispatch.getTotalDispatchOtherFee());
        vo.setDispatchTime(dispatch.getDispatchTime());
        vo.setFinishTime(dispatch.getFinishTime());
        vo.setRemark(dispatch.getRemark());

        List<DispatchItemVO> items = new ArrayList<>();
        for (BizDispatchItem row : rows) {
            DispatchItemVO item = new DispatchItemVO();
            item.setId(row.getId());
            item.setWaybillId(row.getWaybillId());
            item.setWaybillNo(row.getWaybillNo());
            item.setDispatchFee(row.getDispatchFee());
            item.setDispatchOtherFee(row.getDispatchOtherFee());
            item.setDeliveryRemark(row.getDeliveryRemark());
            item.setReceiverName(row.getReceiverName());
            item.setReceiverPhone(row.getReceiverPhone());
            item.setReceiverAddress(row.getReceiverAddress());
            item.setQuantity(row.getQuantity());
            item.setWeight(row.getWeight());
            item.setVolume(row.getVolume());
            item.setItemStatus(row.getItemStatus());
            item.setItemStatusText(DeliveryEnums.ItemStatus.labelOf(row.getItemStatus()));
            item.setSignTime(row.getSignTime());
            item.setSignName(row.getSignName());
            items.add(item);
        }
        vo.setItems(items);
        return vo;
    }

    // ============================================================
    // 辅助
    // ============================================================
    /**
     * 派送费变化后，重算受影响运单「最后一段配载」所属车次的毛利与成本。
     * 派送费只归属最后一段，避免多段重复计费；费用为成本派生数据，重算在系统上下文执行。
     */
    private void recalcFinalTripGross(List<Long> waybillIds) {
        if (waybillIds == null || waybillIds.isEmpty()) {
            return;
        }
        Set<Long> tripIds = DataScopeContext.runAsSystem(() -> {
            Map<Long, DispatchFinalUnitDTO> finalUnits = new LinkedHashMap<>();
            for (DispatchFinalUnitDTO unit : dispatchFeeMapper.selectFinalUnitRows(waybillIds)) {
                if (unit.getWaybillId() == null || unit.getUnitId() == null) {
                    continue;
                }
                DispatchFinalUnitDTO prev = finalUnits.get(unit.getWaybillId());
                if (prev == null || unit.getUnitId().compareTo(prev.getUnitId()) > 0) {
                    finalUnits.put(unit.getWaybillId(), unit);
                }
            }
            Set<Long> ids = new LinkedHashSet<>();
            for (DispatchFinalUnitDTO unit : finalUnits.values()) {
                if (unit.getTripId() != null) {
                    ids.add(unit.getTripId());
                }
            }
            return ids;
        });
        for (Long tripId : tripIds) {
            DataScopeContext.runAsSystem(() -> {
                tripFeeService.rebuildAllocation(tripId);
                return null;
            });
        }
    }

    private BizDispatch requireDispatch(Long dispatchId) {
        BizDispatch dispatch = dispatchId == null ? null : dispatchMapper.selectById(dispatchId);
        if (dispatch == null) {
            throw new BizException("派送任务不存在或已删除");
        }
        return dispatch;
    }

    /** 派送只校验车辆存在且启用，不校验车辆类型；手填车牌时 vehicleId 为空 */
    private void validateVehicle(Long vehicleId) {
        if (vehicleId == null) {
            return;
        }
        SysVehicle vehicle = vehicleMapper.selectById(vehicleId);
        if (vehicle == null || !Boolean.TRUE.equals(vehicle.getStatus())) {
            throw new BizException("所选车辆不存在或已停用");
        }
    }

    private List<BizDispatchItem> activeItems(Long dispatchId) {
        return itemMapper.selectList(new QueryWrapper<BizDispatchItem>()
                .eq("dispatch_id", dispatchId)
                .in("item_status", ITEM_SHIPPING, ITEM_SIGNED)
                .orderByAsc("id"));
    }

    private Map<Long, BizWaybill> loadWaybills(List<Long> ids) {
        List<BizWaybill> waybills = waybillMapper.selectBatchIds(ids);
        if (waybills.size() != ids.size()) {
            throw new BizException("存在无效、已删除或无权访问的运单");
        }
        Map<Long, BizWaybill> map = new LinkedHashMap<>();
        for (BizWaybill waybill : waybills) {
            map.put(waybill.getId(), waybill);
        }
        return map;
    }

    private void ensureNotOccupied(List<Long> ids, Map<Long, BizWaybill> waybillMap) {
        List<BizDispatchItem> occupied = itemMapper.selectList(new QueryWrapper<BizDispatchItem>()
                .in("waybill_id", ids)
                .in("item_status", ITEM_SHIPPING, ITEM_SIGNED));
        if (occupied.isEmpty()) {
            return;
        }
        List<String> nos = occupied.stream()
                .map(row -> waybillMap.get(row.getWaybillId()))
                .filter(Objects::nonNull)
                .map(BizWaybill::getWaybillNo)
                .distinct()
                .toList();
        throw new BizException("运单 " + String.join(", ", nos) + " 已在派送任务中，请勿重复派送");
    }

    /** 任务头重算：票数与派送费按有效明细汇总；无票自动取消，只剩签收票自动完成 */
    private void recalcTask(BizDispatch dispatch, Long userId) {
        List<BizDispatchItem> rows = activeItems(dispatch.getId());
        dispatch.setWaybillCount(rows.size());
        dispatch.setTotalDispatchFee(sumRowFee(rows, false));
        dispatch.setTotalDispatchOtherFee(sumRowFee(rows, true));
        if (rows.isEmpty()) {
            dispatch.setTaskStatus(TASK_CANCELLED);
        } else if (rows.stream().allMatch(row -> Objects.equals(row.getItemStatus(), ITEM_SIGNED))) {
            dispatch.setTaskStatus(TASK_FINISHED);
            if (dispatch.getFinishTime() == null) {
                dispatch.setFinishTime(LocalDateTime.now());
            }
        }
        dispatch.setUpdateBy(userId);
        dispatchMapper.updateById(dispatch);
    }

    private DispatchSaveVO saveResult(BizDispatch dispatch) {
        DispatchSaveVO vo = new DispatchSaveVO();
        vo.setDispatchId(dispatch.getId());
        vo.setWaybillCount(dispatch.getWaybillCount());
        vo.setTotalDispatchFee(dispatch.getTotalDispatchFee());
        vo.setTotalDispatchOtherFee(dispatch.getTotalDispatchOtherFee());
        vo.setTaskStatus(dispatch.getTaskStatus());
        return vo;
    }

    private BigDecimal sumRequestFee(List<DispatchItemRequest> items, boolean other) {
        BigDecimal total = BigDecimal.ZERO;
        for (DispatchItemRequest item : items) {
            total = total.add(other ? nvl(item.getDispatchOtherFee()) : nvl(item.getDispatchFee()));
        }
        return total;
    }

    private BigDecimal sumRowFee(List<BizDispatchItem> rows, boolean other) {
        BigDecimal total = BigDecimal.ZERO;
        for (BizDispatchItem row : rows) {
            total = total.add(other ? nvl(row.getDispatchOtherFee()) : nvl(row.getDispatchFee()));
        }
        return total;
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String normalizeRemark(String value) {
        String text = trimToNull(value);
        if (text != null && text.length() > 200) {
            throw new BizException("送货备注不能超过 200 个字符");
        }
        return text;
    }

    private void writeLog(BizWaybill waybill, WaybillEnums.LogAction action, String reason,
                          int beforeStatus, int afterStatus, DataScopeContext context, String operator) {
        BizWaybillLog log = new BizWaybillLog();
        log.setWaybillId(waybill.getId());
        log.setWaybillNo(waybill.getWaybillNo());
        log.setActionType(action.getCode());
        log.setBeforeSnapshot(snapshot(waybill, beforeStatus));
        log.setAfterSnapshot(snapshot(waybill, afterStatus));
        log.setReason(reason);
        log.setAuditStatus(0);
        log.setOperatorId(requireUserId(context));
        log.setOperatorName(operator);
        log.setDeptId(context.getDeptId() != null ? context.getDeptId() : waybill.getDeptId());
        logMapper.insert(log);
    }

    /** 日志快照与运单模块保持同一结构契约：{ waybill: {...}, children: [] } */
    private String snapshot(BizWaybill waybill, int status) {
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> main = new LinkedHashMap<>();
        main.put("id", waybill.getId());
        main.put("no", waybill.getWaybillNo());
        main.put("status", status);
        main.put("parent_id", waybill.getParentId());
        main.put("parent_no", waybill.getParentNo());
        root.put("waybill", main);
        root.put("children", List.of());
        try {
            return objectMapper.writeValueAsString(root);
        } catch (Exception ex) {
            throw new BizException(500, "操作快照序列化失败");
        }
    }

    private List<Long> distinctIds(List<Long> ids) {
        Set<Long> unique = new LinkedHashSet<>();
        for (Long id : ids == null ? List.<Long>of() : ids) {
            if (id == null) {
                continue;
            }
            if (!unique.add(id)) {
                throw new BizException("运单重复");
            }
        }
        if (unique.isEmpty()) {
            throw new BizException("请至少选择一条运单");
        }
        return new ArrayList<>(unique);
    }

    private DataScopeContext requireLoginContext() {
        DataScopeContext context = DataScopeContext.current();
        if (context == null) {
            throw new BizException(401, "登录已失效，请重新登录");
        }
        return context;
    }

    private Long requireUserId(DataScopeContext context) {
        if (context.getUserId() == null) {
            throw new BizException(401, "登录已失效，请重新登录");
        }
        return context.getUserId();
    }

    private String operatorName(DataScopeContext context) {
        SysUser user = context.getUserId() == null ? null : userMapper.selectById(context.getUserId());
        if (user != null && StringUtils.hasText(user.getRealName())) {
            return user.getRealName();
        }
        return StringUtils.hasText(context.getUsername()) ? context.getUsername() : "系统";
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
