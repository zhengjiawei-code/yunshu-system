package com.yunshu.modules.transport.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.transport.entity.BizTrip;
import com.yunshu.modules.transport.entity.BizTripWaybill;
import com.yunshu.modules.transport.entity.BizTripWaybillFee;
import com.yunshu.modules.transport.entity.BizWaybillFee;
import com.yunshu.modules.transport.entity.SysFeeType;
import com.yunshu.modules.transport.mapper.BizTripWaybillMapper;
import com.yunshu.modules.transport.mapper.BizWaybillFeeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 统一费用明细表（biz_waybill_fee）的唯一写入入口。
 * row_type=1 来源事实；row_type=2 分摊结果；row_type=3 配载快照。
 * 0 值不落行：金额为 0 的科目只做旧行失效，不新增行。
 */
@Service
@RequiredArgsConstructor
@DS("master")
public class FeeLedgerService {

    public static final int ROW_FACT = 1;
    public static final int ROW_ALLOC = 2;
    public static final int ROW_SNAPSHOT = 3;

    public static final int LEVEL_WAYBILL = 1;
    public static final int LEVEL_TRIP = 2;
    public static final int LEVEL_DEST = 3;

    public static final int SOURCE_WAYBILL = 1;
    public static final int SOURCE_TRIP = 2;
    public static final int SOURCE_DEST = 3;
    public static final int SOURCE_DISPATCH = 4;
    public static final int SOURCE_ALLOC = 5;
    public static final int SOURCE_SNAPSHOT = 6;

    public static final String REBATE_CASH = "FEE0024";
    public static final String REBATE_OWE = "FEE0025";
    public static final String COD_FEE = "FEE0029";

    /** 运单级直达成本：不参与车次分摊，只归属该运单最后一段配载。 */
    public static final String DISPATCH_FEE = "FEE0022";
    public static final String DISPATCH_OTHER_FEE = "FEE0026";
    public static final String TRANSFER_FEE = "FEE0023";
    public static final String TRANSFER_DELIVERY_FEE = "FEE0027";

    public static final List<String> DIRECT_COST_CODES = List.of(
            DISPATCH_FEE, DISPATCH_OTHER_FEE, TRANSFER_FEE, TRANSFER_DELIVERY_FEE);

    /** 运单级来源事实重建范围：收入构成 + 返款 + 代收；派送/外转由各自入口维护，不能在此被清掉。 */
    private static final List<String> WAYBILL_FACT_CODES = List.of(
            "INC05", "INC06", "INC07", "INC08", "INC09", "INC10", "INC11",
            REBATE_CASH, REBATE_OWE, COD_FEE);

    private static final Map<String, String> INCOME_NAMES = new LinkedHashMap<>();
    private static final Map<String, Integer> INCOME_SORT = new LinkedHashMap<>();

    static {
        INCOME_NAMES.put("INC05", "运费");
        INCOME_NAMES.put("INC06", "送货费");
        INCOME_NAMES.put("INC07", "提货费");
        INCOME_NAMES.put("INC08", "其他费");
        INCOME_NAMES.put("INC09", "回单费");
        INCOME_NAMES.put("INC10", "制单费");
        INCOME_NAMES.put("INC11", "保费");
        int sort = 10;
        for (String code : INCOME_NAMES.keySet()) {
            INCOME_SORT.put(code, sort);
            sort += 10;
        }
    }

    private final BizWaybillFeeMapper feeMapper;
    private final BizWaybillMapper waybillMapper;
    private final BizTripWaybillMapper tripWaybillMapper;

    /* ---------------- 运单级来源事实 ---------------- */

    public void replaceWaybillFacts(BizWaybill waybill) {
        if (waybill == null || waybill.getId() == null) {
            return;
        }
        markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                .eq(BizWaybillFee::getRowType, ROW_FACT)
                .eq(BizWaybillFee::getFeeLevel, LEVEL_WAYBILL)
                .eq(BizWaybillFee::getWaybillId, waybill.getId())
                .in(BizWaybillFee::getFeeCode, WAYBILL_FACT_CODES));

        Map<String, BigDecimal> incomes = waybillIncome(waybill);
        for (Map.Entry<String, BigDecimal> entry : incomes.entrySet()) {
            upsertFact(waybill, entry.getKey(), INCOME_NAMES.get(entry.getKey()), 1, entry.getValue(),
                    true, 1, INCOME_SORT.get(entry.getKey()), SOURCE_WAYBILL);
        }
        upsertFact(waybill, REBATE_CASH, "现返", 2, nvl(waybill.getCashBack()),
                false, 2, 80, SOURCE_WAYBILL);
        upsertFact(waybill, REBATE_OWE, "欠返", 2, nvl(waybill.getOweBack()),
                false, 2, 90, SOURCE_WAYBILL);
        upsertFact(waybill, COD_FEE, "代收货款", 3, nvl(waybill.getCodAmount()),
                false, null, 100, SOURCE_WAYBILL);
    }

    private void upsertFact(BizWaybill waybill, String code, String name, int category,
                            BigDecimal amount, boolean profitEnabled, Integer direction,
                            Integer sortOrder, int source) {
        if (amount == null || amount.signum() == 0) {
            return;
        }
        BizWaybillFee fee = base(ROW_FACT, LEVEL_WAYBILL, waybill.getId(), 0L, 0L, 0L,
                code, name, category, amount, source, waybill.getDeptId());
        fee.setWaybillNo(waybill.getWaybillNo());
        fee.setProfitEnabled(profitEnabled);
        fee.setProfitDirection(direction);
        fee.setSortOrder(sortOrder);
        feeMapper.upsert(fee);
    }

    public Map<String, BigDecimal> waybillIncome(BizWaybill waybill) {
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        if (waybill == null) {
            return map;
        }
        map.put("INC05", nvl(waybill.getFreightFee()));
        map.put("INC06", nvl(waybill.getDeliveryFee()));
        map.put("INC07", nvl(waybill.getPickupFee()));
        map.put("INC08", nvl(waybill.getOtherFee()));
        map.put("INC09", nvl(waybill.getReceiptFee()));
        map.put("INC10", nvl(waybill.getMakeBillFee()));
        map.put("INC11", nvl(waybill.getInsuranceFee()));
        return map;
    }

    /* ---------------- 派送费/派送其他费（运单级直达成本） ---------------- */

    /**
     * 派送任务保存后同步台账：派送费/派送其他费按「运单 + 科目」唯一一行。
     * 金额为 0 时假删（deleted=1）保留审计，再次录入由唯一键 upsert 恢复。
     */
    public void replaceDispatchFacts(BizWaybill waybill, BigDecimal dispatchFee,
                                     BigDecimal dispatchOtherFee, Long operatorId) {
        if (waybill == null || waybill.getId() == null) {
            return;
        }
        upsertDirectCost(waybill, DISPATCH_FEE, "派送费", 17, dispatchFee, SOURCE_DISPATCH, operatorId);
        upsertDirectCost(waybill, DISPATCH_OTHER_FEE, "派送其他费", 18, dispatchOtherFee,
                SOURCE_DISPATCH, operatorId);
    }

    /**
     * 外转费/外转送货费：按「运单 + 科目」唯一一行，来源=开单/改单。
     * 金额为 0 时假删；取消外转由 {@link #invalidateTransferFacts} 写失效原因。
     */
    public void replaceTransferFacts(BizWaybill waybill, BigDecimal transferFee,
                                     BigDecimal transferDeliveryFee, String transferNo, Long operatorId) {
        if (waybill == null || waybill.getId() == null) {
            return;
        }
        replaceTransferCost(waybill, TRANSFER_FEE, "外转费", 19, transferFee, transferNo, operatorId);
        replaceTransferCost(waybill, TRANSFER_DELIVERY_FEE, "外转送货费", 20, transferDeliveryFee,
                transferNo, operatorId);
    }

    /** 取消外转：两项费用行假删并写失效原因，保留审计。 */
    public void invalidateTransferFacts(Long waybillId, String reason) {
        if (waybillId == null) {
            return;
        }
        feeMapper.update(null, new UpdateWrapper<BizWaybillFee>()
                .eq("row_type", ROW_FACT)
                .eq("fee_level", LEVEL_WAYBILL)
                .eq("waybill_id", waybillId)
                .in("fee_code", List.of(TRANSFER_FEE, TRANSFER_DELIVERY_FEE))
                .set("deleted", 1)
                .set("fee_status", 2)
                .set("invalid_reason", reason));
    }

    private void replaceTransferCost(BizWaybill waybill, String code, String name, int sortOrder,
                                     BigDecimal amount, String transferNo, Long operatorId) {
        if (amount == null || amount.signum() == 0) {
            markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                    .eq(BizWaybillFee::getRowType, ROW_FACT)
                    .eq(BizWaybillFee::getFeeLevel, LEVEL_WAYBILL)
                    .eq(BizWaybillFee::getWaybillId, waybill.getId())
                    .eq(BizWaybillFee::getFeeCode, code));
            return;
        }
        BizWaybillFee fee = base(ROW_FACT, LEVEL_WAYBILL, waybill.getId(), 0L, 0L, 0L,
                code, name, 2, amount, SOURCE_WAYBILL, waybill.getDeptId());
        fee.setWaybillNo(waybill.getWaybillNo());
        fee.setProfitEnabled(true);
        fee.setProfitDirection(2);
        fee.setSortOrder(sortOrder);
        fee.setUpdateBy(operatorId);
        fee.setRemark(transferNo == null ? "外转" : "外转 " + transferNo);
        feeMapper.upsert(fee);
    }

    /** 运单级直达成本取数：仅有效行，按运单 × 科目聚合。 */
    public Map<Long, Map<String, BigDecimal>> waybillDirectCosts(List<Long> waybillIds) {
        Map<Long, Map<String, BigDecimal>> map = new LinkedHashMap<>();
        if (waybillIds == null || waybillIds.isEmpty()) {
            return map;
        }
        List<BizWaybillFee> rows = feeMapper.selectList(Wrappers.<BizWaybillFee>lambdaQuery()
                .eq(BizWaybillFee::getRowType, ROW_FACT)
                .eq(BizWaybillFee::getFeeLevel, LEVEL_WAYBILL)
                .eq(BizWaybillFee::getFeeStatus, 1)
                .in(BizWaybillFee::getWaybillId, waybillIds)
                .in(BizWaybillFee::getFeeCode, DIRECT_COST_CODES));
        for (BizWaybillFee row : rows) {
            map.computeIfAbsent(row.getWaybillId(), key -> new LinkedHashMap<>())
                    .merge(row.getFeeCode(), nvl(row.getAmount()), BigDecimal::add);
        }
        return map;
    }

    private void upsertDirectCost(BizWaybill waybill, String code, String name, int sortOrder,
                                  BigDecimal amount, int source, Long operatorId) {
        if (amount == null || amount.signum() == 0) {
            markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                    .eq(BizWaybillFee::getRowType, ROW_FACT)
                    .eq(BizWaybillFee::getFeeLevel, LEVEL_WAYBILL)
                    .eq(BizWaybillFee::getWaybillId, waybill.getId())
                    .eq(BizWaybillFee::getFeeCode, code));
            return;
        }
        BizWaybillFee fee = base(ROW_FACT, LEVEL_WAYBILL, waybill.getId(), 0L, 0L, 0L,
                code, name, 2, amount, source, waybill.getDeptId());
        fee.setWaybillNo(waybill.getWaybillNo());
        fee.setProfitEnabled(true);
        fee.setProfitDirection(2);
        fee.setSortOrder(sortOrder);
        fee.setUpdateBy(operatorId);
        feeMapper.upsert(fee);
    }

    /* ---------------- 车次/子车次来源事实 ---------------- */

    public void replaceTripFacts(BizTrip trip, Map<String, BigDecimal> amounts,
                                 Map<String, SysFeeType> types, Long operatorId) {
        markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                .eq(BizWaybillFee::getRowType, ROW_FACT)
                .eq(BizWaybillFee::getFeeLevel, LEVEL_TRIP)
                .eq(BizWaybillFee::getTripId, trip.getId()));
        if (amounts == null || amounts.isEmpty()) {
            return;
        }
        for (Map.Entry<String, BigDecimal> entry : amounts.entrySet()) {
            SysFeeType type = types == null ? null : types.get(entry.getKey());
            if (type == null || entry.getValue() == null || entry.getValue().signum() == 0) {
                continue;
            }
            BizWaybillFee fee = base(ROW_FACT, LEVEL_TRIP, 0L, trip.getId(), 0L, 0L,
                    type.getFeeCode(), type.getFeeName(), type.getFeeCategory() == null ? 2 : type.getFeeCategory(),
                    entry.getValue(), SOURCE_TRIP, trip.getDeptId());
            fee.setProfitEnabled(Boolean.TRUE.equals(type.getProfitEnabled()));
            fee.setProfitDirection(type.getProfitDirection());
            fee.setSortOrder(type.getSortOrder() == null ? 0 : type.getSortOrder());
            fee.setUpdateBy(operatorId);
            feeMapper.upsert(fee);
        }
    }

    public void replaceDestFacts(BizTrip trip, Long destId, Map<String, BigDecimal> amounts,
                                 Map<String, SysFeeType> types, Long operatorId) {
        markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                .eq(BizWaybillFee::getRowType, ROW_FACT)
                .eq(BizWaybillFee::getFeeLevel, LEVEL_DEST)
                .eq(BizWaybillFee::getTripId, trip.getId())
                .eq(BizWaybillFee::getTripDestId, destId));
        insertDestFacts(trip, destId, amounts, types, operatorId);
    }

    /** 全量替换某车次的所有子车次费用；未提交的网点费用会被清空。 */
    public void replaceAllDestFacts(BizTrip trip, Map<Long, Map<String, BigDecimal>> destAmounts,
                                    Map<String, SysFeeType> types, Long operatorId) {
        markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                .eq(BizWaybillFee::getRowType, ROW_FACT)
                .eq(BizWaybillFee::getFeeLevel, LEVEL_DEST)
                .eq(BizWaybillFee::getTripId, trip.getId()));
        if (destAmounts == null || destAmounts.isEmpty()) {
            return;
        }
        for (Map.Entry<Long, Map<String, BigDecimal>> entry : destAmounts.entrySet()) {
            insertDestFacts(trip, entry.getKey(), entry.getValue(), types, operatorId);
        }
    }

    private void insertDestFacts(BizTrip trip, Long destId, Map<String, BigDecimal> amounts,
                                 Map<String, SysFeeType> types, Long operatorId) {
        if (amounts == null || amounts.isEmpty()) {
            return;
        }
        for (Map.Entry<String, BigDecimal> entry : amounts.entrySet()) {
            SysFeeType type = types == null ? null : types.get(entry.getKey());
            if (type == null || entry.getValue() == null || entry.getValue().signum() == 0) {
                continue;
            }
            BizWaybillFee fee = base(ROW_FACT, LEVEL_DEST, 0L, trip.getId(), destId, 0L,
                    type.getFeeCode(), type.getFeeName(), type.getFeeCategory() == null ? 2 : type.getFeeCategory(),
                    entry.getValue(), SOURCE_DEST, trip.getDeptId());
            fee.setProfitEnabled(Boolean.TRUE.equals(type.getProfitEnabled()));
            fee.setProfitDirection(type.getProfitDirection());
            fee.setSortOrder(type.getSortOrder() == null ? 0 : type.getSortOrder());
            fee.setUpdateBy(operatorId);
            feeMapper.upsert(fee);
        }
    }

    public int invalidateDestFacts(Long tripId, Long destId, List<String> codes, String reason) {
        if (codes == null || codes.isEmpty()) {
            return 0;
        }
        return feeMapper.update(null, new UpdateWrapper<BizWaybillFee>()
                .eq("row_type", ROW_FACT)
                .eq("fee_level", LEVEL_DEST)
                .eq("trip_id", tripId)
                .eq("trip_dest_id", destId)
                .in("fee_code", codes)
                .set("fee_status", 2)
                .set("invalid_reason", reason));
    }

    public List<BizWaybillFee> tripFacts(Long tripId) {
        return feeMapper.selectList(Wrappers.<BizWaybillFee>lambdaQuery()
                .eq(BizWaybillFee::getRowType, ROW_FACT)
                .eq(BizWaybillFee::getFeeLevel, LEVEL_TRIP)
                .eq(BizWaybillFee::getTripId, tripId)
                .eq(BizWaybillFee::getFeeStatus, 1)
                .orderByAsc(BizWaybillFee::getSortOrder)
                .orderByAsc(BizWaybillFee::getId));
    }

    public List<BizWaybillFee> destFacts(Long tripId, Long destId) {
        return feeMapper.selectList(Wrappers.<BizWaybillFee>lambdaQuery()
                .eq(BizWaybillFee::getRowType, ROW_FACT)
                .eq(BizWaybillFee::getFeeLevel, LEVEL_DEST)
                .eq(BizWaybillFee::getTripId, tripId)
                .eq(BizWaybillFee::getTripDestId, destId)
                .eq(BizWaybillFee::getFeeStatus, 1)
                .orderByAsc(BizWaybillFee::getSortOrder)
                .orderByAsc(BizWaybillFee::getId));
    }

    public List<BizWaybillFee> allDestFacts(Long tripId) {
        return feeMapper.selectList(Wrappers.<BizWaybillFee>lambdaQuery()
                .eq(BizWaybillFee::getRowType, ROW_FACT)
                .eq(BizWaybillFee::getFeeLevel, LEVEL_DEST)
                .eq(BizWaybillFee::getTripId, tripId)
                .eq(BizWaybillFee::getFeeStatus, 1)
                .orderByAsc(BizWaybillFee::getSortOrder)
                .orderByAsc(BizWaybillFee::getId));
    }

    public List<BizWaybillFee> destFactsByIds(java.util.Collection<Long> destIds, String feeCode) {
        if (destIds == null || destIds.isEmpty()) {
            return List.of();
        }
        return feeMapper.selectList(Wrappers.<BizWaybillFee>lambdaQuery()
                .eq(BizWaybillFee::getRowType, ROW_FACT)
                .eq(BizWaybillFee::getFeeLevel, LEVEL_DEST)
                .in(BizWaybillFee::getTripDestId, destIds)
                .eq(BizWaybillFee::getFeeCode, feeCode)
                .eq(BizWaybillFee::getFeeStatus, 1));
    }

    /* ---------------- 分摊结果 ---------------- */

    public void replaceAllocations(BizTrip trip, List<BizTripWaybillFee> rows,
                                   Map<Long, BizTripWaybill> unitById) {
        markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                .eq(BizWaybillFee::getRowType, ROW_ALLOC)
                .eq(BizWaybillFee::getTripId, trip.getId()));
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Map<String, BizWaybillFee> tripFacts = new LinkedHashMap<>();
        for (BizWaybillFee fact : tripFacts(trip.getId())) {
            tripFacts.put(fact.getFeeCode(), fact);
        }
        Map<String, BizWaybillFee> destFacts = new LinkedHashMap<>();
        for (BizWaybillFee fact : feeMapper.selectList(Wrappers.<BizWaybillFee>lambdaQuery()
                .eq(BizWaybillFee::getRowType, ROW_FACT)
                .eq(BizWaybillFee::getFeeLevel, LEVEL_DEST)
                .eq(BizWaybillFee::getTripId, trip.getId())
                .eq(BizWaybillFee::getFeeStatus, 1))) {
            destFacts.put(fact.getTripDestId() + ":" + fact.getFeeCode(), fact);
        }

        for (BizTripWaybillFee row : rows) {
            if (row.getAmount() == null || row.getAmount().signum() == 0) {
                continue;
            }
            BizTripWaybill unit = unitById == null ? null : unitById.get(row.getTripWaybillId());
            Long destId = unit == null ? 0L : nvl(unit.getTripDestId());
            BizWaybillFee parent = destFacts.get(destId + ":" + row.getFeeCode());
            if (parent == null) {
                parent = tripFacts.get(row.getFeeCode());
            }
            BizWaybillFee fee = base(ROW_ALLOC,
                    parent == null ? LEVEL_TRIP : parent.getFeeLevel(),
                    row.getWaybillId() == null ? 0L : row.getWaybillId(),
                    trip.getId(), destId, row.getTripWaybillId(),
                    row.getFeeCode(), row.getFeeName(),
                    parent == null ? 2 : parent.getFeeCategory(),
                    row.getAmount(), SOURCE_ALLOC, trip.getDeptId());
            fee.setParentFeeId(parent == null ? 0L : parent.getId());
            fee.setProfitEnabled(parent != null && Boolean.TRUE.equals(parent.getProfitEnabled()));
            fee.setProfitDirection(parent == null ? null : parent.getProfitDirection());
            fee.setAllocMethod(row.getAllocMethod());
            fee.setBasisValue(nvl(row.getBasisValue()));
            fee.setBasisTotal(nvl(row.getBasisTotal()));
            fee.setAllocRatio(nvl(row.getAllocRatio()));
            fee.setSortOrder(parent == null ? 0 : parent.getSortOrder());
            feeMapper.upsert(fee);
        }
    }

    public List<BizWaybillFee> allocations(Long tripId) {
        return feeMapper.selectList(Wrappers.<BizWaybillFee>lambdaQuery()
                .eq(BizWaybillFee::getRowType, ROW_ALLOC)
                .eq(BizWaybillFee::getTripId, tripId)
                .eq(BizWaybillFee::getFeeStatus, 1)
                .orderByAsc(BizWaybillFee::getId));
    }

    public List<BizWaybillFee> allocationsByUnit(Long tripWaybillId) {
        return feeMapper.selectList(Wrappers.<BizWaybillFee>lambdaQuery()
                .eq(BizWaybillFee::getRowType, ROW_ALLOC)
                .eq(BizWaybillFee::getTripWaybillId, tripWaybillId)
                .eq(BizWaybillFee::getFeeStatus, 1));
    }

    /* ---------------- 配载快照 ---------------- */

    public void replaceSnapshotsForWaybill(Long waybillId) {
        if (waybillId == null) {
            return;
        }
        BizWaybill waybill = waybillMapper.selectById(waybillId);
        if (waybill == null) {
            return;
        }
        List<BizTripWaybill> units = tripWaybillMapper.selectList(Wrappers.<BizTripWaybill>lambdaQuery()
                .eq(BizTripWaybill::getWaybillId, waybillId));
        for (BizTripWaybill unit : units) {
            replaceSnapshot(unit, waybill);
        }
    }

    public void replaceSnapshotForUnit(BizTripWaybill unit) {
        if (unit == null || unit.getId() == null) {
            return;
        }
        BizWaybill waybill = unit.getWaybillId() == null ? null : waybillMapper.selectById(unit.getWaybillId());
        if (waybill == null) {
            return;
        }
        replaceSnapshot(unit, waybill);
    }

    private void replaceSnapshot(BizTripWaybill unit, BizWaybill waybill) {
        markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                .eq(BizWaybillFee::getRowType, ROW_SNAPSHOT)
                .eq(BizWaybillFee::getTripWaybillId, unit.getId()));
        Map<String, BigDecimal> incomes = waybillIncome(waybill);
        for (Map.Entry<String, BigDecimal> entry : incomes.entrySet()) {
            upsertSnapshotRow(unit, waybill, entry.getKey(), INCOME_NAMES.get(entry.getKey()),
                    1, entry.getValue(), true, 1, INCOME_SORT.get(entry.getKey()));
        }
        upsertSnapshotRow(unit, waybill, REBATE_CASH, "现返", 2, nvl(waybill.getCashBack()),
                false, 2, 80);
        upsertSnapshotRow(unit, waybill, REBATE_OWE, "欠返", 2, nvl(waybill.getOweBack()),
                false, 2, 90);
    }

    private void upsertSnapshotRow(BizTripWaybill unit, BizWaybill waybill, String code, String name,
                                   int category, BigDecimal amount, boolean profitEnabled,
                                   Integer direction, Integer sortOrder) {
        if (amount == null || amount.signum() == 0) {
            return;
        }
        BizWaybillFee fee = base(ROW_SNAPSHOT, LEVEL_WAYBILL, waybill.getId(), unit.getTripId(),
                nvl(unit.getTripDestId()), unit.getId(), code, name, category, amount,
                SOURCE_SNAPSHOT, unit.getDeptId() == null ? waybill.getDeptId() : unit.getDeptId());
        fee.setWaybillNo(waybill.getWaybillNo());
        fee.setProfitEnabled(profitEnabled);
        fee.setProfitDirection(direction);
        fee.setSortOrder(sortOrder);
        feeMapper.upsert(fee);
    }

    public List<BizWaybillFee> snapshots(Long tripWaybillId) {
        return feeMapper.selectList(Wrappers.<BizWaybillFee>lambdaQuery()
                .eq(BizWaybillFee::getRowType, ROW_SNAPSHOT)
                .eq(BizWaybillFee::getTripWaybillId, tripWaybillId)
                .eq(BizWaybillFee::getFeeStatus, 1));
    }

    public void deleteSnapshotForUnit(Long tripWaybillId) {
        if (tripWaybillId == null) {
            return;
        }
        markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                .eq(BizWaybillFee::getRowType, ROW_SNAPSHOT)
                .eq(BizWaybillFee::getTripWaybillId, tripWaybillId));
    }

    /* ---------------- 统一作废 ---------------- */

    public void deleteWaybillLedger(Long waybillId) {
        if (waybillId == null) {
            return;
        }
        markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                .eq(BizWaybillFee::getWaybillId, waybillId));
        List<BizTripWaybill> units = tripWaybillMapper.selectList(Wrappers.<BizTripWaybill>lambdaQuery()
                .eq(BizTripWaybill::getWaybillId, waybillId));
        for (BizTripWaybill unit : units) {
            markDeleted(Wrappers.<BizWaybillFee>lambdaUpdate()
                    .eq(BizWaybillFee::getTripWaybillId, unit.getId()));
        }
    }

    /* ---------------- 工具 ---------------- */

    public Map<String, BigDecimal> amountsOf(List<BizWaybillFee> rows) {
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        if (rows == null) {
            return map;
        }
        for (BizWaybillFee row : rows) {
            map.merge(row.getFeeCode(), nvl(row.getAmount()), BigDecimal::add);
        }
        return map;
    }

    public Map<Long, Map<String, BigDecimal>> amountsByUnit(Long tripId, int rowType) {
        Map<Long, Map<String, BigDecimal>> map = new LinkedHashMap<>();
        List<BizWaybillFee> rows = feeMapper.selectList(Wrappers.<BizWaybillFee>lambdaQuery()
                .eq(BizWaybillFee::getRowType, rowType)
                .eq(BizWaybillFee::getTripId, tripId)
                .eq(BizWaybillFee::getFeeStatus, 1));
        for (BizWaybillFee row : rows) {
            map.computeIfAbsent(row.getTripWaybillId(), key -> new LinkedHashMap<>())
                    .merge(row.getFeeCode(), nvl(row.getAmount()), BigDecimal::add);
        }
        return map;
    }

    /** 配载快照中的收入构成（不含现返/欠返），用于车次毛利取数。 */
    public Map<Long, Map<String, BigDecimal>> snapshotIncomeByUnit(Long tripId) {
        Map<Long, Map<String, BigDecimal>> map = amountsByUnit(tripId, ROW_SNAPSHOT);
        for (Map<String, BigDecimal> amounts : map.values()) {
            amounts.remove(REBATE_CASH);
            amounts.remove(REBATE_OWE);
        }
        return map;
    }

    /** 配载快照中的返款合计，用于车次汇总。 */
    public Map<Long, BigDecimal> snapshotRebateByUnit(Long tripId) {
        Map<Long, BigDecimal> map = new LinkedHashMap<>();
        for (Map.Entry<Long, Map<String, BigDecimal>> entry
                : amountsByUnit(tripId, ROW_SNAPSHOT).entrySet()) {
            BigDecimal rebate = nvl(entry.getValue().get(REBATE_CASH))
                    .add(nvl(entry.getValue().get(REBATE_OWE)));
            map.put(entry.getKey(), rebate);
        }
        return map;
    }

    private BizWaybillFee base(int rowType, int level, Long waybillId, Long tripId, Long destId,
                               Long tripWaybillId, String code, String name, int category,
                               BigDecimal amount, int source, Long deptId) {
        BizWaybillFee fee = new BizWaybillFee();
        fee.setRowType(rowType);
        fee.setFeeLevel(level);
        fee.setWaybillId(waybillId == null ? 0L : waybillId);
        fee.setTripId(tripId == null ? 0L : tripId);
        fee.setTripDestId(destId == null ? 0L : destId);
        fee.setTripWaybillId(tripWaybillId == null ? 0L : tripWaybillId);
        fee.setParentFeeId(0L);
        fee.setFeeCode(code);
        fee.setFeeName(name);
        fee.setFeeCategory(category);
        fee.setAmount(amount == null ? BigDecimal.ZERO : amount);
        fee.setFeeStatus(1);
        fee.setProfitEnabled(false);
        fee.setAllocMethod(null);
        fee.setBasisValue(BigDecimal.ZERO);
        fee.setBasisTotal(BigDecimal.ZERO);
        fee.setAllocRatio(BigDecimal.ZERO);
        fee.setSortOrder(0);
        fee.setSource(source);
        fee.setDeptId(deptId);
        return fee;
    }

    private void markDeleted(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<BizWaybillFee> wrapper) {
        feeMapper.update(null, wrapper.set(BizWaybillFee::getDeleted, 1));
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private Long nvl(Long value) {
        return value == null ? 0L : value;
    }

    public List<String> codesOf(List<BizWaybillFee> rows) {
        List<String> codes = new ArrayList<>();
        if (rows != null) {
            for (BizWaybillFee row : rows) {
                if (!codes.contains(row.getFeeCode())) {
                    codes.add(row.getFeeCode());
                }
            }
        }
        return codes;
    }

    public boolean sameAmount(BizWaybillFee row, BigDecimal expected) {
        return row != null && Objects.equals(row.getAmount() == null ? BigDecimal.ZERO : row.getAmount(),
                expected == null ? BigDecimal.ZERO : expected);
    }
}
