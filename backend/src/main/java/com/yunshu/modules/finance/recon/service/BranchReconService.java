package com.yunshu.modules.finance.recon.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.constant.FinanceEnums;
import com.yunshu.modules.finance.entity.BizVerificationBill;
import com.yunshu.modules.finance.entity.BizVerificationItem;
import com.yunshu.modules.finance.entity.BizVerificationOplog;
import com.yunshu.modules.finance.entity.SysPayChannel;
import com.yunshu.modules.finance.mapper.BizVerificationBillMapper;
import com.yunshu.modules.finance.mapper.BizVerificationItemMapper;
import com.yunshu.modules.finance.mapper.BizVerificationOplogMapper;
import com.yunshu.modules.finance.mapper.SysPayChannelMapper;
import com.yunshu.modules.finance.recon.dto.BranchReconPreviewRequest;
import com.yunshu.modules.finance.recon.dto.BranchReconStartRequest;
import com.yunshu.modules.finance.recon.mapper.BranchReconMapper;
import com.yunshu.modules.finance.recon.vo.BranchReconCellVO;
import com.yunshu.modules.finance.recon.vo.BranchReconPreviewVO;
import com.yunshu.modules.finance.recon.vo.BranchReconTripRowVO;
import com.yunshu.modules.finance.recon.vo.BranchReconWaybillRowVO;
import com.yunshu.modules.finance.service.FinanceNoGenerator;
import com.yunshu.modules.finance.service.VerificationTotalsService;
import com.yunshu.modules.finance.vo.BillDetailVO;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.service.UserOrgService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.dynamic.datasource.annotation.DS;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 发起网点对账 / 试算 / 详情（README §3.3 / §3.6 / §3.8 / §6.2 / §6.3）。
 * 账单落地：bill_type=5 网点对账 + business_type=9 网点往来，审核/结算/撤销复用账单中心。
 */
@Service
@RequiredArgsConstructor
public class BranchReconService {

    public static final int BILL_TYPE_RECON = 5;
    public static final int BUSINESS_TYPE_BRANCH = 9;
    private static final int COUNTERPARTY_TYPE_DEPT = 2;
    private static final int MAX_BATCH = 100;

    private final BranchReconMapper reconMapper;
    private final ReconCalcService calcService;
    private final BizVerificationBillMapper billMapper;
    private final BizVerificationItemMapper itemMapper;
    private final BizVerificationOplogMapper oplogMapper;
    private final SysPayChannelMapper channelMapper;
    private final FinanceNoGenerator noGenerator;
    private final VerificationTotalsService totalsService;
    private final UserOrgService userOrgService;
    private final ObjectMapper objectMapper;

    /* ---------------- 试算 ---------------- */

    public BranchReconPreviewVO preview(BranchReconPreviewRequest request) {
        requireWritable();
        ReconCalcService.CalcContext context = calcService.compute(
                request.getTripDestIds(), ReconCalcService.keysOf(request.getItems()));
        attachBillRefs(context.preview());
        return context.preview();
    }

    /** 矩阵列定义 */
    public List<Map<String, Object>> columns() {
        return calcService.columns();
    }

    /* ---------------- 发起 ---------------- */

    @DS("master")
    @Transactional(rollbackFor = Exception.class)
    public BillDetailVO start(BranchReconStartRequest request, String idemKey) {
        DataScopeContext context = DataScopeContext.require("发起网点对账");
        requireWritable();
        if (!StringUtils.hasText(request.getSummary())) {
            throw new BizException(400, "请填写摘要");
        }
        if (request.getSummary().trim().length() > 200) {
            throw new BizException(400, "摘要不能超过 200 字");
        }
        if (request.getTripDestIds() == null || request.getTripDestIds().isEmpty()) {
            throw new BizException(400, "请至少选择一个子车次");
        }
        if (request.getTripDestIds().size() > MAX_BATCH) {
            throw new BizException(400, "单批最多对账 " + MAX_BATCH + " 个子车次");
        }
        if (StringUtils.hasText(idemKey)) {
            BizVerificationOplog exists = oplogMapper.selectOne(new QueryWrapper<BizVerificationOplog>()
                    .eq("idem_key", idemKey).last("limit 1"));
            if (exists != null && exists.getBillId() != null) {
                return detail(exists.getBillId());
            }
        }

        // 锁子车次，防并发重复对账
        List<Long> ids = request.getTripDestIds().stream().filter(Objects::nonNull).distinct().sorted().toList();
        List<Map<String, Object>> locked = reconMapper.lockDestRows(ids);
        if (locked.size() != ids.size()) {
            throw new BizException(400, "所选子车次不存在或已删除，请刷新后重试");
        }

        Set<String> keys = ReconCalcService.keysOf(request.getItems());
        ReconCalcService.CalcContext calc = calcService.compute(ids, keys);
        BranchReconPreviewVO preview = calc.preview();
        if (calc.checkedCells().isEmpty()) {
            throw new BizException(400, "请至少勾选一个费用项");
        }
        BigDecimal net = preview.getTotals().getOrDefault("netAmount", BigDecimal.ZERO);
        int direction = net.signum() > 0 ? FinanceEnums.DIRECTION_RECEIVE
                : net.signum() < 0 ? FinanceEnums.DIRECTION_PAY : FinanceEnums.DIRECTION_NONE;
        SysPayChannel channel = null;
        if (direction != FinanceEnums.DIRECTION_NONE) {
            if (request.getPayChannelId() == null) {
                throw new BizException(400, "净额不为 0 时必须选择收支方式");
            }
            channel = validateChannel(request.getPayChannelId(), direction);
        } else if (request.getPayChannelId() != null) {
            channel = validateChannel(request.getPayChannelId(), direction);
        }

        LocalDateTime now = LocalDateTime.now();
        String operator = StringUtils.hasText(context.getUsername()) ? context.getUsername() : "系统";
        String billNo = noGenerator.next("REC");

        BizVerificationBill bill = new BizVerificationBill();
        bill.setBillNo(billNo);
        bill.setDeptId(context.getDeptId());
        bill.setBillType(BILL_TYPE_RECON);
        bill.setBusinessType(BUSINESS_TYPE_BRANCH);
        bill.setPayDirection(direction);
        bill.setTotalAmount(preview.getTotals().get("totalAmount"));
        bill.setNetAmount(net);
        bill.setGrossReceivable(preview.getTotals().get("grossReceivable"));
        bill.setGrossPayable(preview.getTotals().get("grossPayable"));
        bill.setPeriodStart(preview.getPeriodStart());
        bill.setPeriodEnd(preview.getPeriodEnd());
        bill.setCounterpartyId(preview.getDestDeptId());
        bill.setCounterpartyType(COUNTERPARTY_TYPE_DEPT);
        bill.setCounterpartyName(preview.getDestDeptName());
        bill.setCounterpartyPhone(request.getCounterpartyPhone());
        bill.setAgentName(request.getAgentName());
        bill.setSummary(request.getSummary().trim());
        bill.setAuditStatus(FinanceEnums.AUDIT_PENDING);
        bill.setSettleStatus(FinanceEnums.SETTLE_NONE);
        bill.setVerifyMode(FinanceEnums.VERIFY_MODE_MANUAL);
        bill.setVerifyTime(now);
        bill.setVerifyBy(context.getUserId());
        bill.setVerifyByName(operator);
        if (channel != null) {
            bill.setPayChannelId(channel.getId());
            bill.setPayChannelType(channel.getChannelType());
            bill.setPayChannelName(channel.getChannelName());
            bill.setAccountName(channel.getAccountName());
            bill.setBankName(channel.getBankName());
            bill.setAccountNo(channel.getAccountNo());
        }
        // V73 口径快照
        bill.setSettleMode(preview.getSettleMode());
        bill.setSettleRatio(preview.getSettleRatio());
        bill.setSettleFormulaId(preview.getSettleFormulaId());
        bill.setSettleFormulaName(preview.getSettleFormulaName());
        bill.setSettleFormulaVer(preview.getSettleFormulaVer());
        bill.setSettleExpression(preview.getSettleExpression());
        bill.setLandingShareFormulaId(preview.getLandingShareFormulaId());
        bill.setLandingShareFormulaName(preview.getLandingShareFormulaName());
        bill.setLandingShareFormulaVer(preview.getLandingShareFormulaVer());
        bill.setLandingShareExpression(preview.getLandingShareExpression());
        bill.setLandingShareTotal(preview.getTotals().get("landingShare"));
        bill.setAllocRule(preview.getAllocRule());
        bill.setAllocRuleName(preview.getAllocRuleName());
        bill.setAllocSourceTotal(sumDestSourceTotal(preview));
        bill.setAllocAmountTotal(preview.getTotals().get("arriveTotal"));
        bill.setExcludedSummary(excludedJson(preview));
        bill.setExcludedCount(preview.getExcluded().size());
        bill.setTripDestId(ids.get(0));
        bill.setDestDeptId(preview.getDestDeptId());
        bill.setReconGroupNo(billNo);

        List<BizVerificationItem> items = buildItems(preview, calc);
        bill.setItemCount(items.size());
        billMapper.insert(bill);

        for (BizVerificationItem item : items) {
            item.setBillId(bill.getId());
            item.setDeptId(bill.getDeptId());
            itemMapper.insert(item);
        }

        BizVerificationOplog log = new BizVerificationOplog();
        log.setBillNo(bill.getBillNo());
        log.setBillId(bill.getId());
        log.setAction(FinanceEnums.OP_START);
        log.setOperatorId(context.getUserId());
        log.setOperatorName(operator);
        log.setOpTime(now);
        log.setAmount(net);
        log.setBillTotal(net);
        log.setItemSnapshot(snapshot(items));
        StringBuilder remark = new StringBuilder("发起网点对账，生成账单");
        if (!preview.getWarnings().isEmpty()) {
            remark.append("；").append(String.join("；", preview.getWarnings()));
        }
        log.setRemark(remark.length() > 480 ? remark.substring(0, 480) : remark.toString());
        log.setIdemKey(StringUtils.hasText(idemKey) ? idemKey : null);
        log.setDeptId(context.getDeptId());
        log.setCreateBy(context.getUserId());
        oplogMapper.insert(log);

        totalsService.refreshBill(bill.getId());
        return detail(bill.getId());
    }

    /**
     * 只写勾选行；零元票照写 INC02 与 RCP01 的 0 元行（README §3.1 Q15），保证“这票算过”可追溯。
     */
    private List<BizVerificationItem> buildItems(BranchReconPreviewVO preview, ReconCalcService.CalcContext calc) {
        List<BizVerificationItem> items = new ArrayList<>();
        Set<Long> checkedWaybills = calc.checkedWaybillIds();
        for (BranchReconWaybillRowVO row : preview.getWaybills()) {
            boolean anyWritten = false;
            for (BranchReconCellVO cell : row.getCells()) {
                String key = row.getWaybillId() + ":" + cell.getFeeCode();
                boolean include = calc.checkedKeys() == null || calc.checkedKeys().contains(key);
                if (!include || cell.getAmount().signum() == 0) {
                    continue;
                }
                items.add(toItem(preview, row, cell));
                anyWritten = true;
            }
            if (!anyWritten && !checkedWaybills.contains(row.getWaybillId())) {
                continue;
            }
            if (!anyWritten) {
                for (BranchReconCellVO cell : row.getCells()) {
                    if (ReconCalcService.RCP01.equals(cell.getFeeCode()) || "INC02".equals(cell.getFeeCode())) {
                        items.add(toItem(preview, row, cell));
                    }
                }
            }
        }
        return items;
    }

    private BizVerificationItem toItem(BranchReconPreviewVO preview, BranchReconWaybillRowVO row,
                                       BranchReconCellVO cell) {
        BizVerificationItem item = new BizVerificationItem();
        item.setFeeId(null);
        item.setSourceType(FinanceEnums.SOURCE_WAYBILL);
        item.setSourceId(row.getWaybillId());
        item.setSourceNo(row.getWaybillNo());
        item.setTripDestId(row.getTripDestId());
        item.setDestDeptId(preview.getDestDeptId());
        item.setDestDeptName(preview.getDestDeptName());
        item.setCustomerId(row.getCustomerId());
        item.setCustomerName(row.getCustomerName());
        item.setSourceStatus(row.getStatus());
        item.setSourceStatusName(row.getStatusName());
        item.setFeeCode(cell.getFeeCode());
        item.setFeeName(cell.getFeeName());
        item.setFeeCategory(ReconCalcService.RCP01.equals(cell.getFeeCode())
                ? 2 : FinanceEnums.feeCategory(cell.getFeeCode()));
        item.setSign(cell.getSign());
        item.setFeeAmount(cell.getOriginal());
        item.setVerifiedBefore(BigDecimal.ZERO);
        item.setPendingBefore(cell.getOccupied());
        item.setActualAmount(cell.getAmount());
        item.setVerifyTime(LocalDateTime.now());
        item.setVerifyByName("网点对账");
        item.setIncluded(1);
        item.setCalcRatio(cell.getCalcRatio());
        item.setAllocRule(cell.getAllocRule());
        item.setAllocSourceId(cell.getAllocSourceId());
        item.setAllocSourceTotal(cell.getAllocSourceTotal());
        item.setAllocBase(cell.getAllocBase());
        item.setAllocBaseTotal(cell.getAllocBaseTotal());
        item.setAllocRatio(cell.getAllocRatio());
        return item;
    }

    private BigDecimal sumDestSourceTotal(BranchReconPreviewVO preview) {
        BigDecimal total = BigDecimal.ZERO;
        for (BranchReconTripRowVO trip : preview.getTrips()) {
            total = total.add(trip.getArriveTransport()).add(trip.getArriveUnload()).add(trip.getArriveOther());
        }
        return total.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private String excludedJson(BranchReconPreviewVO preview) {
        if (preview.getExcluded().isEmpty()) {
            return null;
        }
        try {
            String json = objectMapper.writeValueAsString(preview.getExcluded());
            return json.length() > 1900 ? json.substring(0, 1900) : json;
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private String snapshot(List<BizVerificationItem> items) {
        try {
            return objectMapper.writeValueAsString(items);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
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

    /* ---------------- 详情 ---------------- */

    public BillDetailVO detail(Long billId) {
        BizVerificationBill bill = billMapper.selectById(billId);
        if (bill == null || !Objects.equals(BILL_TYPE_RECON, bill.getBillType())) {
            throw new BizException(403, "网点对账单不存在或无权访问");
        }
        assertVisible(bill);
        List<BizVerificationItem> items = itemMapper.selectList(new QueryWrapper<BizVerificationItem>()
                .eq("bill_id", billId).orderByAsc("trip_dest_id").orderByAsc("source_no").orderByAsc("id"));
        List<BizVerificationOplog> oplogs = oplogMapper.selectList(new QueryWrapper<BizVerificationOplog>()
                .eq("bill_id", billId).orderByDesc("id"));
        fillTripRefs(items);
        BillDetailVO vo = new BillDetailVO();
        vo.setBill(bill);
        vo.setItems(items);
        vo.setOplogs(oplogs);
        return vo;
    }

    /** 明细只落 trip_dest_id；详情页要显示车次号/子车次号，按子车次批量回填展示字段 */
    private void fillTripRefs(List<BizVerificationItem> items) {
        List<Long> ids = items.stream().map(BizVerificationItem::getTripDestId)
                .filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> row : reconMapper.selectDestRowsByIds(ids)) {
            byId.put(ReconCalcService.longOf(row.get("tripDestId")), row);
        }
        for (BizVerificationItem item : items) {
            Map<String, Object> row = byId.get(item.getTripDestId());
            if (row == null) {
                continue;
            }
            item.setTripNo(ReconCalcService.str(row.get("tripNo")));
            item.setSubTripNo(ReconCalcService.str(row.get("subTripNo")));
            Object arriveTime = row.get("arriveTime");
            if (arriveTime instanceof LocalDateTime time) {
                item.setArriveTime(time);
            }
        }
    }

    /* ---------------- 可见性与模式 ---------------- */

    public boolean readOnlyView() {
        SysDept dept = currentDept();
        return dept != null && Objects.equals(5, dept.getDeptType());
    }

    /** 末端网点只读：只能看自己作为运达网点的账单（Q24） */
    private void assertVisible(BizVerificationBill bill) {
        SysDept dept = currentDept();
        if (dept == null) {
            throw new BizException(403, "登录状态失效，请重新登录");
        }
        if (Objects.equals(5, dept.getDeptType())) {
            if (!Objects.equals(dept.getId(), bill.getDestDeptId())
                    && !Objects.equals(dept.getId(), bill.getCounterpartyId())) {
                throw new BizException(403, "无权查看其他网点的对账单");
            }
            return;
        }
        UserOrgService.UserOrg org = userOrgService.current();
        if (!org.hq() && !userOrgService.manageDeptIds().contains(bill.getDeptId())) {
            throw new BizException(403, "无权查看该对账单");
        }
    }

    private void requireWritable() {
        if (readOnlyView()) {
            throw new BizException(403, "末端网点仅可查看对账单，不能发起或修改");
        }
    }

    private SysDept currentDept() {
        DataScopeContext context = DataScopeContext.current();
        if (context == null || context.getDeptId() == null) {
            return null;
        }
        return userOrgService.deptMap().get(context.getDeptId());
    }

    /** 可选运达网点：dept_type=5（结算方式未配置时按一票一议返回） */
    public List<Map<String, Object>> destDeptOptions() {
        List<Map<String, Object>> options = new ArrayList<>();
        for (SysDept dept : userOrgService.allDepts()) {
            if (!Objects.equals(5, dept.getDeptType()) || !Boolean.TRUE.equals(dept.getStatus())) {
                continue;
            }
            int settleMode = dept.getSettleMode() == null || dept.getSettleMode() == 0 ? 1 : dept.getSettleMode();
            Map<String, Object> option = new LinkedHashMap<>();
            option.put("id", dept.getId());
            option.put("deptName", dept.getDeptName());
            option.put("settleMode", settleMode);
            option.put("settleRatio", dept.getSettleRatio());
            options.add(option);
        }
        return options;
    }

    /** 已生成账单引用：把账单号回填到子车次行与运单行，供列表/详情展示 */
    public void attachBillRefs(BranchReconPreviewVO preview) {
        List<Long> ids = preview.getTrips().stream().map(BranchReconTripRowVO::getTripDestId).toList();
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, List<BranchReconTripRowVO.Bill>> byDest = new LinkedHashMap<>();
        for (Map<String, Object> row : reconMapper.selectReconBills(ids)) {
            Long destId = ReconCalcService.longOf(row.get("tripDestId"));
            BranchReconTripRowVO.Bill bill = new BranchReconTripRowVO.Bill();
            bill.setBillId(ReconCalcService.longOf(row.get("billId")));
            bill.setBillNo(ReconCalcService.str(row.get("billNo")));
            bill.setAuditStatus(ReconCalcService.intOf(row.get("auditStatus")));
            bill.setSettleStatus(ReconCalcService.intOf(row.get("settleStatus")));
            bill.setNetAmount(ReconCalcService.decimalOf(row.get("netAmount")));
            byDest.computeIfAbsent(destId, key -> new ArrayList<>()).add(bill);
        }
        for (BranchReconTripRowVO trip : preview.getTrips()) {
            List<BranchReconTripRowVO.Bill> bills = byDest.getOrDefault(trip.getTripDestId(), List.of());
            trip.setBills(new ArrayList<>(bills));
            trip.setReconStatus(reconStatusOf(bills));
            trip.setReconStatusName(reconStatusName(trip.getReconStatus()));
        }
    }

    public static int reconStatusOf(List<BranchReconTripRowVO.Bill> bills) {
        if (bills == null || bills.isEmpty()) {
            return 1;
        }
        boolean passed = bills.stream().anyMatch(bill -> Objects.equals(1, bill.getAuditStatus()));
        boolean pending = bills.stream().anyMatch(bill -> Objects.equals(0, bill.getAuditStatus()));
        if (passed) {
            return 3;
        }
        return pending ? 2 : 1;
    }

    public static String reconStatusName(Integer status) {
        if (status == null) {
            return "未对账";
        }
        return switch (status) {
            case 2 -> "对账中";
            case 3 -> "已对账";
            case 4 -> "部分对账";
            default -> "未对账";
        };
    }

    /** 账单中心用的列表：按运达网点分页（网点只读时只看自己） */
    public List<BizVerificationBill> listBills(Long destDeptId) {
        SysDept dept = currentDept();
        QueryWrapper<BizVerificationBill> wrapper = new QueryWrapper<BizVerificationBill>()
                .eq("bill_type", BILL_TYPE_RECON).orderByDesc("id");
        if (dept != null && Objects.equals(5, dept.getDeptType())) {
            wrapper.eq("dest_dept_id", dept.getId());
        } else if (destDeptId != null) {
            wrapper.eq("dest_dept_id", destDeptId);
        }
        return billMapper.selectList(wrapper);
    }

    /** 供首页只读视角判断：当前登录人是否末端网点 */
    public Long readOnlyDeptId() {
        return readOnlyView() ? currentDept().getId() : null;
    }
}
