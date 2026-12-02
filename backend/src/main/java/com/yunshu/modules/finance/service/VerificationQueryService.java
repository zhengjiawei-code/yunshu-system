package com.yunshu.modules.finance.service;

import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.constant.FinanceEnums;
import com.yunshu.modules.finance.constant.FinanceEnums.VerifyTab;
import com.yunshu.modules.finance.dto.VerificationListQuery;
import com.yunshu.modules.finance.mapper.VerificationQueryMapper;
import com.yunshu.modules.finance.vo.VerificationPageVO;
import com.yunshu.modules.finance.vo.VerificationRowVO;
import com.yunshu.modules.finance.vo.VerificationTabVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.Collator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 核销首页查询：按 Tab 取聚合行，在服务端完成列筛选、排序、合计与分页。
 * 三态金额由接口派生（已核=已审核且已结算；核销中=待审核或已审核未结算；未核=费用−已核−核销中，下限 0）。
 */
@Service
@RequiredArgsConstructor
public class VerificationQueryService {

    private static final int MAX_ROWS = 20000;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final VerificationQueryMapper queryMapper;

    public VerificationTabVO tab(String key) {
        VerifyTab tab = VerifyTab.of(key);
        VerificationTabVO vo = new VerificationTabVO();
        vo.setKey(tab.name());
        vo.setLabel(tab.getLabel());
        vo.setGroup(tab.getGroup());
        vo.setEntity(tab.getEntity());
        vo.setBillType(tab.getBillType());
        vo.setBusinessType(tab.getBusinessType());
        vo.setDirection(tab.getDirection());
        List<VerificationTabVO.FeeColumnVO> columns = new ArrayList<>();
        for (String code : tab.getCodes()) {
            columns.add(new VerificationTabVO.FeeColumnVO(code, FinanceEnums.feeName(code), tab.signOf(code)));
        }
        vo.setColumns(columns);
        return vo;
    }

    public VerificationPageVO page(VerificationListQuery query) {
        List<VerificationRowVO> sorted = loadFiltered(query);

        int pageSize = query.getPageSize() < 1 ? 20 : Math.min(query.getPageSize(), 100);
        int pageNum = Math.max(query.getPage(), 1);
        int from = Math.min((pageNum - 1) * pageSize, sorted.size());
        int to = Math.min(from + pageSize, sorted.size());

        VerificationPageVO vo = new VerificationPageVO();
        vo.setRecords(sorted.subList(from, to));
        vo.setTotal(sorted.size());
        vo.setPage(pageNum);
        vo.setPageSize(pageSize);

        Map<String, BigDecimal> summary = new LinkedHashMap<>();
        summary.put("amount", BigDecimal.ZERO);
        summary.put("verified", BigDecimal.ZERO);
        summary.put("pending", BigDecimal.ZERO);
        summary.put("remaining", BigDecimal.ZERO);
        for (VerificationRowVO row : sorted) {
            summary.merge("amount", row.getAmount(), BigDecimal::add);
            summary.merge("verified", row.getVerified(), BigDecimal::add);
            summary.merge("pending", row.getPending(), BigDecimal::add);
            summary.merge("remaining", row.getRemaining(), BigDecimal::add);
        }
        vo.setSummary(summary);
        return vo;
    }

    /** 导出用：返回当前筛选与排序下的全量行 */
    public List<VerificationRowVO> listAll(VerificationListQuery query) {
        return loadFiltered(query);
    }

    private List<VerificationRowVO> loadFiltered(VerificationListQuery query) {
        VerifyTab tab = VerifyTab.of(query.getTab());
        List<Map<String, Object>> rows = switch (tab.getEntity()) {
            case "trip" -> queryMapper.selectTripRows(tab.getCodes(), MAX_ROWS + 1);
            case "dest" -> queryMapper.selectDestRows(tab.getCodes(), MAX_ROWS + 1);
            default -> queryMapper.selectWaybillRows(tab.name(), tab.getCodes(), MAX_ROWS + 1);
        };
        if (rows.size() > MAX_ROWS) {
            throw new BizException(400, "当前筛选结果超过 " + MAX_ROWS + " 条，请缩小筛选范围后重试");
        }
        List<VerificationRowVO> all = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            all.add(toRow(row, tab));
        }
        List<VerificationRowVO> filtered = all.stream()
                .filter(row -> match(row, query.getFilters()))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        filtered.sort(comparator(query.getSortBy(), query.getSortOrder()));
        return filtered;
    }

    private VerificationRowVO toRow(Map<String, Object> row, VerifyTab tab) {
        VerificationRowVO vo = new VerificationRowVO();
        vo.setId(longValue(row.get("id")));
        vo.setSourceType("waybill".equals(tab.getEntity()) ? 1 : "trip".equals(tab.getEntity()) ? 2 : 3);
        vo.setSourceNo(str(row.get("source_no")));
        vo.setRelatedNo(str(row.get("related_no")));
        vo.setSourceName(str(row.get("source_name")));
        vo.setStatusCode(intValue(row.get("status_code")));
        vo.setDeptName(str(row.get("dept_name")));
        vo.setCreateTime(dateTime(row.get("create_time")));

        List<VerificationRowVO.FeeAmountVO> fees = new ArrayList<>();
        List<String> codes = tab.getCodes();
        for (int i = 0; i < codes.size(); i++) {
            String code = codes.get(i);
            fees.add(new VerificationRowVO.FeeAmountVO(code, FinanceEnums.feeName(code), decimal(row.get("fee_" + i))));
        }
        vo.setFees(fees);
        vo.setAmount(decimal(row.get("amount")));
        vo.setVerified(decimal(row.get("verified")));
        vo.setPending(decimal(row.get("pending")));
        vo.setRawAmount(decimal(row.get("raw_amount")));

        BigDecimal remaining = vo.getAmount().subtract(vo.getVerified()).subtract(vo.getPending());
        if (remaining.signum() < 0) {
            remaining = BigDecimal.ZERO;
        }
        vo.setRemaining(remaining);
        vo.setVerifyStatus(verifyStatus(decimal(row.get("raw_amount")),
                decimal(row.get("verified_raw")), decimal(row.get("pending_raw"))));
        vo.setSelectable(remaining.signum() > 0 && vo.getRawAmount().signum() > 0);
        return vo;
    }

    private int verifyStatus(BigDecimal rawAmount, BigDecimal rawVerified, BigDecimal rawPending) {
        if (rawAmount.signum() == 0) {
            return FinanceEnums.VERIFY_NONE;
        }
        if (rawPending.signum() > 0) {
            return FinanceEnums.VERIFY_PENDING;
        }
        if (rawVerified.signum() > 0 && rawVerified.compareTo(rawAmount) >= 0) {
            return FinanceEnums.VERIFY_DONE;
        }
        if (rawVerified.signum() > 0) {
            return FinanceEnums.VERIFY_PARTIAL;
        }
        return FinanceEnums.VERIFY_UNVERIFIED;
    }

    private boolean match(VerificationRowVO row, Map<String, String> filters) {
        if (filters == null || filters.isEmpty()) {
            return true;
        }
        for (Map.Entry<String, String> entry : filters.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (!StringUtils.hasText(value)) {
                continue;
            }
            switch (key) {
                case "sourceNo" -> {
                    String text = value.trim().toLowerCase(Locale.ROOT);
                    boolean hit = contains(row.getSourceNo(), text)
                            || contains(row.getRelatedNo(), text);
                    if (!hit) {
                        return false;
                    }
                }
                case "sourceName" -> {
                    if (!contains(row.getSourceName(), value.trim().toLowerCase(Locale.ROOT))) {
                        return false;
                    }
                }
                case "statusCode" -> {
                    if (!multiMatch(value, row.getStatusCode() == null ? "" : String.valueOf(row.getStatusCode()))) {
                        return false;
                    }
                }
                case "deptName" -> {
                    if (!multiMatch(value, row.getDeptName())) {
                        return false;
                    }
                }
                case "verifyStatus" -> {
                    if (!multiMatch(value, String.valueOf(row.getVerifyStatus()))) {
                        return false;
                    }
                }
                case "createTime" -> {
                    if (!dateMatch(value, row.getCreateTime())) {
                        return false;
                    }
                }
                case "amount" -> {
                    if (!rangeMatch(value, row.getAmount())) {
                        return false;
                    }
                }
                case "verified" -> {
                    if (!rangeMatch(value, row.getVerified())) {
                        return false;
                    }
                }
                case "pending" -> {
                    if (!rangeMatch(value, row.getPending())) {
                        return false;
                    }
                }
                case "remaining" -> {
                    if (!rangeMatch(value, row.getRemaining())) {
                        return false;
                    }
                }
                default -> {
                    if (key.startsWith("fee_")) {
                        String code = key.substring(4);
                        BigDecimal fee = feeAmount(row, code);
                        if (!rangeMatch(value, fee)) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    private BigDecimal feeAmount(VerificationRowVO row, String code) {
        for (VerificationRowVO.FeeAmountVO fee : row.getFees()) {
            if (fee.getCode().equalsIgnoreCase(code)) {
                return fee.getAmount();
            }
        }
        return BigDecimal.ZERO;
    }

    private boolean contains(String source, String text) {
        return source != null && source.toLowerCase(Locale.ROOT).contains(text);
    }

    private boolean multiMatch(String filter, String value) {
        for (String part : filter.split("[,，]")) {
            if (part.trim().equals(value)) {
                return true;
            }
        }
        return false;
    }

    private boolean dateMatch(String value, LocalDateTime time) {
        if (time == null) {
            return false;
        }
        String[] parts = value.split("~", -1);
        LocalDate day = time.toLocalDate();
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            LocalDate start = parseDate(parts[0]);
            if (start != null && day.isBefore(start)) {
                return false;
            }
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            LocalDate end = parseDate(parts[1]);
            if (end != null && day.isAfter(end)) {
                return false;
            }
        }
        return true;
    }

    private LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text.trim().substring(0, 10));
        } catch (Exception ex) {
            return null;
        }
    }

    private boolean rangeMatch(String value, BigDecimal actual) {
        String[] parts = value.split("~", -1);
        BigDecimal target = actual == null ? BigDecimal.ZERO : actual;
        if (parts.length > 0 && StringUtils.hasText(parts[0])) {
            BigDecimal min = decimal(parts[0].trim());
            if (target.compareTo(min) < 0) {
                return false;
            }
        }
        if (parts.length > 1 && StringUtils.hasText(parts[1])) {
            BigDecimal max = decimal(parts[1].trim());
            if (target.compareTo(max) > 0) {
                return false;
            }
        }
        return true;
    }

    private Comparator<VerificationRowVO> comparator(String sortBy, String sortOrder) {
        boolean desc = "desc".equalsIgnoreCase(sortOrder);
        Collator collator = Collator.getInstance(Locale.CHINA);
        Comparator<VerificationRowVO> comparator = switch (sortBy == null ? "" : sortBy) {
            case "sourceNo" -> Comparator.comparing((VerificationRowVO row) -> nullSafe(row.getSourceNo()), collator);
            case "sourceName" -> Comparator.comparing((VerificationRowVO row) -> nullSafe(row.getSourceName()), collator);
            case "statusCode" -> Comparator.comparing(row -> row.getStatusCode() == null ? 0 : row.getStatusCode());
            case "deptName" -> Comparator.comparing((VerificationRowVO row) -> nullSafe(row.getDeptName()), collator);
            case "verifyStatus" -> Comparator.comparing(VerificationRowVO::getVerifyStatus);
            case "amount" -> Comparator.comparing(VerificationRowVO::getAmount);
            case "verified" -> Comparator.comparing(VerificationRowVO::getVerified);
            case "pending" -> Comparator.comparing(VerificationRowVO::getPending);
            case "remaining" -> Comparator.comparing(VerificationRowVO::getRemaining);
            case "createTime" -> Comparator.comparing(row -> row.getCreateTime() == null ? LocalDateTime.MIN : row.getCreateTime());
            default -> {
                if (sortBy != null && sortBy.startsWith("fee_")) {
                    String code = sortBy.substring(4);
                    yield Comparator.comparing(row -> feeAmount(row, code));
                }
                yield Comparator.comparing(row -> row.getCreateTime() == null ? LocalDateTime.MIN : row.getCreateTime());
            }
        };
        comparator = comparator.thenComparing(row -> row.getId() == null ? 0L : row.getId());
        return desc ? comparator.reversed() : comparator;
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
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

    private LocalDateTime dateTime(Object value) {
        if (value instanceof LocalDateTime time) {
            return time;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.util.Date date) {
            return new Timestamp(date.getTime()).toLocalDateTime();
        }
        if (value instanceof String text && text.length() >= 19) {
            try {
                return LocalDateTime.parse(text.substring(0, 19).replace(' ', 'T'));
            } catch (Exception ex) {
                return null;
            }
        }
        return null;
    }
}
