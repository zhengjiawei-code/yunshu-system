package com.yunshu.modules.pickup.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.entity.BizWaybillLog;
import com.yunshu.modules.operation.mapper.BizWaybillLogMapper;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.pickup.dto.PickupConfirmRequest;
import com.yunshu.modules.pickup.dto.PickupToDispatchRequest;
import com.yunshu.modules.pickup.entity.BizPickupRecord;
import com.yunshu.modules.pickup.mapper.BizPickupRecordMapper;
import com.yunshu.modules.pickup.vo.PickupConfirmVO;
import com.yunshu.modules.pickup.vo.PickupRecordPageVO;
import com.yunshu.modules.pickup.vo.PickupToDispatchVO;
import com.yunshu.modules.system.user.entity.SysUser;
import com.yunshu.modules.system.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 客户提货：确认提货、自提改送货、提货记录查询。
 * 提货成功 = 运单状态 100 到站待提 → 130 已签收，并写 biz_pickup_record + biz_waybill_log。
 * 自提改送货 = 送货方式 2 自提 → 1 送货，状态 100 → 110 到站待送，逐票独立事务。
 */
@Service
@RequiredArgsConstructor
public class PickupService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final int WAIT_PICKUP = WaybillEnums.Status.ARRIVED_WAIT_PICKUP.getCode();

    private static final int WAIT_DELIVERY = WaybillEnums.Status.ARRIVED_WAIT_DELIVERY.getCode();

    private static final int SIGNED = WaybillEnums.Status.SIGNED.getCode();

    private static final int SELF_PICKUP = WaybillEnums.DeliveryMethod.SELF_PICKUP.getCode();

    private static final int DELIVERY = WaybillEnums.DeliveryMethod.DELIVERY.getCode();

    private static final int DIRECT = WaybillEnums.RouteEndType.DIRECT.getCode();

    private static final int REASON_MAX_LEN = 200;

    private final BizWaybillMapper waybillMapper;

    private final BizWaybillLogMapper logMapper;

    private final BizPickupRecordMapper recordMapper;

    private final SysUserMapper userMapper;

    private final PlatformTransactionManager transactionManager;

    private final ObjectMapper objectMapper;

    /**
     * 确认提货（批量，单事务）。
     * 校验：运单可见且未删除、状态均为到站待提、送货方式均为自提、收货人姓名+电话一致。
     */
    @Transactional(rollbackFor = Exception.class)
    public PickupConfirmVO confirm(PickupConfirmRequest request) {
        DataScopeContext context = requireLoginContext();
        if (request == null || request.getWaybillIds() == null || request.getWaybillIds().isEmpty()) {
            throw new BizException("请至少选择一条运单");
        }
        List<Long> ids = distinctIds(request.getWaybillIds());
        String pickupName = trimToNull(request.getPickupName());
        if (pickupName == null) {
            throw new BizException("请输入提货人姓名");
        }
        if (pickupName.length() > 32) {
            throw new BizException("提货人姓名不能超过 32 个字符");
        }
        String idCard = trimToNull(request.getPickupIdCard());
        if (idCard != null && idCard.length() > 32) {
            throw new BizException("身份证号不能超过 32 个字符");
        }
        String remark = trimToNull(request.getPickupRemark());
        if (remark != null && remark.length() > 500) {
            throw new BizException("提货备注不能超过 500 个字符");
        }

        List<BizWaybill> waybills = waybillMapper.selectBatchIds(ids);
        if (waybills.size() != ids.size()) {
            throw new BizException("存在无效、已删除或无权访问的运单");
        }
        List<String> invalidStatus = new ArrayList<>();
        List<String> invalidMode = new ArrayList<>();
        for (BizWaybill waybill : waybills) {
            if (!Objects.equals(waybill.getStatus(), WAIT_PICKUP)) {
                invalidStatus.add(waybill.getWaybillNo());
            }
            if (!Objects.equals(waybill.getDeliveryMethod(), SELF_PICKUP)) {
                invalidMode.add(waybill.getWaybillNo());
            }
        }
        if (!invalidStatus.isEmpty()) {
            throw new BizException("运单 " + String.join(", ", invalidStatus)
                    + " 当前状态不允许提货（需为到站待提）");
        }
        if (!invalidMode.isEmpty()) {
            throw new BizException("运单 " + String.join(", ", invalidMode) + " 非自提运单，不能提货");
        }
        BizWaybill first = waybills.get(0);
        for (BizWaybill waybill : waybills) {
            if (!Objects.equals(waybill.getReceiverName(), first.getReceiverName())
                    || !Objects.equals(waybill.getReceiverPhone(), first.getReceiverPhone())) {
                throw new BizException("所选运单的收货人（姓名+电话）必须一致");
            }
        }

        Long userId = requireUserId(context);
        String operator = operatorName(context);
        LocalDateTime now = LocalDateTime.now();
        int rows = waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                .in("id", ids)
                .eq("status", WAIT_PICKUP)
                .eq("delivery_method", SELF_PICKUP)
                .set("status", SIGNED)
                .set("update_by", userId));
        if (rows != ids.size()) {
            throw new BizException(409, "运单状态已变化，请刷新后重试");
        }

        BizPickupRecord pickupRecord = new BizPickupRecord();
        pickupRecord.setWaybillIds(ids.stream().map(String::valueOf).reduce((a, b) -> a + "," + b).orElse(""));
        pickupRecord.setReceiverName(first.getReceiverName());
        pickupRecord.setReceiverPhone(first.getReceiverPhone());
        pickupRecord.setPickupName(pickupName);
        pickupRecord.setPickupIdCard(idCard);
        pickupRecord.setPickupRemark(remark);
        pickupRecord.setPickupTime(now);
        pickupRecord.setOperatorId(userId);
        pickupRecord.setOperatorName(operator);
        recordMapper.insert(pickupRecord);

        String reason = "提货人：" + pickupName;
        for (BizWaybill waybill : waybills) {
            writeLog(waybill, WaybillEnums.LogAction.PICKUP, reason, WAIT_PICKUP, SIGNED, context, operator);
        }

        PickupConfirmVO vo = new PickupConfirmVO();
        vo.setRecordId(pickupRecord.getId());
        vo.setPickupTime(now);
        vo.setWaybillCount(waybills.size());
        vo.setReceiverName(first.getReceiverName());
        return vo;
    }

    /**
     * 自提改送货（批量，逐票独立事务，单票失败不影响其他票）。
     * 仅到站待提 + 自提 + 直达可改；改为送货，状态进入 110 到站待送，路由与费用不动。
     */
    public PickupToDispatchVO toDispatch(PickupToDispatchRequest request) {
        DataScopeContext context = requireLoginContext();
        if (request == null || request.getWaybillIds() == null || request.getWaybillIds().isEmpty()) {
            throw new BizException("请至少选择一条运单");
        }
        List<Long> ids = distinctIds(request.getWaybillIds());
        String reason = trimToNull(request.getReason());
        if (reason != null && reason.length() > REASON_MAX_LEN) {
            throw new BizException("转换原因不能超过 " + REASON_MAX_LEN + " 个字符");
        }
        String logReason = reason == null ? "自提改送货" : reason;
        String deliveryName = WaybillEnums.DeliveryMethod.labelOf(DELIVERY);
        String operator = operatorName(context);

        List<PickupToDispatchVO.Item> items = new ArrayList<>();
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        for (Long id : ids) {
            PickupToDispatchVO.Item item = new PickupToDispatchVO.Item();
            item.setWaybillId(id);
            try {
                template.executeWithoutResult(status -> {
                    BizWaybill waybill = waybillMapper.selectById(id);
                    if (waybill == null) {
                        throw new BizException("运单不存在或已删除");
                    }
                    item.setWaybillNo(waybill.getWaybillNo());
                    if (!Objects.equals(waybill.getRouteEndType(), DIRECT)) {
                        throw new BizException("非直达路由运单，不能在此改为送货");
                    }
                    if (!Objects.equals(waybill.getDeliveryMethod(), SELF_PICKUP)) {
                        String mode = WaybillEnums.DeliveryMethod.labelOf(waybill.getDeliveryMethod());
                        throw new BizException("送货方式为「" + (mode == null ? "未设置" : mode)
                                + "」，仅自提可改为送货");
                    }
                    if (!Objects.equals(waybill.getStatus(), WAIT_PICKUP)) {
                        throw new BizException("当前状态不允许转换（需为到站待提）");
                    }
                    int rows = waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                            .eq("id", id)
                            .eq("status", WAIT_PICKUP)
                            .eq("delivery_method", SELF_PICKUP)
                            .set("delivery_method", DELIVERY)
                            .set("status", WAIT_DELIVERY)
                            .set("update_by", requireUserId(context)));
                    if (rows == 0) {
                        throw new BizException(409, "运单状态已变化，请刷新后重试");
                    }
                    writeLog(waybill, WaybillEnums.LogAction.PICKUP_TO_DELIVERY, logReason,
                            WAIT_PICKUP, WAIT_DELIVERY, context, operator);
                });
                item.setSuccess(true);
                item.setMessage("已改为" + deliveryName);
            } catch (BizException ex) {
                item.setSuccess(false);
                item.setMessage(ex.getMessage());
            } catch (Exception ex) {
                item.setSuccess(false);
                item.setMessage("系统错误：" + ex.getMessage());
            }
            items.add(item);
        }

        int success = (int) items.stream().filter(PickupToDispatchVO.Item::isSuccess).count();
        PickupToDispatchVO vo = new PickupToDispatchVO();
        vo.setSuccessCount(success);
        vo.setFailCount(items.size() - success);
        vo.setItems(items);
        return vo;
    }

    /** 提货记录列表（追溯）；数据权限由拦截器追加 dept_id */
    public PickupRecordPageVO records(int page, int pageSize, String receiverName, String pickupName,
                                      LocalDateTime startTime, LocalDateTime endTime, Long deptId) {
        int pageNum = page < 1 ? 1 : page;
        int size = pageSize < 1 ? 20 : Math.min(pageSize, MAX_PAGE_SIZE);
        var wrapper = Wrappers.<BizPickupRecord>lambdaQuery();
        if (StringUtils.hasText(receiverName)) {
            wrapper.like(BizPickupRecord::getReceiverName, receiverName.trim());
        }
        if (StringUtils.hasText(pickupName)) {
            wrapper.like(BizPickupRecord::getPickupName, pickupName.trim());
        }
        if (startTime != null) {
            wrapper.ge(BizPickupRecord::getPickupTime, startTime);
        }
        if (endTime != null) {
            wrapper.le(BizPickupRecord::getPickupTime, endTime);
        }
        if (deptId != null) {
            wrapper.eq(BizPickupRecord::getDeptId, deptId);
        }
        wrapper.orderByDesc(BizPickupRecord::getPickupTime).orderByDesc(BizPickupRecord::getId);

        var result = recordMapper.selectPage(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(pageNum, size), wrapper);
        PickupRecordPageVO vo = new PickupRecordPageVO();
        vo.setData(result.getRecords());
        vo.setTotal(result.getTotal());
        vo.setPage(pageNum);
        vo.setPageSize(size);
        return vo;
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

    private List<Long> distinctIds(List<Long> waybillIds) {
        Set<Long> unique = new LinkedHashSet<>();
        for (Long id : waybillIds) {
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
