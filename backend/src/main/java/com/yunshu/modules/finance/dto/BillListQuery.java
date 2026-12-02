package com.yunshu.modules.finance.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/** 账单中心列表查询（GET）；tab=audit/settle */
@Data
public class BillListQuery {

    private int page = 1;

    private int pageSize = 20;

    private String tab = "audit";

    private String sortBy;

    private String sortOrder;

    private final Map<String, String> filters = new LinkedHashMap<>();

    public static BillListQuery from(Map<String, String> params) {
        BillListQuery query = new BillListQuery();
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
