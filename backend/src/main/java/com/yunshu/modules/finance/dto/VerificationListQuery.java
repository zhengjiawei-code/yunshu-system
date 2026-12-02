package com.yunshu.modules.finance.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 核销列表查询参数（GET）。
 * 约定：page/pageSize/sortBy/sortOrder；列筛选统一 f_&lt;key&gt; 前缀，多选逗号分隔，区间用 ~ 分隔。
 */
@Data
public class VerificationListQuery {

    private int page = 1;

    private int pageSize = 20;

    private String tab = "ALL";

    private String sortBy;

    private String sortOrder;

    private String filterModes;

    private final Map<String, String> filters = new LinkedHashMap<>();

    public static VerificationListQuery from(Map<String, String> params) {
        VerificationListQuery query = new VerificationListQuery();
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
                case "tab" -> query.setTab(value);
                case "sortBy" -> query.setSortBy(value);
                case "sortOrder" -> query.setSortOrder(value);
                case "filterModes" -> query.setFilterModes(value);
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
