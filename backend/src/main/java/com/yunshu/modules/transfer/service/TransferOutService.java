package com.yunshu.modules.transfer.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.entity.BizWaybillLog;
import com.yunshu.modules.operation.mapper.BizWaybillLogMapper;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.system.carrier.entity.SysCarrier;
import com.yunshu.modules.system.carrier.mapper.SysCarrierMapper;
import com.yunshu.modules.system.user.entity.SysUser;
import com.yunshu.modules.system.user.mapper.SysUserMapper;
import com.yunshu.modules.transfer.constant.TransferEnums;
import com.yunshu.modules.transfer.dto.TransferOutCancelRequest;
import com.yunshu.modules.transfer.dto.TransferOutItemRequest;
import com.yunshu.modules.transfer.dto.TransferOutSaveRequest;
import com.yunshu.modules.transfer.dto.TransferOutSignRequest;
import com.yunshu.modules.transfer.entity.BizTransferRecord;
import com.yunshu.modules.transfer.mapper.BizTransferRecordMapper;
import com.yunshu.modules.transfer.vo.TransferOutDetailVO;
import com.yunshu.modules.transfer.vo.TransferOutItemVO;
import com.yunshu.modules.transfer.vo.TransferOutResultVO;
import com.yunshu.modules.transfer.vo.TransferOutSkippedVO;
import com.yunshu.modules.transport.service.FeeLedgerService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 外转管理写操作：新建、修改、取消、签收。
 * <p>
 * 口径（v2.1）：
 * 1. 一票一条记录，waybill_id 唯一；取消后重转覆盖同一行（9→0）。
 * 2. 新建：状态必须 120 到站待转、路由末端外转；已有有效记录/已转出/已签收的票跳过，不覆盖；
 *    预检不合格整批 400；合格票单事务原子提交，任一失败全部回滚。
 * 3. 修改/取消/签收整批原子，不部分成功。
 * 4. 外转费/外转送货费只写 biz_waybill_fee（FEE0023/FEE0027），不落业务表金额列。
 * 5. 外转送货费：运单送货方式=1 送货时必填且 >0；自提/大车直送强制 0。
 */
@Service
@RequiredArgsConstructor
public class TransferOutService {

    private static final int ROUTE_TRANSFER = WaybillEnums.RouteEndType.TRANSFER.getCode();

    private static final int WAIT_TRANSFER = WaybillEnums.Status.ARRIVED_WAIT_TRANSFER.getCode();

    private static final int SIGNED = WaybillEnums.Status.SIGNED.getCode();

    private static final int DELIVERY = WaybillEnums.DeliveryMethod.DELIVERY.getCode();

    private static final int RECORD_TRANSFERRED = TransferEnums.RecordStatus.TRANSFERRED.getCode();

    private static final int RECORD_SIGNED = TransferEnums.RecordStatus.SIGNED.getCode();

    private static final int RECORD_CANCELLED = TransferEnums.RecordStatus.CANCELLED.getCode();

    private static final int TRANSFER_WAITING = TransferEnums.TransferStatus.WAITING.getCode();

    private static final int TRANSFER_DONE = TransferEnums.TransferStatus.TRANSFERRED.getCode();

    private static final int TRANSFER_SIGNED = TransferEnums.TransferStatus.SIGNED.getCode();

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final BizWaybillMapper waybillMapper;

    private final BizWaybillLogMapper logMapper;

    private final BizTransferRecordMapper recordMapper;

    private final SysCarrierMapper carrierMapper;

    private final SysUserMapper userMapper;

    private final FeeLedgerService feeLedger;

    private final ObjectMapper objectMapper;

    // ============================================================
    // 新建转出（批量）
    // ============================================================
    @Transactional(rollbackFor = Exception.class)
    public TransferOutResultVO create(TransferOutSaveRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);

        SysCarrier carrier = requireCarrier(request.getCarrierId());
        List<TransferOutItemRequest> itemList = request.getItems() == null ? List.of() : request.getItems();
        List<Long> ids = distinctIds(resolveIds(request.getWaybillIds(), itemList));
        Map<Long, BizWaybill> waybillMap = lockWaybills(ids);

        // 预检：不合格票整批拒绝，不写任何数据
        List<String> invalid = new ArrayList<>();
        for (Long id : ids) {
            BizWaybill waybill = waybillMap.get(id);
            if (!Objects.equals(waybill.getRouteEndType(), ROUTE_TRANSFER)) {
                invalid.add(waybill.getWaybillNo() + " 非外转路由");
            } else if (!Objects.equals(waybill.getStatus(), WAIT_TRANSFER)) {
                invalid.add(waybill.getWaybillNo() + " 状态不是到站待转");
            }
        }
        if (!invalid.isEmpty()) {
            throw new BizException("以下运单不满足转出条件：" + String.join("；", invalid));
        }

        Map<Long, BizTransferRecord> recordMap = lockRecords(ids);
        List<Long> eligible = new ArrayList<>();
        List<TransferOutSkippedVO> skipped = new ArrayList<>();
        for (Long id : ids) {
            BizWaybill waybill = waybillMap.get(id);
            BizTransferRecord record = recordMap.get(id);
            if (isActiveRecord(record) || isTransferredStatus(waybill.getTransferStatus())) {
                skipped.add(skipped(waybill.getId(), waybill.getWaybillNo(), skipReason(waybill, record)));
            } else {
                eligible.add(id);
            }
        }

        TransferOutResultVO result = new TransferOutResultVO();
        result.setSkipped(skipped);
        result.setFailed(List.of());
        result.setSuccessCount(0);
        if (eligible.isEmpty()) {
            return result;
        }

        Map<Long, TransferOutItemRequest> itemMap = itemMap(itemList);
        ensureItemsWithinSelection(itemMap, ids);
        LocalDateTime transferTime = parseTime(request.getTransferTime(), LocalDateTime.now());
        String contact = defaultText(request.getCarrierContact(), carrier.getContact());
        String phone = defaultText(request.getCarrierPhone(), carrier.getPhone());

        for (Long id : eligible) {
            BizWaybill waybill = waybillMap.get(id);
            TransferOutItemRequest item = requireItem(itemMap, waybill);
            validateItem(waybill, item);

            BizTransferRecord record = recordMap.get(id);
            boolean exists = record != null;
            if (!exists) {
                record = new BizTransferRecord();
            }
            applyRecord(record, waybill, carrier, contact, phone, transferTime, item, userId);
            record.setRecordStatus(RECORD_TRANSFERRED);
            clearSign(record);
            try {
                persistRecord(record, exists);
            } catch (DuplicateKeyException ex) {
                throw new BizException(409, "运单 " + waybill.getWaybillNo()
                        + " 已被其他操作转出，请刷新后重试");
            }

            int rows = waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                    .eq("id", waybill.getId())
                    .eq("status", WAIT_TRANSFER)
                    .eq("transfer_status", TRANSFER_WAITING)
                    .set("transfer_status", TRANSFER_DONE)
                    .set("update_by", userId));
            if (rows == 0) {
                throw new BizException(409, "运单状态已变化，请刷新后重试");
            }

            feeLedger.replaceTransferFacts(waybill, item.getTransferFee(),
                    nvl(item.getTransferDeliveryFee()), item.getTransferNo(), userId);
            writeLog(waybill, WaybillEnums.LogAction.TRANSFER,
                    "外转承运商：" + carrier.getCarrierName(), WAIT_TRANSFER, WAIT_TRANSFER,
                    context, operator);
        }

        result.setSuccessCount(eligible.size());
        return result;
    }

    // ============================================================
    // 修改转出（批量，不可增减运单）
    // ============================================================
    @Transactional(rollbackFor = Exception.class)
    public TransferOutResultVO update(TransferOutSaveRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);

        SysCarrier carrier = requireCarrier(request.getCarrierId());
        List<TransferOutItemRequest> itemList = request.getItems() == null ? List.of() : request.getItems();
        List<Long> ids = distinctIds(resolveIds(request.getWaybillIds(), itemList));
        Map<Long, BizWaybill> waybillMap = lockWaybills(ids);
        Map<Long, BizTransferRecord> recordMap = lockRecords(ids);
        Map<Long, TransferOutItemRequest> itemMap = itemMap(itemList);
        ensureItemsWithinSelection(itemMap, ids);
        LocalDateTime transferTime = parseTime(request.getTransferTime(), LocalDateTime.now());
        String contact = defaultText(request.getCarrierContact(), carrier.getContact());
        String phone = defaultText(request.getCarrierPhone(), carrier.getPhone());

        for (Long id : ids) {
            BizWaybill waybill = waybillMap.get(id);
            if (!Objects.equals(waybill.getRouteEndType(), ROUTE_TRANSFER)) {
                throw new BizException("运单 " + waybill.getWaybillNo() + " 非外转路由");
            }
            BizTransferRecord record = recordMap.get(id);
            if (record == null || Objects.equals(record.getRecordStatus(), RECORD_CANCELLED)) {
                throw new BizException("运单 " + waybill.getWaybillNo() + " 无有效外转记录，请刷新后重试");
            }
            TransferOutItemRequest item = requireItem(itemMap, waybill);

            // 已签收记录只允许原值回传，改值整批拒绝
            if (Objects.equals(record.getRecordStatus(), RECORD_SIGNED)) {
                ensureUnchanged(waybill, record, item, carrier, contact, phone);
                continue;
            }
            if (!Objects.equals(waybill.getStatus(), WAIT_TRANSFER)
                    || !Objects.equals(waybill.getTransferStatus(), TRANSFER_DONE)) {
                throw new BizException("运单 " + waybill.getWaybillNo() + " 当前状态不允许修改外转");
            }
            validateItem(waybill, item);

            applyRecord(record, waybill, carrier, contact, phone, transferTime, item, userId);
            record.setRecordStatus(RECORD_TRANSFERRED);
            persistRecord(record, true);

            int rows = waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                    .eq("id", waybill.getId())
                    .eq("status", WAIT_TRANSFER)
                    .eq("transfer_status", TRANSFER_DONE)
                    .set("transfer_status", TRANSFER_DONE)
                    .set("update_by", userId));
            if (rows == 0) {
                throw new BizException(409, "运单状态已变化，请刷新后重试");
            }

            feeLedger.replaceTransferFacts(waybill, item.getTransferFee(),
                    nvl(item.getTransferDeliveryFee()), item.getTransferNo(), userId);
            writeLog(waybill, WaybillEnums.LogAction.TRANSFER_UPDATE,
                    "修改外转：承运商 " + carrier.getCarrierName(), WAIT_TRANSFER, WAIT_TRANSFER,
                    context, operator);
        }

        TransferOutResultVO result = new TransferOutResultVO();
        result.setSuccessCount(ids.size());
        result.setSkipped(List.of());
        result.setFailed(List.of());
        return result;
    }

    // ============================================================
    // 取消转出（批量，整批原子）
    // ============================================================
    @Transactional(rollbackFor = Exception.class)
    public TransferOutResultVO cancel(TransferOutCancelRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);

        List<Long> ids = distinctIds(request.getWaybillIds());
        Map<Long, BizWaybill> waybillMap = lockWaybills(ids);
        Map<Long, BizTransferRecord> recordMap = lockRecords(ids);

        for (Long id : ids) {
            BizWaybill waybill = waybillMap.get(id);
            BizTransferRecord record = recordMap.get(id);
            if (!Objects.equals(waybill.getStatus(), WAIT_TRANSFER)
                    || !Objects.equals(waybill.getTransferStatus(), TRANSFER_DONE)
                    || record == null || !Objects.equals(record.getRecordStatus(), RECORD_TRANSFERRED)) {
                throw new BizException("运单 " + waybill.getWaybillNo() + " 当前状态不允许取消外转");
            }
        }

        String reason = trimToNull(request.getReason());
        String logReason = reason == null ? "取消外转" : reason;
        for (Long id : ids) {
            BizWaybill waybill = waybillMap.get(id);
            BizTransferRecord record = recordMap.get(id);
            record.setRecordStatus(RECORD_CANCELLED);
            record.setUpdateBy(userId);
            persistRecord(record, true);

            int rows = waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                    .eq("id", waybill.getId())
                    .eq("status", WAIT_TRANSFER)
                    .eq("transfer_status", TRANSFER_DONE)
                    .set("transfer_status", TRANSFER_WAITING)
                    .set("update_by", userId));
            if (rows == 0) {
                throw new BizException(409, "运单状态已变化，请刷新后重试");
            }
            feeLedger.invalidateTransferFacts(waybill.getId(), logReason);
            writeLog(waybill, WaybillEnums.LogAction.TRANSFER_CANCEL, logReason,
                    WAIT_TRANSFER, WAIT_TRANSFER, context, operator);
        }

        TransferOutResultVO result = new TransferOutResultVO();
        result.setSuccessCount(ids.size());
        result.setSkipped(List.of());
        result.setFailed(List.of());
        return result;
    }

    // ============================================================
    // 外转签收（批量，同一收货人）
    // ============================================================
    @Transactional(rollbackFor = Exception.class)
    public TransferOutResultVO sign(TransferOutSignRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);

        String signName = trimToNull(request.getSignName());
        if (signName == null) {
            throw new BizException("请输入签收人姓名");
        }
        String idCard = trimToNull(request.getSignIdCard());
        String signRemark = trimToNull(request.getSignRemark());
        LocalDateTime signTime = parseTime(request.getSignTime(), LocalDateTime.now());

        List<Long> ids = distinctIds(request.getWaybillIds());
        Map<Long, BizWaybill> waybillMap = lockWaybills(ids);
        Map<Long, BizTransferRecord> recordMap = lockRecords(ids);

        BizWaybill first = waybillMap.get(ids.get(0));
        for (Long id : ids) {
            BizWaybill waybill = waybillMap.get(id);
            BizTransferRecord record = recordMap.get(id);
            if (!Objects.equals(waybill.getStatus(), WAIT_TRANSFER)
                    || !Objects.equals(waybill.getTransferStatus(), TRANSFER_DONE)
                    || record == null || !Objects.equals(record.getRecordStatus(), RECORD_TRANSFERRED)) {
                throw new BizException("运单 " + waybill.getWaybillNo() + " 当前状态不允许签收");
            }
            if (!Objects.equals(waybill.getReceiverName(), first.getReceiverName())
                    || !Objects.equals(waybill.getReceiverPhone(), first.getReceiverPhone())) {
                throw new BizException("所选运单的收货人（姓名+电话）必须一致");
            }
        }

        for (Long id : ids) {
            BizWaybill waybill = waybillMap.get(id);
            BizTransferRecord record = recordMap.get(id);
            record.setRecordStatus(RECORD_SIGNED);
            record.setSignName(signName);
            record.setSignIdCard(idCard);
            record.setSignRemark(signRemark);
            record.setSignTime(signTime);
            record.setUpdateBy(userId);
            persistRecord(record, true);

            int rows = waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                    .eq("id", waybill.getId())
                    .eq("status", WAIT_TRANSFER)
                    .eq("transfer_status", TRANSFER_DONE)
                    .set("status", SIGNED)
                    .set("transfer_status", TRANSFER_SIGNED)
                    .set("update_by", userId));
            if (rows == 0) {
                throw new BizException(409, "运单状态已变化，请刷新后重试");
            }
            writeLog(waybill, WaybillEnums.LogAction.TRANSFER_SIGN,
                    "签收人：" + signName, WAIT_TRANSFER, SIGNED, context, operator);
        }

        TransferOutResultVO result = new TransferOutResultVO();
        result.setSuccessCount(ids.size());
        result.setSkipped(List.of());
        result.setFailed(List.of());
        return result;
    }

    // ============================================================
    // 修改抽屉回显
    // ============================================================
    public TransferOutDetailVO detail(List<Long> waybillIds) {
        List<Long> ids = distinctIds(waybillIds);
        List<BizWaybill> waybills = waybillMapper.selectBatchIds(ids);
        if (waybills.size() != ids.size()) {
            throw new BizException("存在无效、已删除或无权访问的运单");
        }
        Map<Long, BizWaybill> waybillMap = new LinkedHashMap<>();
        for (BizWaybill waybill : waybills) {
            waybillMap.put(waybill.getId(), waybill);
        }
        Map<Long, BizTransferRecord> recordMap = new LinkedHashMap<>();
        for (BizTransferRecord record : recordMapper.selectList(new QueryWrapper<BizTransferRecord>()
                .in("waybill_id", ids)
                .in("record_status", RECORD_TRANSFERRED, RECORD_SIGNED))) {
            recordMap.put(record.getWaybillId(), record);
        }
        Map<Long, Map<String, BigDecimal>> costs = feeLedger.waybillDirectCosts(ids);

        TransferOutDetailVO vo = new TransferOutDetailVO();
        List<TransferOutItemVO> items = new ArrayList<>();
        for (Long id : ids) {
            BizWaybill waybill = waybillMap.get(id);
            BizTransferRecord record = recordMap.get(id);
            if (record != null && vo.getCarrierId() == null) {
                vo.setCarrierId(record.getCarrierId());
                vo.setCarrierName(record.getCarrierName());
                vo.setCarrierContact(record.getCarrierContact());
                vo.setCarrierPhone(record.getCarrierPhone());
                vo.setTransferTime(record.getTransferTime());
            }
            Map<String, BigDecimal> amounts = costs.getOrDefault(id, Map.of());
            TransferOutItemVO item = new TransferOutItemVO();
            item.setRecordId(record == null ? null : record.getId());
            item.setWaybillId(id);
            item.setWaybillNo(waybill.getWaybillNo());
            item.setTransferFee(amounts.getOrDefault(FeeLedgerService.TRANSFER_FEE, BigDecimal.ZERO));
            item.setTransferDeliveryFee(amounts.getOrDefault(
                    FeeLedgerService.TRANSFER_DELIVERY_FEE, BigDecimal.ZERO));
            item.setTransferNo(record == null ? null : record.getTransferNo());
            item.setTransferRemark(record == null ? null : record.getTransferRemark());
            item.setReceiverName(waybill.getReceiverName());
            item.setReceiverPhone(waybill.getReceiverPhone());
            item.setReceiverAddress(waybill.getReceiverAddress());
            item.setGoodsName(waybill.getGoodsName());
            item.setQuantity(waybill.getQuantity());
            item.setWeight(waybill.getWeight());
            item.setVolume(waybill.getVolume());
            item.setDeliveryMethod(waybill.getDeliveryMethod());
            item.setRecordStatus(record == null ? null : record.getRecordStatus());
            item.setRecordStatusText(record == null ? null
                    : TransferEnums.RecordStatus.labelOf(record.getRecordStatus()));
            item.setTransferTime(record == null ? null : record.getTransferTime());
            item.setSignName(record == null ? null : record.getSignName());
            item.setSignTime(record == null ? null : record.getSignTime());
            items.add(item);
        }
        vo.setItems(items);
        return vo;
    }

    // ============================================================
    // 辅助
    // ============================================================
    private SysCarrier requireCarrier(Long carrierId) {
        SysCarrier carrier = carrierId == null ? null : carrierMapper.selectById(carrierId);
        if (carrier == null || !Boolean.TRUE.equals(carrier.getStatus())) {
            throw new BizException("承运商不存在或已停用，请重新选择");
        }
        return carrier;
    }

    /** 锁定选中运单（含数据权限与逻辑删除），避免并发重复转出 */
    private Map<Long, BizWaybill> lockWaybills(List<Long> ids) {
        List<BizWaybill> waybills = waybillMapper.selectList(new QueryWrapper<BizWaybill>()
                .in("id", ids)
                .last("FOR UPDATE"));
        if (waybills.size() != ids.size()) {
            throw new BizException("存在无效、已删除或无权访问的运单");
        }
        Map<Long, BizWaybill> map = new LinkedHashMap<>();
        for (BizWaybill waybill : waybills) {
            map.put(waybill.getId(), waybill);
        }
        return map;
    }

    private Map<Long, BizTransferRecord> lockRecords(List<Long> ids) {
        Map<Long, BizTransferRecord> map = new LinkedHashMap<>();
        for (BizTransferRecord record : recordMapper.selectList(new QueryWrapper<BizTransferRecord>()
                .in("waybill_id", ids)
                .last("FOR UPDATE"))) {
            map.put(record.getWaybillId(), record);
        }
        return map;
    }

    private boolean isActiveRecord(BizTransferRecord record) {
        return record != null && (Objects.equals(record.getRecordStatus(), RECORD_TRANSFERRED)
                || Objects.equals(record.getRecordStatus(), RECORD_SIGNED));
    }

    private boolean isTransferredStatus(Integer transferStatus) {
        return Objects.equals(transferStatus, TRANSFER_DONE) || Objects.equals(transferStatus, TRANSFER_SIGNED);
    }

    private TransferOutSkippedVO skipped(Long waybillId, String waybillNo, String reason) {
        TransferOutSkippedVO vo = new TransferOutSkippedVO();
        vo.setWaybillId(waybillId);
        vo.setWaybillNo(waybillNo);
        vo.setReason(reason);
        return vo;
    }

    private String skipReason(BizWaybill waybill, BizTransferRecord record) {
        if (Objects.equals(waybill.getTransferStatus(), TRANSFER_SIGNED)
                || (record != null && Objects.equals(record.getRecordStatus(), RECORD_SIGNED))) {
            return "已签收，已跳过";
        }
        return "已有有效外转记录（已转出），已跳过";
    }

    /** 选中运单以 waybillIds 为准；未传时取明细中的运单 */
    private List<Long> resolveIds(List<Long> waybillIds, List<TransferOutItemRequest> items) {
        if (waybillIds != null && !waybillIds.isEmpty()) {
            return waybillIds;
        }
        List<Long> ids = new ArrayList<>();
        for (TransferOutItemRequest item : items) {
            ids.add(item.getWaybillId());
        }
        return ids;
    }

    private void ensureItemsWithinSelection(Map<Long, TransferOutItemRequest> itemMap, List<Long> ids) {
        Set<Long> idSet = new LinkedHashSet<>(ids);
        for (Long itemId : itemMap.keySet()) {
            if (!idSet.contains(itemId)) {
                throw new BizException("费用明细中的运单不在所选范围内");
            }
        }
    }

    private Map<Long, TransferOutItemRequest> itemMap(List<TransferOutItemRequest> items) {
        Map<Long, TransferOutItemRequest> map = new LinkedHashMap<>();
        for (TransferOutItemRequest item : items) {
            if (item.getWaybillId() == null) {
                throw new BizException("运单不能为空");
            }
            if (map.put(item.getWaybillId(), item) != null) {
                throw new BizException("运单重复");
            }
        }
        return map;
    }

    private TransferOutItemRequest requireItem(Map<Long, TransferOutItemRequest> itemMap, BizWaybill waybill) {
        TransferOutItemRequest item = itemMap.get(waybill.getId());
        if (item == null) {
            throw new BizException("运单 " + waybill.getWaybillNo() + " 缺少外转费用明细");
        }
        return item;
    }

    private void validateItem(BizWaybill waybill, TransferOutItemRequest item) {
        String no = waybill.getWaybillNo();
        if (item.getTransferFee() == null) {
            throw new BizException("运单 " + no + " 的外转费不能为空");
        }
        if (item.getTransferFee().signum() < 0) {
            throw new BizException("运单 " + no + " 的外转费不能为负数");
        }
        BigDecimal deliveryFee = nvl(item.getTransferDeliveryFee());
        if (deliveryFee.signum() < 0) {
            throw new BizException("运单 " + no + " 的外转送货费不能为负数");
        }
        if (Objects.equals(waybill.getDeliveryMethod(), DELIVERY)) {
            if (deliveryFee.signum() == 0) {
                throw new BizException("运单 " + no + " 送货方式为送货，外转送货费必须大于 0");
            }
        } else {
            item.setTransferDeliveryFee(BigDecimal.ZERO);
        }
    }

    private void applyRecord(BizTransferRecord record, BizWaybill waybill, SysCarrier carrier,
                             String contact, String phone, LocalDateTime transferTime,
                             TransferOutItemRequest item, Long userId) {
        record.setWaybillId(waybill.getId());
        record.setWaybillNo(waybill.getWaybillNo());
        record.setCarrierId(carrier.getId());
        record.setCarrierName(carrier.getCarrierName());
        record.setCarrierContact(contact);
        record.setCarrierPhone(phone);
        record.setTransferNo(trimToNull(item.getTransferNo()));
        record.setTransferRemark(trimToNull(item.getTransferRemark()));
        record.setTransferTime(transferTime);
        record.setReceiverName(waybill.getReceiverName());
        record.setReceiverPhone(waybill.getReceiverPhone());
        record.setReceiverAddress(waybill.getReceiverAddress());
        record.setGoodsName(waybill.getGoodsName());
        record.setQuantity(waybill.getQuantity());
        record.setWeight(waybill.getWeight());
        record.setVolume(waybill.getVolume());
        record.setDeptId(waybill.getDeptId() != null ? waybill.getDeptId() : record.getDeptId());
        record.setUpdateBy(userId);
    }

    private void clearSign(BizTransferRecord record) {
        record.setSignName(null);
        record.setSignIdCard(null);
        record.setSignRemark(null);
        record.setSignTime(null);
    }

    /**
     * 持久化记录：新增直接 insert；覆盖更新用显式 set，保证清空的字段（单号/备注/联系人/签收）
     * 能被写成 NULL，而不是被 MyBatis-Plus 的非空字段策略忽略。
     */
    private void persistRecord(BizTransferRecord record, boolean exists) {
        if (!exists) {
            recordMapper.insert(record);
            return;
        }
        recordMapper.update(null, new UpdateWrapper<BizTransferRecord>()
                .eq("id", record.getId())
                .set("waybill_no", record.getWaybillNo())
                .set("carrier_id", record.getCarrierId())
                .set("carrier_name", record.getCarrierName())
                .set("carrier_contact", record.getCarrierContact())
                .set("carrier_phone", record.getCarrierPhone())
                .set("transfer_no", record.getTransferNo())
                .set("transfer_remark", record.getTransferRemark())
                .set("transfer_time", record.getTransferTime())
                .set("record_status", record.getRecordStatus())
                .set("receiver_name", record.getReceiverName())
                .set("receiver_phone", record.getReceiverPhone())
                .set("receiver_address", record.getReceiverAddress())
                .set("goods_name", record.getGoodsName())
                .set("quantity", record.getQuantity())
                .set("weight", record.getWeight())
                .set("volume", record.getVolume())
                .set("sign_name", record.getSignName())
                .set("sign_id_card", record.getSignIdCard())
                .set("sign_remark", record.getSignRemark())
                .set("sign_time", record.getSignTime())
                .set("update_by", record.getUpdateBy()));
    }

    /** 已签收行只允许原值回传 */
    private void ensureUnchanged(BizWaybill waybill, BizTransferRecord record, TransferOutItemRequest item,
                                 SysCarrier carrier, String contact, String phone) {
        boolean same = Objects.equals(record.getCarrierId(), carrier.getId())
                && Objects.equals(record.getCarrierContact(), contact)
                && Objects.equals(record.getCarrierPhone(), phone)
                && nvl(item.getTransferFee()).compareTo(existingFee(waybill.getId())) == 0
                && nvl(item.getTransferDeliveryFee()).compareTo(
                        existingDeliveryFee(waybill.getId())) == 0
                && Objects.equals(trimToNull(item.getTransferNo()), record.getTransferNo())
                && Objects.equals(trimToNull(item.getTransferRemark()), record.getTransferRemark());
        if (!same) {
            throw new BizException("运单 " + waybill.getWaybillNo() + " 已签收，不能修改外转信息");
        }
    }

    private BigDecimal existingFee(Long waybillId) {
        return feeLedger.waybillDirectCosts(List.of(waybillId))
                .getOrDefault(waybillId, Map.of())
                .getOrDefault(FeeLedgerService.TRANSFER_FEE, BigDecimal.ZERO);
    }

    private BigDecimal existingDeliveryFee(Long waybillId) {
        return feeLedger.waybillDirectCosts(List.of(waybillId))
                .getOrDefault(waybillId, Map.of())
                .getOrDefault(FeeLedgerService.TRANSFER_DELIVERY_FEE, BigDecimal.ZERO);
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

    private LocalDateTime parseTime(String value, LocalDateTime fallback) {
        String text = trimToNull(value);
        if (text == null) {
            return fallback;
        }
        try {
            String normalized = text.replace('T', ' ');
            if (normalized.length() == 16) {
                normalized = normalized + ":00";
            }
            return LocalDateTime.parse(normalized, DATE_TIME);
        } catch (Exception ex) {
            throw new BizException("时间格式不正确，应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    private String defaultText(String value, String fallback) {
        String text = trimToNull(value);
        return text == null ? fallback : text;
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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
}
