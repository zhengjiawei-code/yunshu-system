package com.yunshu.modules.finance.recon.service;

import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.recon.dto.BranchReconQuery;
import com.yunshu.modules.finance.recon.mapper.BranchReconMapper;
import com.yunshu.modules.finance.recon.vo.BranchReconPageVO;
import com.yunshu.modules.finance.recon.vo.BranchReconPreviewVO;
import com.yunshu.modules.finance.recon.vo.BranchReconTripRowVO;
import com.yunshu.modules.finance.recon.vo.BranchReconWaybillRowVO;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.service.UserOrgService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 网点对账首页查询（README §6.1）。
 * 行级范围显式拼条件：总部=全量，分公司=管理范围，末端网点=只看自己作为运达网点的子车次。
 */
@Service
@RequiredArgsConstructor
public class BranchReconQueryService {

    private final BranchReconMapper reconMapper;
    private final ReconCalcService calcService;
    private final BranchReconService branchReconService;
    private final UserOrgService userOrgService;

    public BranchReconPageVO page(BranchReconQuery query) {
        prepare(query);
        List<Map<String, Object>> destRows = reconMapper.selectDestRows(query);
        List<BranchReconTripRowVO> rows = new ArrayList<>();
        for (Map<String, Object> destRow : destRows) {
            Long tripDestId = ReconCalcService.longOf(destRow.get("tripDestId"));
            BranchReconTripRowVO row;
            try {
                BranchReconPreviewVO preview = calcService.compute(List.of(tripDestId), null).preview();
                row = preview.getTrips().get(0);
                row.setBills(new ArrayList<>());
            } catch (BizException ex) {
                row = baseRow(destRow);
                row.setNet(BigDecimal.ZERO.setScale(2));
            }
            rows.add(row);
        }
        branchReconService.attachBillRefs(buildPreview(rows));
        // 状态筛选（派生列，不落库）
        if (query.getReconStatus() != null) {
            rows.removeIf(row -> !Objects.equals(query.getReconStatus(), row.getReconStatus()));
        }

        BranchReconPageVO vo = new BranchReconPageVO();
        vo.setTotal(rows.size());
        int page = Math.max(query.getPage(), 1);
        int pageSize = query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), 100);
        vo.setPage(page);
        vo.setPageSize(pageSize);
        int from = Math.min((page - 1) * pageSize, rows.size());
        int to = Math.min(from + pageSize, rows.size());
        vo.setRecords(rows.subList(from, to));

        BigDecimal unreconciledTotal = sum(rows, BranchReconTripRowVO::getNet);
        BigDecimal doneTotal = BigDecimal.ZERO;
        BigDecimal inProgressTotal = BigDecimal.ZERO;
        for (BranchReconTripRowVO row : rows) {
            for (BranchReconTripRowVO.Bill bill : row.getBills()) {
                if (bill.getNetAmount() == null) {
                    continue;
                }
                if (Objects.equals(0, bill.getAuditStatus())) {
                    inProgressTotal = inProgressTotal.add(bill.getNetAmount());
                } else if (Objects.equals(1, bill.getAuditStatus())) {
                    doneTotal = doneTotal.add(bill.getNetAmount());
                }
            }
        }
        doneTotal = doneTotal.setScale(2, java.math.RoundingMode.HALF_UP);
        inProgressTotal = inProgressTotal.setScale(2, java.math.RoundingMode.HALF_UP);
        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        summary.put("collect", sum(rows, BranchReconTripRowVO::getCollect));
        summary.put("cod", sum(rows, BranchReconTripRowVO::getCod));
        summary.put("landingShare", sum(rows, BranchReconTripRowVO::getLandingShare));
        summary.put("arriveTransport", sum(rows, BranchReconTripRowVO::getArriveTransport));
        summary.put("arriveUnload", sum(rows, BranchReconTripRowVO::getArriveUnload));
        summary.put("arriveOther", sum(rows, BranchReconTripRowVO::getArriveOther));
        summary.put("arriveTotal", sum(rows, BranchReconTripRowVO::getArriveTransport)
                .add(sum(rows, BranchReconTripRowVO::getArriveUnload))
                .add(sum(rows, BranchReconTripRowVO::getArriveOther)));
        summary.put("dispatch", sum(rows, BranchReconTripRowVO::getDispatch));
        summary.put("transfer", sum(rows, BranchReconTripRowVO::getTransfer));
        summary.put("netAmount", unreconciledTotal);
        summary.put("unreconciled", unreconciledTotal);
        summary.put("done", doneTotal);
        summary.put("inProgress", inProgressTotal);
        summary.put("reconAmount", unreconciledTotal.add(doneTotal).add(inProgressTotal)
                .setScale(2, java.math.RoundingMode.HALF_UP));
        vo.setSummary(summary);
        return vo;
    }

    /** 下列表：某子车次下的运单明细（全部可对账项，勾选状态由前端维护） */
    public List<BranchReconWaybillRowVO> waybills(Long tripDestId) {
        if (tripDestId == null) {
            throw new BizException(400, "缺少子车次");
        }
        BranchReconPreviewVO preview = calcService.compute(List.of(tripDestId), null).preview();
        branchReconService.attachBillRefs(preview);
        // 账单号 / 对账状态按票回填：一票可能被剔除在某张账单之外，不能按子车次整行套用
        List<Long> waybillIds = preview.getWaybills().stream()
                .map(BranchReconWaybillRowVO::getWaybillId).filter(Objects::nonNull).distinct().toList();
        Map<Long, BranchReconWaybillRowVO> rowByWaybill = new LinkedHashMap<>();
        for (BranchReconWaybillRowVO row : preview.getWaybills()) {
            if (row.getWaybillId() != null) {
                rowByWaybill.putIfAbsent(row.getWaybillId(), row);
            }
        }
        if (!waybillIds.isEmpty()) {
            for (Map<String, Object> bill : reconMapper.selectWaybillBills(waybillIds)) {
                BranchReconWaybillRowVO row = rowByWaybill.get(ReconCalcService.longOf(bill.get("waybillId")));
                if (row == null) {
                    continue;
                }
                Integer auditStatus = ReconCalcService.intOf(bill.get("auditStatus"));
                BigDecimal netAmount = ReconCalcService.decimalOf(bill.get("netAmount"));
                if (row.getBillNo() == null) {
                    row.setBillNo(ReconCalcService.str(bill.get("billNo")));
                    row.setBillAuditStatus(auditStatus);
                }
                if (Objects.equals(0, auditStatus)) {
                    row.setInProgressAmount(row.getInProgressAmount().add(netAmount));
                } else if (Objects.equals(1, auditStatus)) {
                    row.setDoneAmount(row.getDoneAmount().add(netAmount));
                }
            }
        }
        for (BranchReconWaybillRowVO row : preview.getWaybills()) {
            row.setInProgressAmount(row.getInProgressAmount().setScale(2, java.math.RoundingMode.HALF_UP));
            row.setDoneAmount(row.getDoneAmount().setScale(2, java.math.RoundingMode.HALF_UP));
        }
        return preview.getWaybills();
    }

    private void prepare(BranchReconQuery query) {
        UserOrgService.UserOrg org = userOrgService.current();
        SysDept dept = userOrgService.deptMap().get(org.deptId());
        if (dept != null && Objects.equals(5, dept.getDeptType())) {
            query.setOnlyDestDeptId(dept.getId());
            query.setScopeDeptIds(null);
            return;
        }
        if (!org.hq()) {
            query.setScopeDeptIds(userOrgService.manageDeptIds(org));
        }
    }

    private BranchReconTripRowVO baseRow(Map<String, Object> destRow) {
        BranchReconTripRowVO row = new BranchReconTripRowVO();
        row.setTripDestId(ReconCalcService.longOf(destRow.get("tripDestId")));
        row.setTripId(ReconCalcService.longOf(destRow.get("tripId")));
        row.setTripNo(ReconCalcService.str(destRow.get("tripNo")));
        row.setTripName(ReconCalcService.str(destRow.get("tripName")));
        row.setSubTripNo(ReconCalcService.str(destRow.get("subTripNo")));
        row.setDestDeptId(ReconCalcService.longOf(destRow.get("destDeptId")));
        row.setDestDeptName(ReconCalcService.str(destRow.get("destDeptName")));
        row.setSubStatus(ReconCalcService.intOf(destRow.get("subStatus")));
        Integer settleMode = ReconCalcService.intOf(destRow.get("settleMode"));
        row.setSettleMode(settleMode == null || settleMode == 0 ? 1 : settleMode);
        row.setSettleRatio(ReconCalcService.decimalOf(destRow.get("settleRatio")));
        row.setAllocMethod(ReconCalcService.intOf(destRow.get("allocMethod")));
        row.setAllocMethodName(ReconCalcService.allocMethodName(row.getAllocMethod()));
        return row;
    }

    private BranchReconPreviewVO buildPreview(List<BranchReconTripRowVO> rows) {
        BranchReconPreviewVO preview = new BranchReconPreviewVO();
        preview.setTrips(rows);
        return preview;
    }

    private BigDecimal sum(List<BranchReconTripRowVO> rows,
                           java.util.function.Function<BranchReconTripRowVO, BigDecimal> getter) {
        return rows.stream().map(getter).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
