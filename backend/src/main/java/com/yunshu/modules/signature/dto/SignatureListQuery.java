package com.yunshu.modules.signature.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 签收管理列表查询参数（GET）。
 * 与运单列表同口径：f_ 前缀列筛选、filterModes 文本匹配模式、数值/日期区间用 ~ 分隔。
 */
@Data
public class SignatureListQuery {

    /** 导出选中项：勾选记录 id 集合；非空时仅查询这些记录（优先于其它筛选） */
    private java.util.List<Long> ids;

    private int page = 1;

    private int pageSize = 20;

    private String sortBy;

    private String sortOrder;

    private String filterModes;

    private final Map<String, String> filters = new LinkedHashMap<>();

    public static SignatureListQuery from(Map<String, String> params) {
        SignatureListQuery query = new SignatureListQuery();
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
                case "sortBy" -> query.setSortBy(value.trim());
                case "sortOrder" -> query.setSortOrder(value.trim());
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
