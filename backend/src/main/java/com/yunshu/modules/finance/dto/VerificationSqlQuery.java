package com.yunshu.modules.finance.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 核销列表下推 SQL 参数。
 * 由 {@link VerificationListQuery} 解析而来，所有条件均以显式字段传入 Mapper，避免动态拼接。
 */
@Data
public class VerificationSqlQuery {

    private String tab;

    private String entity;

    private List<String> codes = List.of();

    /** 金额/费用列取费用事实行（外转/派送；车次/子车次费用） */
    private boolean factAmount;

    private String sourceNo;

    /** 关联单号：仅子车次来源有值（所属车次号），与 sourceNo 分开筛选 */
    private String relatedNo;

    private String sourceName;

    private List<Integer> statusCodes = new ArrayList<>();

    private List<String> deptNames = new ArrayList<>();

    private List<Integer> verifyStatuses = new ArrayList<>();

    private LocalDate createStart;

    private LocalDate createEnd;

    private BigDecimal amountMin;

    private BigDecimal amountMax;

    private BigDecimal verifiedMin;

    private BigDecimal verifiedMax;

    private BigDecimal pendingMin;

    private BigDecimal pendingMax;

    private BigDecimal remainingMin;

    private BigDecimal remainingMax;

    /** fee code -> min / max */
    private Map<String, BigDecimal> feeMin = new LinkedHashMap<>();

    private Map<String, BigDecimal> feeMax = new LinkedHashMap<>();

    private List<Long> ids;

    /** 已白名单化的 ORDER BY 子句 */
    private String orderBy;

    private int offset;

    private int limit;

    public boolean hasFeeRange() {
        return !feeMin.isEmpty() || !feeMax.isEmpty();
    }

    public boolean hasItemRange() {
        return verifiedMin != null || verifiedMax != null
                || pendingMin != null || pendingMax != null
                || remainingMin != null || remainingMax != null;
    }
}
