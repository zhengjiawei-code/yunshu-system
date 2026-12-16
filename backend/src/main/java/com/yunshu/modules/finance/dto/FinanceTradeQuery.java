package com.yunshu.modules.finance.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/** 收支交易明细列表查询（GET）；筛选参数沿用 f_&lt;key&gt; 约定 */
@Data
public class FinanceTradeQuery {

    private int page = 1;

    private int pageSize = 20;

    private String sortBy;

    private String sortOrder;

    /** 全局搜索：流水号 / 交易单号 / 结算编号 / 账单号 四合一模糊 */
    private String keyword;

    private final Map<String, String> filters = new LinkedHashMap<>();

    public static FinanceTradeQuery from(Map<String, String> params) {
        FinanceTradeQuery query = new FinanceTradeQuery();
        if (params == null || params.isEmpty()) {
            return query;
        }
        params.forEach((key, value) -> {
            if (key == null || value == null) {
                return;
            }
            switch (key) {
                case "page" -> query.setPage(parseInt(value, 1));
                case "pageSize" -> query.setPageSize(parseInt(value, 20));
                case "sortBy" -> query.setSortBy(value);
                case "sortOrder" -> query.setSortOrder(value);
                case "keyword" -> query.setKeyword(value);
                default -> {
                    if (key.startsWith("f_") && key.length() > 2) {
                        query.filters.put(key.substring(2), value);
                    }
                }
            }
        });
        return query;
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception ex) {
            return fallback;
        }
    }
}
