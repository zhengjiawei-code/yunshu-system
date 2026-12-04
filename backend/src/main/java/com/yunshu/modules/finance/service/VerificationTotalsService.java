package com.yunshu.modules.finance.service;

import com.yunshu.modules.finance.entity.BizVerificationItem;
import com.yunshu.modules.finance.mapper.VerificationSourceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 核销三态金额冗余列维护：从核销明细重新汇总“已核 / 核销中”，回写来源单据。
 * 必须与触发状态变更的业务在同一事务内调用，保证账单与来源表口径一致。
 */
@Service
@RequiredArgsConstructor
public class VerificationTotalsService {

    public static final int SOURCE_WAYBILL = 1;
    public static final int SOURCE_TRIP = 2;
    public static final int SOURCE_TRIP_DEST = 3;

    private static final List<String> WAYBILL_CODES = List.of(
            "INC01", "INC02", "INC03", "INC04",
            "FEE0022", "FEE0023", "FEE0024", "FEE0025", "FEE0026", "FEE0027", "FEE0029");

    private static final List<String> TRIP_CODES = List.of("FEE0010", "FEE0011", "FEE0013");

    private static final List<String> DEST_CODES = List.of("FEE0012", "FEE0019", "FEE0020");

    private final VerificationSourceMapper sourceMapper;

    /** 按账单刷新其涉及的所有来源单据 */
    public void refreshBill(Long billId) {
        for (Map<String, Object> row : sourceMapper.selectBillSources(billId)) {
            refreshSource(intValue(row.get("source_type")), longValue(row.get("source_id")));
        }
    }

    /** 撤销账单时明细已逻辑删除，用操作前的明细列表定位来源 */
    public void refreshSources(Collection<BizVerificationItem> items) {
        Set<String> seen = new HashSet<>();
        for (BizVerificationItem item : items) {
            if (item.getSourceType() == null || item.getSourceId() == null) {
                continue;
            }
            String key = item.getSourceType() + ":" + item.getSourceId();
            if (seen.add(key)) {
                refreshSource(item.getSourceType(), item.getSourceId());
            }
        }
    }

    public void refreshSource(Integer sourceType, Long sourceId) {
        if (sourceType == null || sourceId == null) {
            return;
        }
        List<String> codes = switch (sourceType) {
            case SOURCE_TRIP -> TRIP_CODES;
            case SOURCE_TRIP_DEST -> DEST_CODES;
            default -> WAYBILL_CODES;
        };
        Map<String, BigDecimal[]> totals = new HashMap<>();
        for (Map<String, Object> row : sourceMapper.sumSourceTotals(sourceType, sourceId)) {
            String code = row.get("fee_code") == null ? "" : row.get("fee_code").toString();
            totals.put(code, new BigDecimal[]{decimal(row.get("verified")), decimal(row.get("pending"))});
        }
        List<Map<String, Object>> updates = new ArrayList<>(codes.size() * 2);
        for (String code : codes) {
            BigDecimal[] amounts = totals.get(code);
            BigDecimal verified = amounts == null ? BigDecimal.ZERO : amounts[0];
            BigDecimal pending = amounts == null ? BigDecimal.ZERO : amounts[1];
            String suffix = code.toLowerCase(Locale.ROOT);
            updates.add(Map.of("col", "verified_" + suffix, "value", verified));
            updates.add(Map.of("col", "pending_" + suffix, "value", pending));
        }
        switch (sourceType) {
            case SOURCE_TRIP -> sourceMapper.updateTripTotals(sourceId, updates);
            case SOURCE_TRIP_DEST -> sourceMapper.updateDestTotals(sourceId, updates);
            default -> sourceMapper.updateWaybillTotals(sourceId, updates);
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
}
