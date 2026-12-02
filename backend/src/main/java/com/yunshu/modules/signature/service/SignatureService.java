package com.yunshu.modules.signature.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.delivery.constant.DeliveryEnums;
import com.yunshu.modules.delivery.dto.DispatchSignRequest;
import com.yunshu.modules.delivery.entity.BizDispatch;
import com.yunshu.modules.delivery.entity.BizDispatchItem;
import com.yunshu.modules.delivery.mapper.BizDispatchItemMapper;
import com.yunshu.modules.delivery.mapper.BizDispatchMapper;
import com.yunshu.modules.delivery.service.DispatchService;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.entity.BizWaybillLog;
import com.yunshu.modules.operation.mapper.BizWaybillLogMapper;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.pickup.dto.PickupConfirmRequest;
import com.yunshu.modules.pickup.entity.BizPickupRecord;
import com.yunshu.modules.pickup.mapper.BizPickupRecordMapper;
import com.yunshu.modules.pickup.service.PickupService;
import com.yunshu.modules.signature.constant.SignatureEnums;
import com.yunshu.modules.signature.dto.CancelApplyRequest;
import com.yunshu.modules.signature.dto.CancelApproveRequest;
import com.yunshu.modules.signature.dto.CancelRevokeRequest;
import com.yunshu.modules.signature.dto.SignatureSignRequest;
import com.yunshu.modules.signature.entity.BizSignCancelApply;
import com.yunshu.modules.signature.mapper.BizSignCancelApplyMapper;
import com.yunshu.modules.signature.mapper.SignApplySeqMapper;
import com.yunshu.modules.signature.vo.CancelApplyResultVO;
import com.yunshu.modules.signature.vo.CancelApproveVO;
import com.yunshu.modules.signature.vo.SignatureSignVO;
import com.yunshu.modules.system.user.entity.SysUser;
import com.yunshu.modules.system.user.mapper.SysUserMapper;
import com.yunshu.modules.transfer.constant.TransferEnums;
import com.yunshu.modules.transfer.dto.TransferOutSignRequest;
import com.yunshu.modules.transfer.entity.BizTransferRecord;
import com.yunshu.modules.transfer.mapper.BizTransferRecordMapper;
import com.yunshu.modules.transfer.service.TransferOutService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 签收管理：统一签收入口、取消签收申请、审批与撤销。
 * 签收按运单状态分流到提货/派送/外转三套既有服务，校验与回写口径完全复用；
 * 取消审批通过后回滚运单与对应子记录状态，保证可以再次签收。
 */
@Service
@RequiredArgsConstructor
public class SignatureService {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final int MAX_REASON = 500;

    private final BizWaybillMapper waybillMapper;
    private final BizWaybillLogMapper logMapper;
    private final BizSignCancelApplyMapper applyMapper;
    private final SignApplySeqMapper seqMapper;
    private final BizDispatchMapper dispatchMapper;
    private final BizDispatchItemMapper dispatchItemMapper;
    private final BizTransferRecordMapper transferRecordMapper;
    private final BizPickupRecordMapper pickupRecordMapper;
    private final SysUserMapper userMapper;
    private final PickupService pickupService;
    private final DispatchService dispatchService;
    private final TransferOutService transferOutService;
    private final ObjectMapper objectMapper;

    /* ============================================================
       签收
       ============================================================ */

    @Transactional(rollbackFor = Exception.class)
    public SignatureSignVO sign(SignatureSignRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);
        String signName = trimToNull(request.getSignName());
        if (signName == null) {
            throw new BizException("请输入签收人姓名");
        }
        if (signName.length() > 32) {
            throw new BizException("签收人姓名不能超过 32 个字符");
        }
        String idCard = trimToNull(request.getSignIdCard());
        if (idCard != null && idCard.length() > 32) {
            throw new BizException("身份证号不能超过 32 个字符");
        }
        String remark = trimToNull(request.getSignRemark());
        if (remark != null && remark.length() > 500) {
            throw new BizException("签收备注不能超过 500 个字符");
        }

        List<Long> ids = distinctIds(request.getWaybillIds());
        List<BizWaybill> waybills = waybillMapper.selectBatchIds(ids);
        if (waybills.size() != ids.size()) {
            throw new BizException("存在无效、已删除或无权访问的运单");
        }
        List<String> invalid = new ArrayList<>();
        for (BizWaybill waybill : waybills) {
            if (!SignatureEnums.SIGNABLE_STATUS.contains(waybill.getStatus())) {
                invalid.add(waybill.getWaybillNo());
            }
        }
        if (!invalid.isEmpty()) {
            throw new BizException("运单 " + String.join(", ", invalid)
                    + " 当前状态不允许签收（需为到站待提/到站待送/到站待转）");
        }

        Map<Integer, List<Long>> groups = new LinkedHashMap<>();
        for (BizWaybill waybill : waybills) {
            groups.computeIfAbsent(waybill.getStatus(), key -> new ArrayList<>()).add(waybill.getId());
        }
        LocalDateTime now = LocalDateTime.now();

        if (groups.containsKey(SignatureEnums.ARRIVED_WAIT_PICKUP)) {
            PickupConfirmRequest pickup = new PickupConfirmRequest();
            pickup.setWaybillIds(groups.get(SignatureEnums.ARRIVED_WAIT_PICKUP));
            pickup.setPickupName(signName);
            pickup.setPickupIdCard(idCard);
            pickup.setPickupRemark(remark);
            pickupService.confirm(pickup);
        }
        if (groups.containsKey(SignatureEnums.ARRIVED_WAIT_DELIVERY)) {
            DispatchSignRequest dispatch = new DispatchSignRequest();
            dispatch.setWaybillIds(groups.get(SignatureEnums.ARRIVED_WAIT_DELIVERY));
            dispatch.setSignName(signName);
            dispatch.setSignIdCard(idCard);
            dispatch.setSignRemark(remark);
            dispatchService.sign(dispatch);
        }
        if (groups.containsKey(SignatureEnums.ARRIVED_WAIT_TRANSFER)) {
            TransferOutSignRequest transfer = new TransferOutSignRequest();
            transfer.setWaybillIds(groups.get(SignatureEnums.ARRIVED_WAIT_TRANSFER));
            transfer.setSignName(signName);
            transfer.setSignIdCard(idCard);
            transfer.setSignRemark(remark);
            transfer.setSignTime(now.format(DATE_TIME));
            transferOutService.sign(transfer);
        }

        for (Map.Entry<Integer, List<Long>> entry : groups.entrySet()) {
            waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                    .in("id", entry.getValue())
                    .set("sign_name", signName)
                    .set("sign_time", now)
                    .set("sign_before_status", entry.getKey())
                    .set("update_by", userId));
        }

        SignatureSignVO vo = new SignatureSignVO();
        vo.setSignName(signName);
        vo.setSignTime(now);
        vo.setWaybillCount(ids.size());
        vo.setReceiverName(waybills.get(0).getReceiverName());
        vo.setWaybillNos(waybills.stream().map(BizWaybill::getWaybillNo).toList());
        return vo;
    }

    /* ============================================================
       取消签收申请
       ============================================================ */

    @Transactional(rollbackFor = Exception.class)
    public CancelApplyResultVO applyCancel(CancelApplyRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);
        String reason = trimToNull(request.getApplyReason());
        if (reason == null) {
            throw new BizException("取消原因不能为空");
        }
        if (reason.length() > MAX_REASON) {
            throw new BizException("取消原因不能超过 500 个字符");
        }
        List<Long> ids = distinctIds(request.getWaybillIds());

        List<BizWaybill> waybills = waybillMapper.selectList(new QueryWrapper<BizWaybill>()
                .in("id", ids)
                .last("FOR UPDATE"));
        if (waybills.size() != ids.size()) {
            throw new BizException("存在无效、已删除或无权访问的运单");
        }
        List<String> notSigned = new ArrayList<>();
        for (BizWaybill waybill : waybills) {
            if (!Objects.equals(waybill.getStatus(), SignatureEnums.SIGNED)) {
                notSigned.add(waybill.getWaybillNo());
            }
        }
        if (!notSigned.isEmpty()) {
            throw new BizException("运单 " + String.join(", ", notSigned) + " 未签收，无法申请取消");
        }

        Long pending = applyMapper.selectCount(new QueryWrapper<BizSignCancelApply>()
                .in("waybill_id", ids)
                .eq("approve_status", SignatureEnums.ApproveStatus.PENDING.getCode()));
        if (pending != null && pending > 0) {
            throw new BizException("所选运单中存在审批中的取消申请，请勿重复申请");
        }

        String seqDate = LocalDateTime.now().format(DAY);
        String prefix = "SQ" + seqDate;
        int floor = maxExistingSeq(prefix) + 1;
        seqMapper.ensureRow(seqDate);

        LocalDateTime now = LocalDateTime.now();
        CancelApplyResultVO result = new CancelApplyResultVO();
        result.setCount(waybills.size());
        for (BizWaybill waybill : waybills) {
            seqMapper.increment(seqDate, floor);
            Integer seq = seqMapper.current(seqDate);
            int value = seq == null ? floor : seq;

            BizSignCancelApply apply = new BizSignCancelApply();
            apply.setApplyNo(prefix + String.format("%03d", value));
            apply.setWaybillId(waybill.getId());
            apply.setWaybillNo(waybill.getWaybillNo());
            apply.setBeforeStatus(resolveBeforeStatus(waybill));
            apply.setApplyReason(reason);
            apply.setApplyUserId(userId);
            apply.setApplyUserName(operator);
            apply.setApplyTime(now);
            apply.setApproveStatus(SignatureEnums.ApproveStatus.PENDING.getCode());
            apply.setDeptId(waybill.getDeptId());
            apply.setCreateBy(userId);
            apply.setCreateTime(now);
            apply.setUpdateBy(userId);
            apply.setUpdateTime(now);
            applyMapper.insert(apply);
            result.getApplyNos().add(apply.getApplyNo());
        }
        return result;
    }

    private Integer resolveBeforeStatus(BizWaybill waybill) {
        if (SignatureEnums.SIGNABLE_STATUS.contains(waybill.getSignBeforeStatus())) {
            return waybill.getSignBeforeStatus();
        }
        if (Objects.equals(waybill.getRouteEndType(), WaybillEnums.RouteEndType.TRANSFER.getCode())) {
            return SignatureEnums.ARRIVED_WAIT_TRANSFER;
        }
        if (Objects.equals(waybill.getDeliveryMethod(), WaybillEnums.DeliveryMethod.SELF_PICKUP.getCode())) {
            return SignatureEnums.ARRIVED_WAIT_PICKUP;
        }
        return SignatureEnums.ARRIVED_WAIT_DELIVERY;
    }

    private int maxExistingSeq(String prefix) {
        return DataScopeContext.runAsSystem(() -> {
            List<BizSignCancelApply> rows = applyMapper.selectList(new QueryWrapper<BizSignCancelApply>()
                    .select("apply_no")
                    .likeRight("apply_no", prefix));
            int max = 0;
            for (BizSignCancelApply row : rows) {
                String no = row.getApplyNo();
                if (no == null || no.length() <= prefix.length()) {
                    continue;
                }
                try {
                    max = Math.max(max, Integer.parseInt(no.substring(prefix.length())));
                } catch (NumberFormatException ignored) {
                    // 忽略异常历史号
                }
            }
            return max;
        });
    }

    /* ============================================================
       审批 / 撤销
       ============================================================ */

    @Transactional(rollbackFor = Exception.class)
    public CancelApproveVO approve(CancelApproveRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);
        Integer result = request.getApproveResult();
        if (result == null || (result != 1 && result != 2)) {
            throw new BizException("审批结论必须是 1(通过) 或 2(驳回)");
        }
        String remark = trimToNull(request.getApproveRemark());
        if (result == 2 && remark == null) {
            throw new BizException("驳回审批时必须填写审批意见");
        }
        if (remark != null && remark.length() > 500) {
            throw new BizException("审批意见不能超过 500 个字符");
        }
        List<Long> ids = distinctIds(request.getApplyIds());
        List<BizSignCancelApply> applies = applyMapper.selectList(new QueryWrapper<BizSignCancelApply>()
                .in("id", ids)
                .eq("approve_status", SignatureEnums.ApproveStatus.PENDING.getCode())
                .last("FOR UPDATE"));
        if (applies.isEmpty()) {
            throw new BizException("所选申请单不存在或已处理");
        }
        if (applies.size() != ids.size()) {
            throw new BizException("部分申请单不存在或已处理，请刷新后重试");
        }

        LocalDateTime now = LocalDateTime.now();
        CancelApproveVO vo = new CancelApproveVO();
        for (BizSignCancelApply apply : applies) {
            apply.setApproveStatus(result);
            apply.setApproveUserId(userId);
            apply.setApproveUserName(operator);
            apply.setApproveTime(now);
            apply.setApproveRemark(remark);
            apply.setUpdateBy(userId);
            apply.setUpdateTime(now);

            String tip = null;
            if (result == 1) {
                BizWaybill waybill = waybillMapper.selectById(apply.getWaybillId());
                if (waybill == null) {
                    tip = "运单不存在或已删除，请人工核实处理";
                } else {
                    Integer before = apply.getBeforeStatus();
                    if (!SignatureEnums.SIGNABLE_STATUS.contains(before)) {
                        tip = "签收前状态异常，运单保持已签收，请人工核实处理";
                    } else {
                        rollbackWaybill(waybill, before, userId);
                        writeLog(waybill, SignatureEnums.SIGNED, before, userId, operator, context,
                                "取消签收（审批通过）");
                    }
                }
                apply.setApproveTip(tip);
            }
            applyMapper.updateById(apply);

            CancelApproveVO.Item item = new CancelApproveVO.Item();
            item.setApplyNo(apply.getApplyNo());
            item.setApproveResult(result);
            item.setApproveText(SignatureEnums.ApproveStatus.labelOf(result));
            item.setApproveTip(tip);
            vo.getItems().add(item);
            vo.setSuccessCount(vo.getSuccessCount() + 1);
        }
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> revoke(CancelRevokeRequest request) {
        DataScopeContext context = requireLoginContext();
        Long userId = requireUserId(context);
        String operator = operatorName(context);
        BizSignCancelApply apply = applyMapper.selectOne(new QueryWrapper<BizSignCancelApply>()
                .eq("id", request.getApplyId())
                .eq("approve_status", SignatureEnums.ApproveStatus.PENDING.getCode())
                .last("FOR UPDATE"));
        if (apply == null) {
            throw new BizException("申请单不存在或已处理，无法撤销");
        }
        apply.setApproveStatus(SignatureEnums.ApproveStatus.REVOKED.getCode());
        apply.setApproveUserId(userId);
        apply.setApproveUserName(operator);
        apply.setApproveTime(LocalDateTime.now());
        apply.setUpdateBy(userId);
        applyMapper.updateById(apply);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("applyNo", apply.getApplyNo());
        result.put("approveText", SignatureEnums.ApproveStatus.REVOKED.getLabel());
        return result;
    }

    /** 审批通过：运单回滚到签收前状态，并回滚派送/外转子记录，保证可再次签收。 */
    private void rollbackWaybill(BizWaybill waybill, int beforeStatus, Long userId) {
        if (beforeStatus == SignatureEnums.ARRIVED_WAIT_PICKUP) {
            rollbackPickup(waybill.getId());
        } else if (beforeStatus == SignatureEnums.ARRIVED_WAIT_DELIVERY) {
            rollbackDispatch(waybill.getId(), userId);
        } else if (beforeStatus == SignatureEnums.ARRIVED_WAIT_TRANSFER) {
            rollbackTransfer(waybill.getId(), userId);
        }
        UpdateWrapper<BizWaybill> update = new UpdateWrapper<BizWaybill>()
                .eq("id", waybill.getId())
                .eq("status", SignatureEnums.SIGNED)
                .set("status", beforeStatus)
                .set("sign_name", null)
                .set("sign_time", null)
                .set("sign_before_status", null)
                .set("update_by", userId);
        if (beforeStatus == SignatureEnums.ARRIVED_WAIT_DELIVERY) {
            update.set("dispatch_status", DeliveryEnums.DispatchStatus.SHIPPING.getCode());
        } else if (beforeStatus == SignatureEnums.ARRIVED_WAIT_TRANSFER) {
            update.set("transfer_status", TransferEnums.TransferStatus.TRANSFERRED.getCode());
        }
        int rows = waybillMapper.update(null, update);
        if (rows == 0) {
            throw new BizException(409, "运单状态已变化，请刷新后重试");
        }
    }

    /** 取消自提签收：从提货记录中移除该运单；记录为空则删除，避免再次签收时轨迹出现重复签收节点。 */
    private void rollbackPickup(Long waybillId) {
        List<BizPickupRecord> records = pickupRecordMapper.selectList(new QueryWrapper<BizPickupRecord>()
                .apply("FIND_IN_SET({0}, waybill_ids)", waybillId)
                .orderByDesc("id"));
        for (BizPickupRecord record : records) {
            List<Long> remaining = new ArrayList<>();
            if (record.getWaybillIds() != null) {
                for (String part : record.getWaybillIds().split(",")) {
                    String value = part.trim();
                    if (value.isEmpty()) {
                        continue;
                    }
                    try {
                        Long id = Long.valueOf(value);
                        if (!Objects.equals(id, waybillId)) {
                            remaining.add(id);
                        }
                    } catch (NumberFormatException ignored) {
                        // 忽略异常历史值
                    }
                }
            }
            if (remaining.isEmpty()) {
                pickupRecordMapper.deleteById(record.getId());
            } else {
                pickupRecordMapper.update(null, new UpdateWrapper<BizPickupRecord>()
                        .eq("id", record.getId())
                        .set("waybill_ids", remaining.stream().map(String::valueOf).reduce((a, b) -> a + "," + b).orElse("")));
            }
        }
    }

    private void rollbackDispatch(Long waybillId, Long userId) {
        List<BizDispatchItem> items = dispatchItemMapper.selectList(new QueryWrapper<BizDispatchItem>()
                .eq("waybill_id", waybillId)
                .eq("item_status", DeliveryEnums.ItemStatus.SIGNED.getCode()));
        if (items.isEmpty()) {
            waybillMapper.update(null, new UpdateWrapper<BizWaybill>()
                    .eq("id", waybillId)
                    .set("dispatch_status", DeliveryEnums.DispatchStatus.WAITING.getCode()));
            return;
        }
        dispatchItemMapper.update(null, new UpdateWrapper<BizDispatchItem>()
                .eq("waybill_id", waybillId)
                .eq("item_status", DeliveryEnums.ItemStatus.SIGNED.getCode())
                .set("item_status", DeliveryEnums.ItemStatus.SHIPPING.getCode())
                .set("sign_name", null)
                .set("sign_time", null)
                .set("sign_id_card", null)
                .set("sign_remark", null)
                .set("update_by", userId));
        for (BizDispatchItem item : items) {
            BizDispatch dispatch = item.getDispatchId() == null ? null : dispatchMapper.selectById(item.getDispatchId());
            if (dispatch != null && Objects.equals(dispatch.getTaskStatus(), DeliveryEnums.TaskStatus.FINISHED.getCode())) {
                dispatchMapper.update(null, new UpdateWrapper<BizDispatch>()
                        .eq("id", dispatch.getId())
                        .set("task_status", DeliveryEnums.TaskStatus.SHIPPING.getCode())
                        .set("finish_time", null)
                        .set("update_by", userId));
            }
        }
    }

    private void rollbackTransfer(Long waybillId, Long userId) {
        transferRecordMapper.update(null, new UpdateWrapper<BizTransferRecord>()
                .eq("waybill_id", waybillId)
                .eq("record_status", TransferEnums.RecordStatus.SIGNED.getCode())
                .set("record_status", TransferEnums.RecordStatus.TRANSFERRED.getCode())
                .set("sign_name", null)
                .set("sign_time", null)
                .set("sign_id_card", null)
                .set("sign_remark", null)
                .set("update_by", userId));
    }

    private void writeLog(BizWaybill waybill, int beforeStatus, int afterStatus, Long userId,
                          String operator, DataScopeContext context, String reason) {
        BizWaybillLog log = new BizWaybillLog();
        log.setWaybillId(waybill.getId());
        log.setWaybillNo(waybill.getWaybillNo());
        log.setActionType(WaybillEnums.LogAction.CANCEL_SIGN_APPROVE.getCode());
        log.setBeforeSnapshot(snapshot(waybill, beforeStatus));
        log.setAfterSnapshot(snapshot(waybill, afterStatus));
        log.setReason(reason);
        log.setAuditStatus(0);
        log.setOperatorId(userId);
        log.setOperatorName(operator);
        log.setDeptId(context.getDeptId() != null ? context.getDeptId() : waybill.getDeptId());
        logMapper.insert(log);
    }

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

    /* ============================================================
       公共
       ============================================================ */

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

    private List<Long> distinctIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BizException("请至少选择一条运单");
        }
        LinkedHashSet<Long> set = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id != null) {
                set.add(id);
            }
        }
        if (set.isEmpty()) {
            throw new BizException("请至少选择一条运单");
        }
        return new ArrayList<>(set);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
