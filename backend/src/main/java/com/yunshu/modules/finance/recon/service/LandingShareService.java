package com.yunshu.modules.finance.recon.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.mapper.BizVerificationBillMapper;
import com.yunshu.modules.finance.recon.entity.SysReconFormula;
import com.yunshu.modules.finance.recon.formula.ReconFormulaParser;
import com.yunshu.modules.finance.recon.formula.ReconFormulaVariables;
import com.yunshu.modules.finance.recon.vo.LandingShareTripVO;
import com.yunshu.modules.finance.recon.vo.LandingShareWaybillVO;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import com.yunshu.modules.system.dept.service.UserOrgService;
import com.yunshu.modules.transport.constant.TripEnums;
import com.yunshu.modules.transport.entity.BizTrip;
import com.yunshu.modules.transport.entity.BizTripDest;
import com.yunshu.modules.transport.entity.BizTripWaybill;
import com.yunshu.modules.transport.mapper.BizTripDestMapper;
import com.yunshu.modules.transport.mapper.BizTripMapper;
import com.yunshu.modules.transport.mapper.BizTripWaybillMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 落货分成计算（网点对账 P0.5，README §3.9）。
 * <p>
 * 口径：
 * <ol>
 *   <li>分成归属机构 = 到货网点：{@code biz_trip_waybill.trip_dest_id → biz_trip_dest.dest_dept_id}；</li>
 *   <li>{@code sys_dept.settle_mode != 2}（未配置/一票一议）不参与分成 → 记 0、status=1，不查公式；</li>
 *   <li>{@code settle_mode = 2}（按比例）→ 网点指定公式或系统默认公式 + {@code sys_dept.settle_ratio} 求值，
 *       逐票 ROUND(...,2) 落库，公式 id/版本/比例一并快照（配置后改不影响历史）；</li>
 *   <li>配置类错误（按比例网点无可用默认公式、公式已停用、比例越界、表达式非法）→ 400 阻断发车；
 *       运行期异常 → 不阻断发车，落 status=2 + error 日志，等补偿任务重算。</li>
 * </ol>
 * 计算结果只落 {@code biz_trip_waybill}（车次-配载单元维度），并按运单聚合回写
 * {@code biz_waybill.landing_share_total / landing_share_calc_cnt}（纯展示/筛选冗余列）。
 * <b>本类不写 biz_waybill 的三态核销列，也不参与毛利分摊</b>（落货分成天生按票，不走 FeeAllocator）。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LandingShareService {

    /** 0=未算 */
    public static final int STATUS_NONE = 0;
    /** 1=已算 */
    public static final int STATUS_DONE = 1;
    /** 2=计算失败（待补偿） */
    public static final int STATUS_FAILED = 2;
    /** 3=已失效 */
    public static final int STATUS_STALE = 3;

    /** 计算来源：1=发车 */
    public static final int SOURCE_DEPART = 1;
    /** 2=按新配置重算 */
    public static final int SOURCE_RECALC = 2;
    /** 3=定时补偿 */
    public static final int SOURCE_COMPENSATE = 3;
    /** 4=对账前补算（预留，对账取数属 P1） */
    public static final int SOURCE_RECON = 4;
    /** 5=运单改单后按最新金额重算 */
    public static final int SOURCE_AMEND = 5;

    private static final int SETTLE_MODE_RATIO = 2;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    /** 补偿任务同一行最短重试间隔（分钟）：配置未修好时不至于每轮刷日志 */
    private static final int RETRY_BACKOFF_MINUTES = 10;
    /** 单轮补偿最多扫描的行数，避免一次拉全表 */
    private static final int COMPENSATE_SCAN_LIMIT = 500;

    private final BizTripWaybillMapper tripWaybillMapper;
    private final BizTripDestMapper destMapper;
    private final BizTripMapper tripMapper;
    private final BizWaybillMapper waybillMapper;
    private final BizVerificationBillMapper billMapper;
    private final SysDeptMapper deptMapper;
    private final ReconFormulaService reconFormulaService;
    private final UserOrgService userOrgService;

    private record FormulaPlan(SysReconFormula formula, ReconFormulaParser.Compiled compiled) {
    }

    private record RowCalc(BigDecimal share, Long formulaId, Integer formulaVer, BigDecimal ratio) {
    }

    /* ---------------- 发车 / 取消发车 ---------------- */

    /**
     * 发车：与发车同事务计算并落库。配置类错误直接抛 400 阻断发车（财务需在发车前修好配置）。
     */
    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void calcOnDepart(Long tripId, List<BizTripWaybill> rows, Long operator) {
        calc(tripId, rows, SOURCE_DEPART, operator, true);
    }

    /**
     * 取消发车：同事务清空 {@code landing_share*} 并置 status=0，同步回写运单合计；
     * 该车次已生成网点对账账单时阻断（提示先撤销对账）。
     */
    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void clearOnCancel(Long tripId, List<BizTripWaybill> rows) {
        assertNoReconBill(tripId);
        UpdateWrapper<BizTripWaybill> update = new UpdateWrapper<>();
        update.eq("trip_id", tripId)
                .set("landing_share", null)
                .set("landing_share_formula_id", null)
                .set("landing_share_formula_ver", null)
                .set("landing_share_ratio", null)
                .set("landing_share_status", STATUS_NONE)
                .set("landing_share_calc_at", null)
                .set("landing_share_calc_source", null);
        tripWaybillMapper.update(null, update);
        syncWaybillTotals(rows.stream().map(BizTripWaybill::getWaybillId).toList());
    }

    /**
     * 运单改单涉及金额/货物变化后重算该票落货分成（README §3.9 延伸）：
     * 只重算已发车未关闭、且未生成对账账单的车次；未发车车次发车时照常计算，
     * 已关闭/已对账车次保留原快照（对账金额已冻结）。计算失败不阻断改单，落 status=2 等补偿任务。
     */
    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void recalcForWaybill(Long waybillId, Long operator) {
        if (waybillId == null) {
            return;
        }
        List<BizTripWaybill> rows = tripWaybillMapper.selectList(Wrappers.<BizTripWaybill>lambdaQuery()
                .eq(BizTripWaybill::getWaybillId, waybillId)
                .isNotNull(BizTripWaybill::getTripId)
                .orderByAsc(BizTripWaybill::getId));
        if (rows.isEmpty()) {
            return;
        }
        Map<Long, List<BizTripWaybill>> byTrip = rows.stream()
                .collect(Collectors.groupingBy(BizTripWaybill::getTripId, LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<Long, List<BizTripWaybill>> entry : byTrip.entrySet()) {
            Long tripId = entry.getKey();
            BizTrip trip = tripMapper.selectById(tripId);
            if (trip == null || !isDeparted(trip.getTripStatus())) {
                continue;
            }
            if (hasReconBill(tripId)) {
                log.warn("改单重算落货分成跳过：车次已生成对账账单 tripId={} waybillId={}", tripId, waybillId);
                continue;
            }
            calc(tripId, entry.getValue(), SOURCE_AMEND, operator, false);
        }
    }

    /* ---------------- 人工重算 ---------------- */

    /**
     * 车次级「按新配置重算」：仅总部财务、仅已发车未关闭、且未生成对账账单的车次。
     * 配置类错误直接抛 400（当场能看到原因），不做降级。
     */
    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public LandingShareTripVO recalcTrip(Long tripId) {
        UserOrgService.UserOrg org = userOrgService.current();
        if (!org.hq()) {
            throw new BizException(403, "落货分成重算为总部财务操作，仅总部机构用户可执行");
        }
        BizTrip trip = tripMapper.selectByIdForUpdate(tripId);
        if (trip == null) {
            throw new BizException(404, "车次不存在");
        }
        requireDeparted(trip);
        assertNoReconBill(tripId);
        List<BizTripWaybill> rows = rowsOfTrip(tripId);
        if (rows.isEmpty()) {
            throw new BizException(400, "该车次没有配载单元，无法重算落货分成");
        }
        Map<Long, String> failures = calc(tripId, rows, SOURCE_RECALC, org.userId(), true);
        return load(tripId, failures);
    }

    /** 车次落货分成明细：逐配载单元 + 合计，供页面查看与排查 */
    public LandingShareTripVO tripDetail(Long tripId) {
        BizTrip trip = tripMapper.selectById(tripId);
        if (trip == null) {
            throw new BizException(404, "车次不存在");
        }
        if (!userOrgService.inManageScope(trip.getDeptId())) {
            throw new BizException(403, "无权查看该车次落货分成");
        }
        return load(tripId, null);
    }

    /** 运单维度落货分成：一票多车时逐车次列出，供运单列表 hover 与详情分区 */
    public LandingShareWaybillVO waybillDetail(Long waybillId) {
        BizWaybill waybill = waybillMapper.selectById(waybillId);
        if (waybill == null) {
            throw new BizException(404, "运单不存在");
        }
        if (!userOrgService.inManageScope(waybill.getDeptId())) {
            throw new BizException(403, "无权查看该运单落货分成");
        }
        List<BizTripWaybill> rows = tripWaybillMapper.selectList(Wrappers.<BizTripWaybill>lambdaQuery()
                .eq(BizTripWaybill::getWaybillId, waybillId)
                .orderByAsc(BizTripWaybill::getId));
        Map<Long, BizTrip> trips = new HashMap<>();
        List<Long> tripIds = rows.stream().map(BizTripWaybill::getTripId).filter(Objects::nonNull).distinct().toList();
        if (!tripIds.isEmpty()) {
            for (BizTrip trip : tripMapper.selectBatchIds(tripIds)) {
                trips.put(trip.getId(), trip);
            }
        }
        LandingShareWaybillVO vo = new LandingShareWaybillVO();
        vo.setWaybillId(waybillId);
        vo.setWaybillNo(waybill.getWaybillNo());
        BigDecimal total = BigDecimal.ZERO;
        int calcCnt = 0;
        for (BizTripWaybill row : rows) {
            LandingShareWaybillVO.Detail detail = new LandingShareWaybillVO.Detail();
            BizTrip trip = row.getTripId() == null ? null : trips.get(row.getTripId());
            detail.setTripId(row.getTripId());
            detail.setTripNo(trip == null ? null : trip.getTripNo());
            detail.setTripStatus(trip == null ? null : trip.getTripStatus());
            detail.setAmount(row.getLandingShare());
            detail.setRatio(row.getLandingShareRatio());
            detail.setStatus(row.getLandingShareStatus());
            detail.setCalcAt(row.getLandingShareCalcAt());
            detail.setCalcSource(row.getLandingShareCalcSource());
            vo.getDetails().add(detail);
            if (Objects.equals(STATUS_DONE, row.getLandingShareStatus())) {
                total = total.add(nvl(row.getLandingShare()));
                calcCnt++;
            }
        }
        vo.setTotal(total.setScale(2, RoundingMode.HALF_UP));
        vo.setCalcCnt(calcCnt);
        return vo;
    }

    /* ---------------- 定时补偿 ---------------- */

    /**
     * 待补偿的车次ID：存在 status ∈ {NULL,0,2} 的配载单元，且上次尝试已过退避窗口。
     * 由 {@link LandingShareCompensateJob} 逐车次调用 {@link #compensateTrip(Long)}（每车次独立事务）。
     */
    public List<Long> pendingTripIds() {
        List<BizTripWaybill> rows = tripWaybillMapper.selectList(Wrappers.<BizTripWaybill>lambdaQuery()
                .and(w -> w.isNull(BizTripWaybill::getLandingShareStatus)
                        .or().in(BizTripWaybill::getLandingShareStatus, STATUS_NONE, STATUS_FAILED))
                .and(w -> w.isNull(BizTripWaybill::getLandingShareCalcAt)
                        .or().lt(BizTripWaybill::getLandingShareCalcAt,
                                LocalDateTime.now().minusMinutes(RETRY_BACKOFF_MINUTES)))
                .orderByAsc(BizTripWaybill::getId)
                .last("LIMIT " + COMPENSATE_SCAN_LIMIT));
        return rows.stream().map(BizTripWaybill::getTripId).filter(Objects::nonNull).distinct().toList();
    }

    /** 单次补偿：仅已发车未关闭、且未生成对账账单的车次；失败只落 status=2 并告警，不抛出 */
    @Transactional(rollbackFor = Exception.class)
    @DS("master")
    public void compensateTrip(Long tripId) {
        BizTrip trip = tripMapper.selectById(tripId);
        if (trip == null) {
            return;
        }
        if (!isDeparted(trip.getTripStatus())) {
            return;
        }
        if (hasReconBill(tripId)) {
            log.warn("落货分成补偿跳过：车次已生成对账账单，避免改动已冻结金额 tripId={}", tripId);
            return;
        }
        List<BizTripWaybill> rows = tripWaybillMapper.selectList(Wrappers.<BizTripWaybill>lambdaQuery()
                .eq(BizTripWaybill::getTripId, tripId)
                .and(w -> w.isNull(BizTripWaybill::getLandingShareStatus)
                        .or().in(BizTripWaybill::getLandingShareStatus, STATUS_NONE, STATUS_FAILED))
                .orderByAsc(BizTripWaybill::getId));
        if (rows.isEmpty()) {
            return;
        }
        calc(tripId, rows, SOURCE_COMPENSATE, null, false);
    }

    /* ---------------- 内部实现 ---------------- */

    private Map<Long, String> calc(Long tripId, List<BizTripWaybill> rows, int source, Long operator,
                                   boolean blockOnConfigError) {
        Map<Long, BizTripDest> destCache = new HashMap<>();
        Map<Long, SysDept> deptCache = new HashMap<>();
        Map<String, FormulaPlan> planCache = new HashMap<>();
        Map<Long, BizWaybill> waybillCache = new HashMap<>();
        Map<Long, String> failures = new LinkedHashMap<>();
        for (BizTripWaybill row : rows) {
            try {
                RowCalc calc = compute(row, destCache, deptCache, planCache, waybillCache);
                write(row.getId(), calc, source, operator);
            } catch (BizException e) {
                if (blockOnConfigError) {
                    throw e;
                }
                markFailed(row.getId(), source, operator);
                failures.put(row.getId(), e.getMessage());
                log.error("落货分成计算失败 tripId={} unitId={} waybillNo={} 原因={}",
                        tripId, row.getId(), row.getWaybillNo(), e.getMessage());
            } catch (RuntimeException e) {
                markFailed(row.getId(), source, operator);
                failures.put(row.getId(), e.getMessage());
                log.error("落货分成计算异常 tripId={} unitId={} waybillNo={}",
                        tripId, row.getId(), row.getWaybillNo(), e);
            }
        }
        syncWaybillTotals(rows.stream().map(BizTripWaybill::getWaybillId).toList());
        return failures;
    }

    private RowCalc compute(BizTripWaybill row, Map<Long, BizTripDest> destCache, Map<Long, SysDept> deptCache,
                            Map<String, FormulaPlan> planCache, Map<Long, BizWaybill> waybillCache) {
        SysDept dept = deptOf(row, destCache, deptCache);
        if (dept == null || !Objects.equals(SETTLE_MODE_RATIO, dept.getSettleMode())) {
            // 未配置 / 一票一议：不参与落货分成，记 0 且视为已算，避免补偿任务反复捞起
            return new RowCalc(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), null, null, null);
        }
        BigDecimal ratio = dept.getSettleRatio();
        if (ratio == null || ratio.signum() < 0 || ratio.compareTo(HUNDRED) > 0) {
            throw new BizException(400, "网点【" + dept.getDeptName()
                    + "】结算比例缺失或不在 0–100 之间，请先在 机构管理-机构授权 中完善");
        }
        FormulaPlan plan = planOf(dept, planCache);
        BizWaybill waybill = waybillOf(row, waybillCache);
        if (waybill == null) {
            throw new BizException(400, "配载单元对应运单不存在：" + row.getWaybillNo());
        }
        Map<String, BigDecimal> context = reconFormulaService.waybillVariables(waybill);
        // 机构授权里维护的是百分数（20 表示 20%），公式内 RATIO 直接给小数比例 0.2，公式无需再 /100
        context.put(ReconFormulaVariables.RATIO, ratio.movePointLeft(2));
        BigDecimal share = plan.compiled().eval(context);
        if (share.signum() < 0) {
            throw new BizException(400, "网点【" + dept.getDeptName()
                    + "】落货分成计算结果为负，请检查落货分成公式与结算比例");
        }
        return new RowCalc(share.setScale(2, RoundingMode.HALF_UP), plan.formula().getId(),
                plan.formula().getVersion(), ratio);
    }

    /** 网点配置的公式或系统默认公式；解析失败属配置类错误，直接 400 */
    private FormulaPlan planOf(SysDept dept, Map<String, FormulaPlan> cache) {
        Long formulaId = dept.getLandingShareFormulaId();
        String key = formulaId == null ? "default" : "id:" + formulaId;
        FormulaPlan cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        SysReconFormula formula = reconFormulaService.resolveShareFormula(formulaId);
        ReconFormulaParser.Compiled compiled = ReconFormulaParser.compile(
                formula.getExpression(), 2, true);
        FormulaPlan plan = new FormulaPlan(formula, compiled);
        cache.put(key, plan);
        return plan;
    }

    private void write(Long unitId, RowCalc calc, int source, Long operator) {
        UpdateWrapper<BizTripWaybill> update = new UpdateWrapper<>();
        update.eq("id", unitId)
                .set("landing_share", calc.share())
                .set("landing_share_formula_id", calc.formulaId())
                .set("landing_share_formula_ver", calc.formulaVer())
                .set("landing_share_ratio", calc.ratio())
                .set("landing_share_status", STATUS_DONE)
                .set("landing_share_calc_at", LocalDateTime.now())
                .set("landing_share_calc_source", source);
        if (operator != null) {
            update.set("update_by", operator);
        }
        tripWaybillMapper.update(null, update);
    }

    private void markFailed(Long unitId, int source, Long operator) {
        UpdateWrapper<BizTripWaybill> update = new UpdateWrapper<>();
        update.eq("id", unitId)
                .set("landing_share", null)
                .set("landing_share_formula_id", null)
                .set("landing_share_formula_ver", null)
                .set("landing_share_ratio", null)
                .set("landing_share_status", STATUS_FAILED)
                .set("landing_share_calc_at", LocalDateTime.now())
                .set("landing_share_calc_source", source);
        if (operator != null) {
            update.set("update_by", operator);
        }
        tripWaybillMapper.update(null, update);
    }

    /**
     * 按运单聚合回写冗余列（README §4.9.2 + §7 roll-up）：
     * <ol>
     *   <li>{@code landing_share_total = Σ已计算行的 landing_share}、
     *       {@code landing_share_calc_cnt = 已计算行数}（按 waybillId 直接归并）；</li>
     *   <li>再向上 roll-up 母单：Σ同母单所有子单 landing_share_total → 母单 landing_share_total、
     *       calc_cnt 同步，确保一票多车母单维度也能看到"该车货共落货分成"。</li>
     * </ol>
     * 只在发车/重算/补偿/取消发车四处同事务调用，避免两处写长期漂移。
     */
    private void syncWaybillTotals(Collection<Long> waybillIds) {
        Set<Long> ids = waybillIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return;
        }
        // Step 1: 直接归并 waybillId → biz_waybill.landing_share_total / calc_cnt
        List<BizTripWaybill> rows = tripWaybillMapper.selectList(Wrappers.<BizTripWaybill>lambdaQuery()
                .in(BizTripWaybill::getWaybillId, ids));
        Map<Long, BigDecimal> totals = new HashMap<>();
        Map<Long, Integer> counts = new HashMap<>();
        for (BizTripWaybill row : rows) {
            if (!Objects.equals(STATUS_DONE, row.getLandingShareStatus()) || row.getWaybillId() == null) {
                continue;
            }
            totals.merge(row.getWaybillId(), nvl(row.getLandingShare()), BigDecimal::add);
            counts.merge(row.getWaybillId(), 1, Integer::sum);
        }
        for (Long id : ids) {
            UpdateWrapper<BizWaybill> update = new UpdateWrapper<>();
            update.eq("id", id)
                    .set("landing_share_total",
                            totals.getOrDefault(id, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP))
                    .set("landing_share_calc_cnt", counts.getOrDefault(id, 0));
            waybillMapper.update(null, update);
        }

        // Step 2: 母单 roll-up——找出所有 isChild=1 且 parentId != null 的子单，
        // 对每个不同的 parentId，Σ其所有子单 landing_share_total（刚写完的 + 其他 trip 发车的），
        // 写回母单 landing_share_total / landing_share_calc_cnt。
        rollUpParentTotals(ids);
    }

    /**
     * 一票多车 roll-up（README §7）：子单 landing_share_total 写完后，
     * 按 parentId 汇总所有子单 → 母单 landing_share_total / calc_cnt。
     * 只针对这次 sync 涉及的 waybillId 集合里 isChild=1 的那些，
     * 避免全表扫；但每个 parent 的汇总会读该母单所有子单（含其他车次已算的），保证数据一致。
     */
    private void rollUpParentTotals(Set<Long> waybillIds) {
        List<BizWaybill> waybills = waybillMapper.selectBatchIds(waybillIds);
        Set<Long> touchedParentIds = new HashSet<>();
        for (BizWaybill w : waybills) {
            if (w == null) continue;
            if (Objects.equals(w.getIsChild(), 1) && w.getParentId() != null) {
                touchedParentIds.add(w.getParentId());
            }
        }
        if (touchedParentIds.isEmpty()) {
            return;
        }
        for (Long parentId : touchedParentIds) {
            List<BizWaybill> children = waybillMapper.selectList(Wrappers.<BizWaybill>lambdaQuery()
                    .eq(BizWaybill::getParentId, parentId)
                    .eq(BizWaybill::getIsChild, 1));
            BigDecimal sumTotal = BigDecimal.ZERO;
            int sumCnt = 0;
            for (BizWaybill child : children) {
                sumTotal = sumTotal.add(nvl(child.getLandingShareTotal()));
                sumCnt += child.getLandingShareCalcCnt() == null ? 0 : child.getLandingShareCalcCnt();
            }
            sumTotal = sumTotal.setScale(2, RoundingMode.HALF_UP);
            UpdateWrapper<BizWaybill> update = new UpdateWrapper<>();
            update.eq("id", parentId)
                    .set("landing_share_total", sumTotal)
                    .set("landing_share_calc_cnt", sumCnt);
            waybillMapper.update(null, update);
        }
    }

    private LandingShareTripVO load(Long tripId, Map<Long, String> failures) {
        BizTrip trip = tripMapper.selectById(tripId);
        List<BizTripWaybill> rows = rowsOfTrip(tripId);
        Map<Long, BizTripDest> destCache = new HashMap<>();
        Map<Long, SysDept> deptCache = new HashMap<>();
        LandingShareTripVO vo = new LandingShareTripVO();
        vo.setTripId(tripId);
        vo.setTripNo(trip == null ? null : trip.getTripNo());
        vo.setTripStatus(trip == null ? null : trip.getTripStatus());
        vo.setUnitCount(rows.size());
        vo.setReconBilled(hasReconBill(tripId));
        BigDecimal total = BigDecimal.ZERO;
        int calculated = 0;
        int failed = 0;
        List<LandingShareTripVO.Item> items = new ArrayList<>();
        for (BizTripWaybill row : rows) {
            SysDept dept = deptOf(row, destCache, deptCache);
            LandingShareTripVO.Item item = new LandingShareTripVO.Item();
            item.setUnitId(row.getId());
            item.setWaybillId(row.getWaybillId());
            item.setWaybillNo(row.getWaybillNo());
            item.setDestDeptId(dept == null ? null : dept.getId());
            item.setDestDeptName(dept == null ? null : dept.getDeptName());
            item.setSettleMode(dept == null ? null : dept.getSettleMode());
            item.setLandingShare(row.getLandingShare());
            item.setFormulaId(row.getLandingShareFormulaId());
            item.setFormulaVer(row.getLandingShareFormulaVer());
            item.setRatio(row.getLandingShareRatio());
            item.setStatus(row.getLandingShareStatus());
            item.setCalcAt(row.getLandingShareCalcAt());
            item.setCalcSource(row.getLandingShareCalcSource());
            if (failures != null) {
                item.setMessage(failures.get(row.getId()));
            }
            if (Objects.equals(STATUS_DONE, row.getLandingShareStatus())) {
                total = total.add(nvl(row.getLandingShare()));
                calculated++;
            }
            if (Objects.equals(STATUS_FAILED, row.getLandingShareStatus())) {
                failed++;
            }
            items.add(item);
        }
        vo.setItems(items);
        vo.setCalculatedCount(calculated);
        vo.setFailedCount(failed);
        vo.setTotalShare(total.setScale(2, RoundingMode.HALF_UP));
        return vo;
    }

    private SysDept deptOf(BizTripWaybill row, Map<Long, BizTripDest> destCache, Map<Long, SysDept> deptCache) {
        Long tripDestId = row.getTripDestId();
        if (tripDestId == null) {
            return null;
        }
        BizTripDest dest = destCache.get(tripDestId);
        if (dest == null) {
            dest = destMapper.selectById(tripDestId);
            if (dest == null) {
                return null;
            }
            destCache.put(tripDestId, dest);
        }
        Long deptId = dest.getDestDeptId();
        if (deptId == null) {
            return null;
        }
        SysDept dept = deptCache.get(deptId);
        if (dept == null) {
            dept = deptMapper.selectById(deptId);
            if (dept == null) {
                return null;
            }
            deptCache.put(deptId, dept);
        }
        return dept;
    }

    private BizWaybill waybillOf(BizTripWaybill row, Map<Long, BizWaybill> cache) {
        Long waybillId = row.getWaybillId();
        if (waybillId == null) {
            return null;
        }
        BizWaybill waybill = cache.get(waybillId);
        if (waybill == null) {
            waybill = waybillMapper.selectById(waybillId);
            if (waybill == null) {
                return null;
            }
            cache.put(waybillId, waybill);
        }
        return waybill;
    }

    private List<BizTripWaybill> rowsOfTrip(Long tripId) {
        return tripWaybillMapper.selectList(Wrappers.<BizTripWaybill>lambdaQuery()
                .eq(BizTripWaybill::getTripId, tripId)
                .orderByAsc(BizTripWaybill::getId));
    }

    private void requireDeparted(BizTrip trip) {
        if (!isDeparted(trip.getTripStatus())) {
            throw new BizException(400, "仅已发车且未关闭的车次可重算落货分成");
        }
    }

    private boolean isDeparted(Integer tripStatus) {
        return tripStatus != null
                && tripStatus >= TripEnums.TripStatus.IN_TRANSIT
                && !Objects.equals(tripStatus, TripEnums.TripStatus.CLOSED);
    }

    /** 该车次（任一子车次）是否已生成网点对账账单；V73 未执行时恒为 false */
    private boolean hasReconBill(Long tripId) {
        if (billMapper.countReconTripDestColumn() == 0) {
            return false;
        }
        try {
            return billMapper.countReconBillByTrip(tripId) > 0;
        } catch (RuntimeException e) {
            log.warn("对账占用校验失败，按未对账处理 tripId={}", tripId, e);
            return false;
        }
    }

    private void assertNoReconBill(Long tripId) {
        if (hasReconBill(tripId)) {
            throw new BizException(400, "该车次已生成网点对账账单，请先撤销对账后再操作");
        }
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
