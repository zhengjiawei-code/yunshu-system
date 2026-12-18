package com.yunshu.modules.customer.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * 客户列表查询：兼容列表表头 f_ 前缀筛选参数。
 * 文本列支持 filterModes（等于/模糊/左右匹配/批量），区间列用 ~ 分隔。
 */
@Data
public class CustomerQuery {

    /** 导出选中项：勾选记录 id 集合；非空时仅查询这些记录（优先于其它筛选） */
    private java.util.List<Long> ids;

    private String keyword;

    private String customerCode;

    private String customerName;

    private String contactPhone;

    private String companyName;

    private String email;

    private String contactName;

    private String address;

    private String remark;

    private Integer customerNature;

    private Integer customerType;

    private Integer memberLevel;

    private Integer status;

    private Integer useScope;

    private Integer monthlyAllowed;

    private Integer signed;

    private Long deptId;

    private BigDecimal creditLimitMin;

    private BigDecimal creditLimitMax;

    private LocalDate updateTimeStart;

    private LocalDate updateTimeEnd;

    /** 签约时间起始（含）；biz_customer.sign_time 为 DATE 列 */
    private LocalDate signTimeStart;

    /** 签约时间结束（含） */
    private LocalDate signTimeEnd;

    private String filterModes;

    private String sortBy;

    private String sortOrder;

    private Integer pageNum;

    private Integer pageSize;

    public static CustomerQuery from(Map<String, String> params) {
        CustomerQuery query = new CustomerQuery();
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
                case "customerCode" -> query.setCustomerCode(text);
                case "customerName" -> query.setCustomerName(text);
                case "contactPhone" -> query.setContactPhone(text);
                case "companyName" -> query.setCompanyName(text);
                case "email" -> query.setEmail(text);
                case "contactName" -> query.setContactName(text);
                case "address" -> query.setAddress(text);
                case "remark" -> query.setRemark(text);
                case "customerNature", "nature" -> query.setCustomerNature(parseInt(text));
                case "customerType", "type" -> query.setCustomerType(parseInt(text));
                case "memberLevel", "member" -> query.setMemberLevel(parseInt(text));
                case "status" -> query.setStatus(parseInt(text));
                case "useScope" -> query.setUseScope(parseInt(text));
                case "monthlyAllowed", "monthly" -> query.setMonthlyAllowed(parseInt(text));
                case "signed", "sign" -> query.setSigned(parseInt(text));
                case "deptId", "deptName" -> query.setDeptId(parseLong(text));
                case "creditLimit" -> {
                    String[] range = splitRange(text);
                    if (range != null) {
                        query.setCreditLimitMin(parseDecimal(range[0]));
                        query.setCreditLimitMax(parseDecimal(range[1]));
                    }
                }
                case "updateTime" -> {
                    String[] range = splitRange(text);
                    if (range != null) {
                        query.setUpdateTimeStart(parseDate(range[0]));
                        query.setUpdateTimeEnd(parseDate(range[1]));
                    }
                }
                case "signTime" -> {
                    String[] range = splitRange(text);
                    if (range != null) {
                        query.setSignTimeStart(parseDate(range[0]));
                        query.setSignTimeEnd(parseDate(range[1]));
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

    private static Long parseLong(String value) {
        try {
            return value == null || value.isBlank() ? null : Long.parseLong(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private static BigDecimal parseDecimal(String value) {
        try {
            return value == null || value.isBlank() ? null : new BigDecimal(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private static LocalDate parseDate(String value) {
        try {
            return value == null || value.isBlank() ? null : LocalDate.parse(value);
        } catch (Exception ex) {
            return null;
        }
    }
}
