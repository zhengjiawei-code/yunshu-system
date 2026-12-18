package com.yunshu.modules.delivery.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 货物派送列表查询参数（GET）。
 * 与提货/运单列表同口径：f_ 前缀列筛选、filterModes 文本匹配模式、区间用 ~ 分隔。
 */
@Data
public class DispatchListQuery {

    private int page = 1;

    private int pageSize = 20;

    private String sortBy;

    private String sortOrder;

    private String filterModes;

    /** 导出指定ID集合；非空时仅导出这些记录，优先于筛选条件 */
    private List<Long> ids = new ArrayList<>();

    private final Map<String, String> filters = new LinkedHashMap<>();

    public static DispatchListQuery from(Map<String, String> params) {
        DispatchListQuery query = new DispatchListQuery();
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
                case "ids", "ids[]" -> query.setIds(parseLongs(value));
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

    private static List<Long> parseLongs(String value) {
        List<Long> result = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return result;
        }
        for (String part : value.split("[,，]")) {
            String item = part.trim();
            if (item.isEmpty()) {
                continue;
            }
            try {
                result.add(Long.parseLong(item));
            } catch (NumberFormatException ignored) {
                // 非法 ID 忽略
            }
        }
        return result;
    }
}
