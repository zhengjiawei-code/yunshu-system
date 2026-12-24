package com.yunshu.modules.finance.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.constant.FinanceEnums;
import com.yunshu.modules.finance.constant.FinanceEnums.VerifyTab;
import com.yunshu.modules.finance.dto.StartVerificationRequest;
import com.yunshu.modules.finance.entity.BizVerificationBill;
import com.yunshu.modules.finance.entity.BizVerificationItem;
import com.yunshu.modules.finance.entity.BizVerificationOplog;
import com.yunshu.modules.finance.entity.SysPayChannel;
import com.yunshu.modules.finance.mapper.BizVerificationBillMapper;
import com.yunshu.modules.finance.mapper.BizVerificationItemMapper;
import com.yunshu.modules.finance.mapper.BizVerificationOplogMapper;
import com.yunshu.modules.finance.mapper.SysPayChannelMapper;
import com.yunshu.modules.finance.mapper.VerificationSourceMapper;
import com.yunshu.modules.finance.vo.BillDetailVO;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 发起核销：一张账单承载多张单据；单事务整单原子；锁源单据行后复算可核余额。
 * 只改变核销进度，不修改运单/车次/子车次费用金额。
 */
@Service
@RequiredArgsConstructor
public class VerificationService {

    private final VerificationSourceMapper sourceMapper;
    private final BizVerificationBillMapper billMapper;
    private final BizVerificationItemMapper itemMapper;
    private final BizVerificationOplogMapper oplogMapper;
    private final SysPayChannelMapper channelMapper;
    private final FinanceNoGenerator noGenerator;
    private final VerificationTotalsService totalsService;
    private final ObjectMapper objectMapper;

    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public BillDetailVO start(StartVerificationRequest request, String idemKey) {
        DataScopeContext context = DataScopeContext.require("发起核销");
        VerifyTab tab = VerifyTab.of(request.getTab());
        validateHeader(request, tab);
        if (StringUtils.hasText(idemKey)) {
            BizVerificationOplog exists = oplogMapper.selectOne(new QueryWrapper<BizVerificationOplog>()
                    .eq("idem_key", idemKey).last("limit 1"));
            if (exists != null && exists.getBillId() != null) {
                return detail(exists.getBillId());
            }
        }

        List<StartVerificationRequest.Item> items = request.getItems();
        Set<Long> sourceIds = new HashSet<>();
        Long billDept = null;
        for (StartVerificationRequest.Item item : items) {
            int expectedType = "waybill".equals(tab.getEntity()) ? 1 : "trip".equals(tab.getEntity()) ? 2 : 3;
            if (item.getSourceType() == null || item.getSourceType() != expectedType) {
                throw new BizException(400, "来源单据类型与当前 Tab 不匹配");
            }
            if (!tab.getCodes().contains(item.getFeeCode())) {
                throw new BizException(400, "费用项 " + item.getFeeCode() + " 不属于当前 Tab");
            }
            if (item.getActualAmount() == null || item.getActualAmount().signum() <= 0) {
                throw new BizException(400, "核销金额必须大于 0");
            }
            sourceIds.add(item.getSourceId());
        }
        if (sourceIds.size() > FinanceEnums.MAX_BATCH) {
            throw new BizException(400, "单批最多核销 " + FinanceEnums.MAX_BATCH + " 张单据");
        }

        // 锁源单据：按来源单据升序，避免并发死锁
        List<StartVerificationRequest.Item> ordered = new ArrayList<>(items);
        ordered.sort(Comparator.comparing(StartVerificationRequest.Item::getSourceType)
                .thenComparing(StartVerificationRequest.Item::getSourceId)
                .thenComparing(StartVerificationRequest.Item::getFeeCode));

        Map<String, Map<String, Object>> lockedSources = new LinkedHashMap<>();
        for (StartVerificationRequest.Item item : ordered) {
            String sourceKey = item.getSourceType() + ":" + item.getSourceId();
            if (lockedSources.containsKey(sourceKey)) {
                continue;
            }
            Map<String, Object> source = lockSource(tab, item);
            if (source == null) {
                throw new BizException(400, "来源单据不存在或已删除：" + item.getSourceNo());
            }
            Long sourceDept = longValue(source.get("dept_id"));
            if (sourceDept == null) {
                throw new BizException(400, "来源单据缺少归属机构：" + item.getSourceNo());
            }
            if ("waybill".equals(tab.getEntity())) {
                Integer sourceStatus = intValue(source.get("status"));
                if (sourceStatus != null && sourceStatus == WaybillEnums.Status.VOIDED.getCode()) {
                    throw new BizException(400, "运单已作废，不能核销");
                }
            }
            if (billDept == null) {
                billDept = sourceDept;
            } else if (!billDept.equals(sourceDept)) {
                throw new BizException(400, "不支持跨机构混选，请按机构分别发起核销");
            }
            lockedSources.put(sourceKey, source);
        }
        if (billDept == null) {
            billDept = context.getDeptId();
        }

        List<BizVerificationItem> toInsert = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        LocalDateTime now = LocalDateTime.now();
        String operator = StringUtils.hasText(context.getUsername()) ? context.getUsername() : "系统";

        for (StartVerificationRequest.Item item : ordered) {
            Map<String, Object> source = lockedSources.get(item.getSourceType() + ":" + item.getSourceId());
            FeeSource fee = resolveFee(tab, item, source);
            Map<String, Object> occupied = sourceMapper.sumOccupied(
                    item.getSourceType(), item.getSourceId(), item.getFeeCode());
            BigDecimal verifiedBefore = decimal(occupied == null ? null : occupied.get("verified"));
            BigDecimal pendingBefore = decimal(occupied == null ? null : occupied.get("pending"));
            BigDecimal remaining = fee.amount.subtract(verifiedBefore).subtract(pendingBefore);
            if (remaining.signum() < 0) {
                remaining = BigDecimal.ZERO;
            }
            if (item.getActualAmount().compareTo(remaining) > 0) {
                throw new BizException(400, "「" + item.getSourceNo() + " · " + FinanceEnums.feeName(item.getFeeCode())
                        + "」可核金额不足，当前可核 " + remaining.stripTrailingZeros().toPlainString() + " 元");
            }
            int sign = tab.signOf(item.getFeeCode());
            BigDecimal signedActual = sign == 2 ? item.getActualAmount().negate() : item.getActualAmount();
            total = total.add(signedActual);

            // 来源快照以锁定的源单据为准，避免前端伪造
            String sourceNo = item.getSourceNo();
            String customerName = item.getCustomerName();
            Integer sourceStatus = item.getSourceStatus();
            Long destDeptId = item.getDestDeptId();
            String destDeptName = item.getDestDeptName();
            Long tripDestId = item.getTripDestId();
            if ("waybill".equals(tab.getEntity())) {
                sourceNo = str(source.get("waybill_no"));
                customerName = str(source.get("customer_name"));
                sourceStatus = intValue(source.get("status"));
            } else if ("trip".equals(tab.getEntity())) {
                sourceNo = str(source.get("trip_no"));
                sourceStatus = intValue(source.get("trip_status"));
            } else {
                sourceNo = str(source.get("sub_trip_no"));
                sourceStatus = intValue(source.get("sub_status"));
                destDeptId = longValue(source.get("dest_dept_id"));
                destDeptName = str(source.get("dest_dept_name"));
                tripDestId = item.getSourceId();
                customerName = destDeptName;
            }

            BizVerificationItem row = new BizVerificationItem();
            row.setFeeId(fee.feeId);
            row.setSourceType(item.getSourceType());
            row.setSourceId(item.getSourceId());
            row.setSourceNo(sourceNo);
            row.setTripDestId(tripDestId);
            row.setDestDeptId(destDeptId);
            row.setDestDeptName(destDeptName);
            row.setDeptId(billDept);
            row.setCustomerId(item.getCustomerId());
            row.setCustomerName(customerName);
            row.setSourceStatus(sourceStatus);
            row.setSourceStatusName(item.getSourceStatusName());
            row.setFeeCode(item.getFeeCode());
            row.setFeeName(FinanceEnums.feeName(item.getFeeCode()));
            row.setFeeCategory(FinanceEnums.feeCategory(item.getFeeCode()));
            row.setSign(sign);
            row.setFeeAmount(fee.amount);
            row.setVerifiedBefore(verifiedBefore);
            row.setPendingBefore(pendingBefore);
            row.setActualAmount(item.getActualAmount());
            row.setVerifyTime(now);
            row.setVerifyByName(operator);
            toInsert.add(row);
        }

        if (tab.getDirection() == FinanceEnums.DIRECTION_PAY) {
            total = total.negate();
        }
        if (total.signum() != 0) {
            int expectedDirection = tab.getDirection();
            int actualDirection = total.signum() > 0 ? FinanceEnums.DIRECTION_RECEIVE : FinanceEnums.DIRECTION_PAY;
            if (actualDirection != expectedDirection) {
                throw new BizException(400, "核销净额方向与核销类型不符");
            }
        }
        Long channelId = request.getPayChannelId();
        SysPayChannel channel = null;
        if (total.signum() != 0) {
            if (channelId == null) {
                throw new BizException(400, "核销净额不为 0 时必须选择收支方式");
            }
            channel = validateChannel(channelId, tab.getDirection());
        } else if (channelId != null) {
            channel = validateChannel(channelId, tab.getDirection());
        }
        if (!StringUtils.hasText(request.getCounterpartyName())) {
            throw new BizException(400, "请填写对手方名称");
        }

        BizVerificationBill bill = new BizVerificationBill();
        bill.setBillNo(noGenerator.next("SOA"));
        bill.setDeptId(billDept);
        bill.setBillType(tab.getBillType());
        bill.setBusinessType(tab.getBusinessType());
        bill.setPayDirection(total.signum() > 0 ? FinanceEnums.DIRECTION_RECEIVE
                : total.signum() < 0 ? FinanceEnums.DIRECTION_PAY : FinanceEnums.DIRECTION_NONE);
        bill.setTotalAmount(total);
        bill.setNetAmount(total);
        bill.setGrossReceivable(BigDecimal.ZERO);
        bill.setGrossPayable(BigDecimal.ZERO);
        bill.setCounterpartyName(request.getCounterpartyName().trim());
        bill.setCounterpartyPhone(request.getCounterpartyPhone());
        bill.setCounterpartyRole(request.getCounterpartyRole());
        bill.setAgentName(request.getAgentName());
        bill.setAuditStatus(FinanceEnums.AUDIT_PENDING);
        bill.setSettleStatus(FinanceEnums.SETTLE_NONE);
        if (channel != null) {
            bill.setPayChannelId(channel.getId());
            bill.setPayChannelType(channel.getChannelType());
            bill.setPayChannelName(channel.getChannelName());
            bill.setAccountName(channel.getAccountName());
            bill.setBankName(channel.getBankName());
            bill.setAccountNo(channel.getAccountNo());
        }
        bill.setSummary(request.getSummary().trim());
        bill.setItemCount(toInsert.size());
        bill.setVerifyMode(FinanceEnums.VERIFY_MODE_MANUAL);
        bill.setVerifyTime(now);
        bill.setVerifyBy(context.getUserId());
        bill.setVerifyByName(operator);
        billMapper.insert(bill);

        for (BizVerificationItem row : toInsert) {
            row.setBillId(bill.getId());
            itemMapper.insert(row);
        }

        BizVerificationOplog log = new BizVerificationOplog();
        log.setBillNo(bill.getBillNo());
        log.setBillId(bill.getId());
        log.setAction(FinanceEnums.OP_START);
        log.setOperatorId(context.getUserId());
        log.setOperatorName(operator);
        log.setOpTime(now);
        log.setAmount(total);
        log.setBillTotal(total);
        log.setItemSnapshot(snapshot(toInsert));
        log.setRemark("发起核销，生成账单");
        log.setIdemKey(StringUtils.hasText(idemKey) ? idemKey : null);
        log.setDeptId(billDept);
        log.setCreateBy(context.getUserId());
        oplogMapper.insert(log);

        totalsService.refreshBill(bill.getId());

        return detail(bill.getId());
    }

    private void validateHeader(StartVerificationRequest request, VerifyTab tab) {
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new BizException(400, "请至少勾选一个费用项");
        }
        if (!StringUtils.hasText(request.getSummary())) {
            throw new BizException(400, "请填写摘要");
        }
        if (request.getSummary().trim().length() > 200) {
            throw new BizException(400, "摘要不能超过 200 字");
        }
        if (request.getTab() == null) {
            throw new BizException(400, "缺少核销 Tab");
        }
        if (tab == null) {
            throw new BizException(400, "核销 Tab 非法");
        }
    }

    private Map<String, Object> lockSource(VerifyTab tab, StartVerificationRequest.Item item) {
        return switch (tab.getEntity()) {
            case "trip" -> sourceMapper.lockTrip(item.getSourceId());
            case "dest" -> sourceMapper.lockTripDest(item.getSourceId());
            default -> sourceMapper.lockWaybill(item.getSourceId());
        };
    }

    /** 取费用金额与费用行 ID；收入/返款/代收走运单字段，成本走运单/车次/子车次字段或费用事实行 */
    private FeeSource resolveFee(VerifyTab tab, StartVerificationRequest.Item item, Map<String, Object> source) {
        String code = item.getFeeCode();
        FeeSource result = new FeeSource();
        switch (code) {
            case "INC01" -> result.amount = decimal(source.get("prepaid_fee"));
            case "INC02" -> result.amount = decimal(source.get("collect_fee"));
            case "INC03" -> result.amount = decimal(source.get("return_fee"));
            case "INC04" -> result.amount = decimal(source.get("monthly_fee"));
            case "FEE0024", "FEE0025", "FEE0029" -> {
                Map<String, Object> fee = sourceMapper.lockWaybillFee(item.getSourceId(), code);
                result.amount = fee == null ? BigDecimal.ZERO : decimal(fee.get("amount"));
                result.feeId = fee == null ? null : longValue(fee.get("id"));
            }
            case "FEE0010", "FEE0011", "FEE0013" -> {
                Map<String, Object> fee = sourceMapper.lockTripFee(item.getSourceId(), code);
                result.amount = fee == null ? BigDecimal.ZERO : decimal(fee.get("amount"));
                result.feeId = fee == null ? null : longValue(fee.get("id"));
            }
            case "FEE0012", "FEE0019", "FEE0020" -> {
                Map<String, Object> fee = sourceMapper.lockDestFee(item.getSourceId(), code);
                result.amount = fee == null ? BigDecimal.ZERO : decimal(fee.get("amount"));
                result.feeId = fee == null ? null : longValue(fee.get("id"));
            }
            default -> {
                Map<String, Object> fee = sourceMapper.lockWaybillFee(item.getSourceId(), code);
                result.amount = fee == null ? BigDecimal.ZERO : decimal(fee.get("amount"));
                result.feeId = fee == null ? null : longValue(fee.get("id"));
            }
        }
        if (result.amount == null) {
            result.amount = BigDecimal.ZERO;
        }
        return result;
    }

    private SysPayChannel validateChannel(Long channelId, int direction) {
        SysPayChannel channel = channelMapper.selectById(channelId);
        if (channel == null) {
            throw new BizException(400, "收支方式不存在或无权使用");
        }
        if (channel.getStatus() == null || channel.getStatus() != 1) {
            throw new BizException(400, "收支方式已停用，请重新选择");
        }
        int usage = channel.getUsageType() == null ? 3 : channel.getUsageType();
        if (direction == FinanceEnums.DIRECTION_RECEIVE && usage == 2) {
            throw new BizException(400, "该收支方式仅支持付款");
        }
        if (direction == FinanceEnums.DIRECTION_PAY && usage == 1) {
            throw new BizException(400, "该收支方式仅支持收款");
        }
        return channel;
    }

    public BillDetailVO detail(Long billId) {
        BizVerificationBill bill = billMapper.selectById(billId);
        if (bill == null) {
            throw new BizException(403, "账单不存在或无权访问");
        }
        List<BizVerificationItem> items = itemMapper.selectList(new QueryWrapper<BizVerificationItem>()
                .eq("bill_id", billId).orderByAsc("id"));
        List<BizVerificationOplog> oplogs = oplogMapper.selectList(new QueryWrapper<BizVerificationOplog>()
                .eq("bill_id", billId).orderByDesc("id"));
        BillDetailVO vo = new BillDetailVO();
        vo.setBill(bill);
        vo.setItems(items);
        vo.setOplogs(oplogs);
        return vo;
    }

    private String snapshot(List<BizVerificationItem> items) {
        try {
            return objectMapper.writeValueAsString(items);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }

    private BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        try {
            return new BigDecimal(value.toString());
        } catch (Exception ex) {
            return BigDecimal.ZERO;
        }
    }

    private Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return value == null ? null : Long.parseLong(value.toString());
        } catch (Exception ex) {
            return null;
        }
    }

    private Integer intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return value == null ? null : Integer.parseInt(value.toString());
        } catch (Exception ex) {
            return null;
        }
    }

    private String str(Object value) {
        return value == null ? null : value.toString();
    }

    private static final class FeeSource {
        private BigDecimal amount = BigDecimal.ZERO;
        private Long feeId;
    }
}
