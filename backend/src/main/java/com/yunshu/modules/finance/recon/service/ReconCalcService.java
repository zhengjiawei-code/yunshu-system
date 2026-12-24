package com.yunshu.modules.finance.recon.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.recon.dto.BranchReconPreviewRequest;
import com.yunshu.modules.finance.recon.entity.SysReconFormula;
import com.yunshu.modules.finance.recon.mapper.BranchReconMapper;
import com.yunshu.modules.finance.recon.mapper.SysReconFormulaMapper;
import com.yunshu.modules.finance.recon.vo.BranchReconCellVO;
import com.yunshu.modules.finance.recon.vo.BranchReconPreviewVO;
import com.yunshu.modules.finance.recon.vo.BranchReconTripRowVO;
import com.yunshu.modules.finance.recon.vo.BranchReconWaybillRowVO;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.transport.constant.TripEnums;
import com.yunshu.modules.transport.entity.BizTripWaybill;
import com.yunshu.modules.transport.mapper.BizTripWaybillMapper;
import com.yunshu.modules.transport.service.FeeAllocator;
import com.yunshu.modules.transport.service.TripFeeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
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

/**
 * 网点对账金额计算（README §3.2 三段式：单票 → 车次 → 账单）。
 * <p>
 * 口径铁律：
 * <ol>
 *   <li><b>先分摊、后筛选</b>：到站三项按同子车次「全部可对账运单」分摊，勾选只决定这项要不要，不改分母；</li>
 *   <li>分摊直接复用 {@link FeeAllocator}，入参按<b>运单号升序</b>，尾差归最后一张；</li>
 *   <li>分摊额 = (子车次费用原额 − 已占用) 按规则摊回各票，Σ分摊 ≡ 可用原额；</li>
 *   <li>落货分成读发车快照 {@code biz_trip_waybill.landing_share}，<b>不参与分摊、不在此重算</b>；</li>
 *   <li>可对账额 = 原额 − 已占用（核销中/已核销/已对账），下限 0；</li>
 *   <li>公式固定：到付 + 代收款 − 落货分成 − 到站三项 − 派送两项 − 外转两项。</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class ReconCalcService {

    /** 明细列顺序即前端矩阵列顺序（README §6.2 B 区） */
    public static final List<String> FEE_CODES = List.of(
            "INC02", "FEE0029", "RCP01",
            "FEE0012", "FEE0019", "FEE0020",
            "FEE0022", "FEE0026", "FEE0023", "FEE0027");

    /** 到站三项（分摊项） */
    public static final List<String> DEST_CODES = List.of("FEE0012", "FEE0019", "FEE0020");

    /** 运单级费用项（事实 / 计算项） */
    public static final List<String> WAYBILL_CODES = List.of(
            "INC02", "FEE0029", "RCP01", "FEE0022", "FEE0026", "FEE0023", "FEE0027");

    /** 结算公式固定字面量（后端唯一口径） */
    public static final String SETTLE_EXPRESSION =
            "COLLECT + COD - LANDING_SHARE - ARRIVE_TRANSPORT - ARRIVE_UNLOAD - ARRIVE_OTHER "
                    + "- DISPATCH - DISPATCH_OTHER - TRANSFER - TRANSFER_DELIVERY";

    public static final String RCP01 = "RCP01";

    private static final int SETTLE_MODE_FIXED = 1;
    private static final int SETTLE_MODE_RATIO = 2;
    private static final int LANDING_SHARE_DONE = 1;
    private static final int SUB_STATUS_UNLOADED = 40;
    private static final int WAYBILL_VOIDED = 90;

    private final BranchReconMapper reconMapper;
    private final BizTripWaybillMapper tripWaybillMapper;
    private final BizWaybillMapper waybillMapper;
    private final SysReconFormulaMapper formulaMapper;
    private final ReconFormulaService reconFormulaService;
    private final TripFeeService tripFeeService;

    /** 计算结果：试算与发起共用 */
    public record CalcContext(BranchReconPreviewVO preview,
                              Map<Long, Map<Long, BranchReconWaybillRowVO>> waybillsByDest,
                              Set<String> checkedKeys,
                              List<BranchReconCellVO> checkedCells,
                              Set<Long> checkedWaybillIds) {
    }

    /**
     * 计算一张对账单（试算与发起共用同一段代码）。
     *
     * @param tripDestIds 子车次集合，必须同属一个运达网点
     * @param checkedKeys 勾选键 waybillId:feeCode；null 表示全部勾选
     */
    public CalcContext compute(List<Long> tripDestIds, Set<String> checkedKeys) {
        if (tripDestIds == null || tripDestIds.isEmpty()) {
            throw new BizException(400, "请至少选择一个子车次");
        }
        List<Long> ids = tripDestIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
        List<Map<String, Object>> destRows = reconMapper.selectDestRowsByIds(ids);
        if (destRows.size() != ids.size()) {
            throw new BizException(400, "所选子车次不存在或已删除，请刷新后重试");
        }
        Set<Long> deptIds = new LinkedHashSet<>();
        for (Map<String, Object> row : destRows) {
            Integer subStatus = intOf(row.get("subStatus"));
            if (subStatus == null || subStatus != SUB_STATUS_UNLOADED) {
                throw new BizException(400, "子车次【" + str(row.get("subTripNo")) + "】未完成卸车，不能发起对账");
            }
            deptIds.add(longOf(row.get("destDeptId")));
        }
        if (deptIds.size() > 1) {
            throw new BizException(400, "不支持跨网点混选，请按运达网点分别发起对账");
        }
        Long destDeptId = deptIds.iterator().next();
        String destDeptName = str(destRows.get(0).get("destDeptName"));
        Integer rawSettleMode = intOf(destRows.get(0).get("settleMode"));
        // 结算方式已取消“未配置”：历史数据 0/null 一律按一票一议处理
        int settleMode = rawSettleMode == null || rawSettleMode == 0 ? SETTLE_MODE_FIXED : rawSettleMode;
        BigDecimal settleRatio = settleMode == SETTLE_MODE_RATIO
                ? decimalOf(destRows.get(0).get("settleRatio")) : null;
        if (settleMode == SETTLE_MODE_RATIO && (settleRatio == null || settleRatio.signum() <= 0)) {
            throw new BizException(400, "运达网点【" + destDeptName + "】结算比例缺失，请先在 机构管理-机构授权 中完善");
        }

        SysReconFormula settleFormula = requireSettleFormula();
        SysReconFormula shareFormula = settleMode == SETTLE_MODE_RATIO
                ? reconFormulaService.resolveShareFormula(longOf(destRows.get(0).get("landingShareFormulaId")))
                : null;

        BranchReconPreviewVO preview = new BranchReconPreviewVO();
        preview.setDestDeptId(destDeptId);
        preview.setDestDeptName(destDeptName);
        preview.setSettleMode(settleMode);
        preview.setSettleRatio(settleRatio);
        preview.setSettleFormulaId(settleFormula.getId());
        preview.setSettleFormulaName(settleFormula.getFormulaName());
        preview.setSettleFormulaVer(settleFormula.getVersion());
        preview.setSettleExpression(settleFormula.getExpression() == null
                ? SETTLE_EXPRESSION : settleFormula.getExpression());
        if (shareFormula != null) {
            preview.setLandingShareFormulaId(shareFormula.getId());
            preview.setLandingShareFormulaName(shareFormula.getFormulaName());
            preview.setLandingShareFormulaVer(shareFormula.getVersion());
            preview.setLandingShareExpression(shareFormula.getExpression());
        }

        Map<Long, Map<String, Object>> destById = new LinkedHashMap<>();
        destRows.forEach(row -> destById.put(longOf(row.get("tripDestId")), row));

        List<BizTripWaybill> allUnits = tripWaybillMapper.selectList(Wrappers.<BizTripWaybill>lambdaQuery()
                .in(BizTripWaybill::getTripDestId, ids)
                .orderByAsc(BizTripWaybill::getTripDestId)
                .orderByAsc(BizTripWaybill::getWaybillNo)
                .orderByAsc(BizTripWaybill::getId));
        Map<Long, BizWaybill> waybillMap = loadWaybills(allUnits);
        List<BizTripWaybill> units = allUnits.stream()
                .filter(unit -> unit.getWaybillId() != null && waybillMap.containsKey(unit.getWaybillId()))
                .filter(unit -> !Objects.equals(WAYBILL_VOIDED, waybillMap.get(unit.getWaybillId()).getStatus()))
                .toList();
        if (units.isEmpty()) {
            throw new BizException(400, "所选子车次下没有可对账运单");
        }

        Set<Long> waybillIds = new LinkedHashSet<>();
        units.forEach(unit -> waybillIds.add(unit.getWaybillId()));
        Map<Long, Map<String, BigDecimal>> waybillFacts = groupFacts(
                reconMapper.selectWaybillFeeFacts(new ArrayList<>(waybillIds), WAYBILL_CODES), "waybillId");
        Map<Long, Map<String, BigDecimal>> waybillOccupied = groupFacts(
                reconMapper.selectWaybillOccupied(new ArrayList<>(waybillIds), WAYBILL_CODES), "waybillId");
        Map<Long, Map<String, BigDecimal>> destFee = groupFacts(
                reconMapper.selectDestFeeAmounts(ids, DEST_CODES), "tripDestId");
        Map<Long, Map<String, BigDecimal>> destOccupied = groupFacts(
                reconMapper.selectDestOccupied(ids, DEST_CODES), "tripDestId");

        Map<Long, Map<Long, BranchReconWaybillRowVO>> waybillsByDest = new LinkedHashMap<>();
        Set<Long> checkedWaybillIds = new LinkedHashSet<>();
        List<BranchReconCellVO> checkedCells = new ArrayList<>();

        for (Long tripDestId : ids) {
            Map<String, Object> destRow = destById.get(tripDestId);
            List<BizTripWaybill> destUnits = units.stream()
                    .filter(unit -> Objects.equals(unit.getTripDestId(), tripDestId))
                    .sorted(Comparator.comparing(BizTripWaybill::getWaybillNo,
                                    Comparator.nullsLast(Comparator.naturalOrder()))
                            .thenComparing(BizTripWaybill::getId))
                    .toList();
            if (destUnits.isEmpty()) {
                continue;
            }
            BranchReconTripRowVO tripRow = new BranchReconTripRowVO();
            tripRow.setTripDestId(tripDestId);
            tripRow.setTripId(longOf(destRow.get("tripId")));
            tripRow.setTripNo(str(destRow.get("tripNo")));
            tripRow.setTripName(str(destRow.get("tripName")));
            tripRow.setSubTripNo(str(destRow.get("subTripNo")));
            tripRow.setDestDeptId(destDeptId);
            tripRow.setDestDeptName(destDeptName);
            tripRow.setArriveTime(dateTimeOf(destRow.get("arriveTime")));
            tripRow.setUnloadTime(dateTimeOf(destRow.get("unloadTime")));
            tripRow.setSubStatus(intOf(destRow.get("subStatus")));
            tripRow.setSettleMode(settleMode);
            tripRow.setSettleRatio(settleRatio);
            int allocMethod = resolveAllocMethod(intOf(destRow.get("allocMethod")));
            tripRow.setAllocMethod(allocMethod);
            tripRow.setAllocMethodName(allocMethodName(allocMethod));

            // 到站三项：可用原额 → 按车次统一规则分摊到该子车次全部可对账运单
            Map<String, Map<Long, FeeAllocator.Result>> allocByCode = new LinkedHashMap<>();
            Map<String, BigDecimal> destOriginal = new LinkedHashMap<>();
            for (String code : DEST_CODES) {
                BigDecimal original = nvl(destFee.getOrDefault(tripDestId, Map.of()).get(code));
                BigDecimal occupied = nvl(destOccupied.getOrDefault(tripDestId, Map.of()).get(code));
                destOriginal.put(code, original);
                BigDecimal available = original.subtract(occupied).max(BigDecimal.ZERO);
                if (available.signum() == 0) {
                    continue;
                }
                List<FeeAllocator.Unit> allocUnits = new ArrayList<>();
                for (BizTripWaybill unit : destUnits) {
                    BigDecimal ratio = tripFeeService.chargeRatioOf(unit);
                    allocUnits.add(new FeeAllocator.Unit(unit.getId(), nvl(unit.getWeight()),
                            nvl(unit.getVolume()), tripFeeService.chargeWeightOf(unit, ratio)));
                }
                List<FeeAllocator.Result> results;
                try {
                    results = FeeAllocator.allocate(available, allocUnits, allocMethod);
                } catch (BizException ex) {
                    throw new BizException(400, "子车次【" + tripRow.getSubTripNo() + "】"
                            + feeName(code) + "分摊失败：" + ex.getMessage());
                }
                BigDecimal sum = results.stream().map(FeeAllocator.Result::amount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                if (sum.compareTo(available) != 0) {
                    throw new BizException(500, "分摊合计与原额不一致，已阻断（不允许静默修正）");
                }
                Map<Long, FeeAllocator.Result> byUnit = new HashMap<>();
                results.forEach(result -> byUnit.put(result.unitId(), result));
                allocByCode.put(code, byUnit);
            }

            Map<Long, BranchReconWaybillRowVO> waybillRows = new LinkedHashMap<>();
            for (BizTripWaybill unit : destUnits) {
                BizWaybill waybill = waybillMap.get(unit.getWaybillId());
                Map<String, BigDecimal> fact = waybillFacts.getOrDefault(unit.getWaybillId(), Map.of());
                Map<String, BigDecimal> occupiedFact = waybillOccupied.getOrDefault(unit.getWaybillId(), Map.of());
                BranchReconWaybillRowVO row = new BranchReconWaybillRowVO();
                row.setWaybillId(unit.getWaybillId());
                row.setWaybillNo(unit.getWaybillNo());
                row.setTripDestId(tripDestId);
                row.setSubTripNo(tripRow.getSubTripNo());
                row.setCustomerId(waybill.getCustomerId());
                row.setCustomerName(waybill.getCustomerName());
                row.setStatus(waybill.getStatus());
                row.setStatusName(waybillStatusName(waybill.getStatus()));
                row.setSignTime(waybill.getSignTime());
                row.setSignStatus(waybill.getSignTime() != null
                        || Objects.equals(130, waybill.getStatus()) ? 1 : 0);

                // 到站三项：分摊额（已扣减被占用部分后的原额摊回）
                for (String code : DEST_CODES) {
                    Map<Long, FeeAllocator.Result> byUnit = allocByCode.get(code);
                    FeeAllocator.Result result = byUnit == null ? null : byUnit.get(unit.getId());
                    BranchReconCellVO cell = new BranchReconCellVO();
                    cell.setFeeCode(code);
                    cell.setFeeName(feeName(code));
                    cell.setSign(2);
                    cell.setAllocRule(allocMethod);
                    cell.setAllocSourceId(tripDestId);
                    cell.setAllocSourceTotal(scale(destOriginal.get(code)));
                    cell.setOccupied(scale(nvl(destOccupied.getOrDefault(tripDestId, Map.of()).get(code))));
                    cell.setOriginal(scale(nvl(destOriginal.get(code))));
                    cell.setAmount(result == null ? BigDecimal.ZERO.setScale(2) : scale(result.amount()));
                    if (result != null) {
                        cell.setAllocBase(scale(result.basis()));
                        cell.setAllocBaseTotal(scale(result.basisTotal()));
                        cell.setAllocRatio(result.ratio());
                    }
                    row.getCells().add(cell);
                }

                // 到付：运单事实（biz_waybill.collect_fee），并扣减已占用
                row.getCells().add(factCell("INC02", nvl(waybill.getCollectFee()), occupiedFact.get("INC02")));
                row.getCells().add(factCell("FEE0029", nvl(fact.get("FEE0029")), occupiedFact.get("FEE0029")));

                // 落货分成：发车快照，不参与分摊（一票一议恒 0）
                BigDecimal share = settleMode == SETTLE_MODE_RATIO
                        && Objects.equals(LANDING_SHARE_DONE, unit.getLandingShareStatus())
                        ? nvl(unit.getLandingShare()) : BigDecimal.ZERO;
                BranchReconCellVO shareCell = factCell(RCP01, share, occupiedFact.get(RCP01));
                shareCell.setCalcRatio(unit.getLandingShareRatio());
                shareCell.setLandingShareStatus(unit.getLandingShareStatus());
                row.getCells().add(shareCell);

                row.getCells().add(factCell("FEE0022", nvl(fact.get("FEE0022")), occupiedFact.get("FEE0022")));
                row.getCells().add(factCell("FEE0026", nvl(fact.get("FEE0026")), occupiedFact.get("FEE0026")));
                row.getCells().add(factCell("FEE0023", nvl(fact.get("FEE0023")), occupiedFact.get("FEE0023")));
                row.getCells().add(factCell("FEE0027", nvl(fact.get("FEE0027")), occupiedFact.get("FEE0027")));
                row.getCells().sort(Comparator.comparingInt(cell -> FEE_CODES.indexOf(cell.getFeeCode())));

                if (settleMode == SETTLE_MODE_RATIO
                        && !Objects.equals(LANDING_SHARE_DONE, unit.getLandingShareStatus())) {
                    tripRow.setLandingShareMissing(
                            tripRow.getLandingShareMissing() == null ? 1 : tripRow.getLandingShareMissing() + 1);
                }

                BigDecimal net = BigDecimal.ZERO;
                BigDecimal receivable = BigDecimal.ZERO;
                BigDecimal payable = BigDecimal.ZERO;
                for (BranchReconCellVO cell : row.getCells()) {
                    String key = unit.getWaybillId() + ":" + cell.getFeeCode();
                    boolean include = checkedKeys == null || checkedKeys.contains(key);
                    if (include) {
                        checkedCells.add(cell);
                        if (Objects.equals(1, cell.getSign())) {
                            net = net.add(cell.getAmount());
                            receivable = receivable.add(cell.getAmount());
                        } else {
                            net = net.subtract(cell.getAmount());
                            payable = payable.add(cell.getAmount());
                        }
                    } else if (cell.getAmount().signum() != 0) {
                        BranchReconPreviewVO.Excluded excluded = new BranchReconPreviewVO.Excluded();
                        excluded.setWaybillNo(unit.getWaybillNo());
                        excluded.setFeeCode(cell.getFeeCode());
                        excluded.setFeeName(cell.getFeeName());
                        excluded.setAmount(scale(cell.getAmount()));
                        preview.getExcluded().add(excluded);
                    }
                }
                row.setNet(scale(net));
                row.setReceivable(scale(receivable));
                row.setPayable(scale(payable));
                if (row.getNet().signum() != 0 || row.getReceivable().signum() != 0
                        || row.getPayable().signum() != 0) {
                    checkedWaybillIds.add(unit.getWaybillId());
                }
                accumulateTrip(tripRow, row);
                waybillRows.put(unit.getWaybillId(), row);
            }

            tripRow.setWaybillCount(destUnits.size());
            tripRow.setCheckedWaybillCount((int) waybillRows.values().stream()
                    .filter(row -> checkedWaybillIds.contains(row.getWaybillId())).count());
            tripRow.setNet(scale(waybillRows.values().stream().map(BranchReconWaybillRowVO::getNet)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)));
            preview.getTrips().add(tripRow);
            preview.getWaybills().addAll(waybillRows.values());
            waybillsByDest.put(tripDestId, waybillRows);
        }

        if (preview.getTrips().isEmpty()) {
            throw new BizException(400, "所选子车次下没有可对账运单");
        }
        if (!checkedWaybillIds.isEmpty()) {
            for (BranchReconTripRowVO tripRow : preview.getTrips()) {
                Map<Long, BranchReconWaybillRowVO> rows = waybillsByDest.getOrDefault(tripRow.getTripDestId(), Map.of());
                tripRow.setCheckedWaybillCount((int) rows.values().stream()
                        .filter(row -> checkedWaybillIds.contains(row.getWaybillId())).count());
                tripRow.setNet(scale(rows.values().stream().map(BranchReconWaybillRowVO::getNet)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)));
            }
        }

        LocalDate periodStart = preview.getTrips().stream().map(BranchReconTripRowVO::getArriveTime)
                .filter(Objects::nonNull).map(LocalDateTime::toLocalDate)
                .min(Comparator.naturalOrder()).orElse(null);
        LocalDate periodEnd = preview.getTrips().stream().map(BranchReconTripRowVO::getArriveTime)
                .filter(Objects::nonNull).map(LocalDateTime::toLocalDate)
                .max(Comparator.naturalOrder()).orElse(null);
        preview.setPeriodStart(periodStart);
        preview.setPeriodEnd(periodEnd);
        int firstMethod = preview.getTrips().get(0).getAllocMethod();
        preview.setAllocRule(firstMethod);
        preview.setAllocRuleName(allocMethodName(firstMethod));

        BigDecimal receivable = BigDecimal.ZERO;
        BigDecimal landingShare = BigDecimal.ZERO;
        BigDecimal arrive = BigDecimal.ZERO;
        BigDecimal dispatch = BigDecimal.ZERO;
        for (BranchReconCellVO cell : checkedCells) {
            if (cell.getAmount().signum() == 0) {
                continue;
            }
            switch (cell.getFeeCode()) {
                case "INC02", "FEE0029" -> receivable = receivable.add(cell.getAmount());
                case RCP01 -> landingShare = landingShare.add(cell.getAmount());
                case "FEE0012", "FEE0019", "FEE0020" -> arrive = arrive.add(cell.getAmount());
                default -> dispatch = dispatch.add(cell.getAmount());
            }
        }
        BigDecimal net = receivable.subtract(landingShare).subtract(arrive).subtract(dispatch);
        preview.getTotals().put("grossReceivable", scale(receivable));
        preview.getTotals().put("landingShare", scale(landingShare));
        preview.getTotals().put("arriveTotal", scale(arrive));
        preview.getTotals().put("dispatchTransfer", scale(dispatch));
        preview.getTotals().put("grossPayable", scale(landingShare.add(arrive).add(dispatch)));
        preview.getTotals().put("netAmount", scale(net));
        preview.getTotals().put("totalAmount", scale(net));
        preview.setCheckedItemCount(checkedCells.size());
        preview.setCheckedWaybillCount(checkedWaybillIds.size());
        preview.setPayDirection(net.signum() > 0 ? 1 : net.signum() < 0 ? 2 : 3);
        preview.setDefaultSummary(defaultSummary(destDeptName, periodStart));
        preview.getTrips().stream()
                .filter(trip -> trip.getLandingShareMissing() != null && trip.getLandingShareMissing() > 0)
                .forEach(trip -> preview.getWarnings().add("子车次【" + trip.getSubTripNo() + "】有 "
                        + trip.getLandingShareMissing() + " 票落货分成未计算，将按 0 计入"));
        if (checkedCells.isEmpty()) {
            preview.getWarnings().add("请至少勾选一个费用项");
        }
        return new CalcContext(preview, waybillsByDest,
                checkedKeys == null ? null : new HashSet<>(checkedKeys), checkedCells, checkedWaybillIds);
    }

    private Map<Long, BizWaybill> loadWaybills(List<BizTripWaybill> units) {
        Set<Long> ids = new LinkedHashSet<>();
        units.forEach(unit -> {
            if (unit.getWaybillId() != null) {
                ids.add(unit.getWaybillId());
            }
        });
        Map<Long, BizWaybill> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        for (BizWaybill waybill : waybillMapper.selectBatchIds(ids)) {
            map.put(waybill.getId(), waybill);
        }
        return map;
    }

    private void accumulateTrip(BranchReconTripRowVO tripRow, BranchReconWaybillRowVO row) {
        for (BranchReconCellVO cell : row.getCells()) {
            if (cell.getAmount().signum() == 0) {
                continue;
            }
            switch (cell.getFeeCode()) {
                case "INC02" -> tripRow.setCollect(tripRow.getCollect().add(cell.getAmount()));
                case "FEE0029" -> tripRow.setCod(tripRow.getCod().add(cell.getAmount()));
                case RCP01 -> tripRow.setLandingShare(tripRow.getLandingShare().add(cell.getAmount()));
                case "FEE0012" -> tripRow.setArriveTransport(tripRow.getArriveTransport().add(cell.getAmount()));
                case "FEE0019" -> tripRow.setArriveUnload(tripRow.getArriveUnload().add(cell.getAmount()));
                case "FEE0020" -> tripRow.setArriveOther(tripRow.getArriveOther().add(cell.getAmount()));
                case "FEE0022", "FEE0026" -> tripRow.setDispatch(tripRow.getDispatch().add(cell.getAmount()));
                case "FEE0023", "FEE0027" -> tripRow.setTransfer(tripRow.getTransfer().add(cell.getAmount()));
                default -> {
                }
            }
        }
        tripRow.setCollect(scale(tripRow.getCollect()));
        tripRow.setCod(scale(tripRow.getCod()));
        tripRow.setLandingShare(scale(tripRow.getLandingShare()));
        tripRow.setArriveTransport(scale(tripRow.getArriveTransport()));
        tripRow.setArriveUnload(scale(tripRow.getArriveUnload()));
        tripRow.setArriveOther(scale(tripRow.getArriveOther()));
        tripRow.setDispatch(scale(tripRow.getDispatch()));
        tripRow.setTransfer(scale(tripRow.getTransfer()));
    }

    /** 运单级事实项：金额 = 原额 − 已占用，下限 0 */
    private BranchReconCellVO factCell(String code, BigDecimal original, BigDecimal occupied) {
        BranchReconCellVO cell = new BranchReconCellVO();
        cell.setFeeCode(code);
        cell.setFeeName(feeName(code));
        cell.setSign("INC02".equals(code) || "FEE0029".equals(code) ? 1 : 2);
        cell.setOriginal(scale(original));
        cell.setOccupied(scale(nvl(occupied)));
        cell.setAmount(scale(original.subtract(nvl(occupied)).max(BigDecimal.ZERO)));
        return cell;
    }

    private SysReconFormula requireSettleFormula() {
        SysReconFormula formula = formulaMapper.selectOne(Wrappers.<SysReconFormula>lambdaQuery()
                .eq(SysReconFormula::getFormulaType, 1)
                .eq(SysReconFormula::getIsBuiltin, true)
                .last("LIMIT 1"));
        if (formula == null) {
            throw new BizException(400, "系统内置结算公式缺失，请检查 财务配置 → 对账公式");
        }
        return formula;
    }

    private Map<Long, Map<String, BigDecimal>> groupFacts(List<Map<String, Object>> rows, String keyColumn) {
        Map<Long, Map<String, BigDecimal>> result = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Long id = longOf(row.get(keyColumn));
            String code = str(row.get("feeCode"));
            if (id == null || code == null) {
                continue;
            }
            result.computeIfAbsent(id, key -> new HashMap<>())
                    .merge(code, decimalOf(row.get("amount")), BigDecimal::add);
        }
        return result;
    }

    private int resolveAllocMethod(Integer method) {
        if (method == null || method < TripEnums.AllocMethod.WEIGHT
                || method > TripEnums.AllocMethod.CHARGE_WEIGHT) {
            return TripEnums.AllocMethod.CHARGE_WEIGHT;
        }
        return method;
    }

    public static String allocMethodName(Integer method) {
        if (method == null) {
            return "按重泡比（计费重量）";
        }
        return switch (method) {
            case 1 -> "按重量";
            case 2 -> "按体积";
            default -> "按重泡比（计费重量）";
        };
    }

    public static String feeName(String code) {
        return switch (code) {
            case "INC02" -> "到付运费";
            case "FEE0029" -> "代收款";
            case RCP01 -> "落货分成";
            case "FEE0012" -> "到站付运输费";
            case "FEE0019" -> "到站卸车费";
            case "FEE0020" -> "到站其他费";
            case "FEE0022" -> "派送费";
            case "FEE0026" -> "派送其他费";
            case "FEE0023" -> "外转费";
            case "FEE0027" -> "外转送货费";
            default -> code;
        };
    }

    private static String waybillStatusName(Integer status) {
        if (status == null) {
            return "";
        }
        // 状态文案只允许从 WaybillEnums.Status 取，禁止在本类重复维护码值
        String label = com.yunshu.modules.operation.constant.WaybillEnums.Status.labelOf(status);
        return label == null ? String.valueOf(status) : label;
    }

    private String defaultSummary(String destDeptName, LocalDate periodStart) {
        LocalDate base = periodStart == null ? LocalDate.now() : periodStart;
        return base.getYear() + "年" + base.getMonthValue() + "月 " + destDeptName + "对账";
    }

    /** 前端矩阵列定义 */
    public List<Map<String, Object>> columns() {
        List<Map<String, Object>> columns = new ArrayList<>();
        for (String code : FEE_CODES) {
            Map<String, Object> column = new LinkedHashMap<>();
            column.put("feeCode", code);
            column.put("feeName", feeName(code));
            column.put("sign", "INC02".equals(code) || "FEE0029".equals(code) ? 1 : 2);
            column.put("alloc", DEST_CODES.contains(code));
            columns.add(column);
        }
        return columns;
    }

    /** 勾选清单 → 键集合；cells 为空返回 null（= 全部勾选） */
    public static Set<String> keysOf(List<BranchReconPreviewRequest.Cell> cells) {
        if (cells == null || cells.isEmpty()) {
            return null;
        }
        Set<String> keys = new HashSet<>();
        for (BranchReconPreviewRequest.Cell cell : cells) {
            if (cell.getWaybillId() != null && cell.getFeeCode() != null) {
                keys.add(cell.getWaybillId() + ":" + cell.getFeeCode());
            }
        }
        return keys;
    }

    private static BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal scale(BigDecimal value) {
        return nvl(value).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal decimalOf(Object value) {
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
        } catch (RuntimeException ex) {
            return BigDecimal.ZERO;
        }
    }

    public static Long longOf(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return value == null ? null : Long.parseLong(value.toString());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public static Integer intOf(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return value == null ? null : Integer.parseInt(value.toString());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public static String str(Object value) {
        return value == null ? null : value.toString();
    }

    private static LocalDateTime dateTimeOf(Object value) {
        if (value instanceof LocalDateTime time) {
            return time;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        return null;
    }
}
