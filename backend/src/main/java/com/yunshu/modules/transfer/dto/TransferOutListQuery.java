package com.yunshu.modules.transfer.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 货物转出列表查询参数（GET）。
 * 与派送/运单列表同口径：f_ 前缀列筛选、filterModes 文本匹配模式、区间用 ~ 分隔。
 */
@Data
public class TransferOutListQuery {

    private int page = 1;

    private int pageSize = 20;

    private String sortBy;

    private String sortOrder;

    private String filterModes;

    private final Map<String, String> filters = new LinkedHashMap<>();

    public static TransferOutListQuery from(Map<String, String> params) {
        TransferOutListQuery query = new TransferOutListQuery();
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
