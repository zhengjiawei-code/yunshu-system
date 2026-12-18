package com.yunshu.modules.customer.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 业务员列表查询；兼容列表表头 f_ 前缀筛选参数 */
@Data
public class SalespersonQuery {

    /** 导出指定 ID 集合；非空时仅查询这些记录（优先于其它筛选） */
    private List<Long> ids = new ArrayList<>();

    private String keyword;

    private String salespersonName;

    private String phone;

    private String remark;

    private Integer status;

    private List<Long> deptId = new ArrayList<>();

    /** 修改时间起始（含）；来自表头 f_updateTime=起始~结束 */
    private LocalDate updateTimeStart;

    /** 修改时间结束（含） */
    private LocalDate updateTimeEnd;

    private String filterModes;

    private String sortBy;

    private String sortOrder;

    private Integer pageNum;

    private Integer pageSize;

    public static SalespersonQuery from(Map<String, String> params) {
        SalespersonQuery query = new SalespersonQuery();
        if (params == null || params.isEmpty()) {
            return query;
        }
        params.forEach((rawKey, value) -> {
            if (rawKey == null || value == null) {
                return;
            }
            String key = rawKey.startsWith("f_") ? rawKey.substring(2) : rawKey;
            String text = value.trim();
            switch (key) {
                case "page", "pageNum" -> query.setPageNum(parseInt(text));
                case "pageSize" -> query.setPageSize(parseInt(text));
                case "sortBy" -> query.setSortBy(text);
                case "sortOrder" -> query.setSortOrder(text);
                case "filterModes" -> query.setFilterModes(text);
                case "keyword" -> query.setKeyword(text);
                case "salespersonName" -> query.setSalespersonName(text);
                case "phone" -> query.setPhone(text);
                case "remark" -> query.setRemark(text);
                case "status" -> query.setStatus(parseInt(text));
                case "deptId", "deptName" -> query.setDeptId(parseLongs(text));
                case "ids", "ids[]" -> query.setIds(parseLongs(text));
                case "updateTime" -> {
                    String[] range = splitRange(text);
                    if (range != null) {
                        query.setUpdateTimeStart(parseDate(range[0]));
                        query.setUpdateTimeEnd(parseDate(range[1]));
                    }
                }
                default -> {
                }
            }
        });
        return query;
    }

    private static String[] splitRange(String text) {
        if (text == null || !text.contains("~")) {
            return null;
        }
        String[] range = text.split("~", -1);
        return range.length == 2 ? range : null;
    }

    private static Integer parseInt(String value) {
        try {
            return value == null || value.isBlank() ? null : Integer.parseInt(value);
        } catch (Exception ex) {
            return null;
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

    private static LocalDate parseDate(String value) {
        try {
            return value == null || value.isBlank() ? null : LocalDate.parse(value);
        } catch (Exception ex) {
            return null;
        }
    }
}
