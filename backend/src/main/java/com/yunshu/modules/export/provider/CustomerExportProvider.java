package com.yunshu.modules.export.provider;

import com.yunshu.modules.customer.dto.CustomerQuery;
import com.yunshu.modules.customer.service.CustomerService;
import com.yunshu.modules.customer.vo.CustomerPageVO;
import com.yunshu.modules.customer.vo.CustomerVO;
import com.yunshu.modules.export.dto.ExportSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * 客户档案导出（taskType=customer），筛选/排序与列表同口径。
 */
@Component
@RequiredArgsConstructor
public class CustomerExportProvider implements ExportProvider {

    public static final String TASK_TYPE = "customer";

    private static final int DEFAULT_PAGE_SIZE = 100;

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final List<ExportColumn<CustomerVO>> COLUMNS = List.of(
            new ExportColumn<>("customerCode", "客户编码", CustomerVO::getCustomerCode),
            new ExportColumn<>("customerName", "客户名称", CustomerVO::getCustomerName),
            new ExportColumn<>("contactPhone", "客户电话", CustomerVO::getContactPhone),
            new ExportColumn<>("customerNature", "性质", v -> natureText(v.getCustomerNature())),
            new ExportColumn<>("customerType", "类型", v -> typeText(v.getCustomerType())),
            new ExportColumn<>("memberLevel", "会员", v -> memberText(v.getMemberLevel())),
            new ExportColumn<>("companyName", "公司名称", CustomerVO::getCompanyName),
            new ExportColumn<>("deptName", "所属组织", CustomerVO::getDeptName),
            new ExportColumn<>("useScope", "使用范围", v -> scopeText(v.getUseScope())),
            new ExportColumn<>("creditLimit", "授信(元)", v -> creditLimitText(v.getCreditLimit())),
            new ExportColumn<>("creditUsed", "已用额度(元)", v -> money(v.getCreditUsed())),
            new ExportColumn<>("creditRemaining", "可用额度(元)", v -> remainingText(v.getCreditRemaining())),
            new ExportColumn<>("monthlyAllowed", "月结", v -> monthlyText(v.getMonthlyAllowed())),
            new ExportColumn<>("monthlyPeriod", "月结账期", v -> periodText(v.getMonthlyPeriod())),
            new ExportColumn<>("signed", "签约", v -> signedText(v.getSigned())),
            new ExportColumn<>("signTime", "签约时间", v -> date(v.getSignTime())),
            new ExportColumn<>("contractValidFrom", "有效期起", v -> date(v.getContractValidFrom())),
            new ExportColumn<>("contractValidTo", "有效期止", v -> date(v.getContractValidTo())),
            new ExportColumn<>("status", "状态", v -> statusText(v.getStatus())),
            new ExportColumn<>("primarySenderName", "默认发货人", CustomerVO::getPrimarySenderName),
            new ExportColumn<>("primarySenderPhone", "默认发货电话", CustomerVO::getPrimarySenderPhone),
            new ExportColumn<>("remark", "备注", CustomerVO::getRemark),
            new ExportColumn<>("createTime", "创建时间", v -> dateTime(v.getCreateTime())),
            new ExportColumn<>("updateTime", "修改时间", v -> dateTime(v.getUpdateTime()))
    );

    private final CustomerService customerService;

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String fileBaseName() {
        return "客户档案";
    }

    @Override
    public long count(ExportSnapshot snapshot) {
        return customerService.page(toQuery(snapshot, 1, 1)).getTotal();
    }

    @Override
    public void write(ExportSnapshot snapshot, RowSink sink, IntConsumer progress) {
        List<ExportColumn<CustomerVO>> columns = selectColumns(snapshot.getColumns());
        sink.header(columns.stream().map(ExportColumn::label).toList());

        int pageSize = normalizePageSize(snapshot.getPageSize());
        int page = 1;
        int processed = 0;
        while (true) {
            CustomerPageVO result = customerService.page(toQuery(snapshot, page, pageSize));
            List<CustomerVO> records = result.getRecords();
            if (records == null || records.isEmpty()) {
                break;
            }
            for (CustomerVO record : records) {
                List<Object> values = new ArrayList<>(columns.size());
                for (ExportColumn<CustomerVO> column : columns) {
                    values.add(column.valueOf(record));
                }
                sink.row(values);
            }
            processed += records.size();
            progress.accept(processed);
            if (records.size() < pageSize) {
                break;
            }
            page++;
        }
    }

    private List<ExportColumn<CustomerVO>> selectColumns(List<String> requested) {
        if (requested == null || requested.isEmpty()) {
            return COLUMNS;
        }
        Map<String, ExportColumn<CustomerVO>> index = new LinkedHashMap<>();
        COLUMNS.forEach(column -> index.put(column.key(), column));
        List<ExportColumn<CustomerVO>> selected = new ArrayList<>();
        LinkedHashSet<String> visited = new LinkedHashSet<>();
        for (String key : requested) {
            if (key == null || !visited.add(key)) {
                continue;
            }
            ExportColumn<CustomerVO> column = index.get(key.trim());
            if (column != null) {
                selected.add(column);
            }
        }
        return selected.isEmpty() ? COLUMNS : selected;
    }

    private CustomerQuery toQuery(ExportSnapshot snapshot, int page, int pageSize) {
        Map<String, String> filters = new LinkedHashMap<>();
        if (snapshot != null && snapshot.getFilters() != null) {
            snapshot.getFilters().forEach((key, value) -> {
                if (key == null || value == null) {
                    return;
                }
                String normalized = key.startsWith("f_") ? key.substring(2) : key;
                if ("deptName".equals(normalized)) {
                    normalized = "deptId";
                }
                filters.put(normalized, value);
            });
        }
        filters.put("page", String.valueOf(page));
        filters.put("pageSize", String.valueOf(pageSize));
        CustomerQuery query = CustomerQuery.from(filters);
        if (snapshot != null) {
            query.setSortBy(snapshot.getSortBy());
            query.setSortOrder(snapshot.getSortOrder());
            query.setIds(snapshot.getIds());
        }
        return query;
    }

    private int normalizePageSize(Integer pageSize) {
        if (pageSize == null || pageSize <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(Math.max(pageSize, 20), DEFAULT_PAGE_SIZE);
    }

    private static String natureText(Integer value) {
        return value != null && value == 2 ? "企业" : "个人";
    }

    private static String typeText(Integer value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case 1 -> "散户";
            case 2 -> "三方";
            case 3 -> "厂家";
            case 4 -> "项目客户";
            default -> null;
        };
    }

    private static String memberText(Integer value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case 0 -> "非会员";
            case 1 -> "普通会员";
            case 2 -> "VIP会员";
            case 3 -> "SVIP会员";
            default -> null;
        };
    }

    private static String scopeText(Integer value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case 1 -> "全部";
            case 2 -> "本机构";
            case 3 -> "本机构及下级";
            case 4 -> "指定机构";
            default -> null;
        };
    }

    private static String monthlyText(Integer value) {
        return value != null && value == 1 ? "允许" : "否";
    }

    private static String periodText(Integer value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case 1 -> "一月一结";
            case 2 -> "一月两结";
            case 3 -> "二月一结";
            case 4 -> "三月一结";
            case 5 -> "四月一结";
            default -> null;
        };
    }

    private static String signedText(Integer value) {
        return value != null && value == 1 ? "已签约" : "未签约";
    }

    private static String statusText(Integer value) {
        return value != null && value == 1 ? "启用" : "停用";
    }

    private static String creditLimitText(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            return "不限";
        }
        return money(value);
    }

    private static String remainingText(BigDecimal value) {
        return value == null ? "不限" : money(value);
    }

    private static String money(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String date(LocalDate value) {
        return value == null ? null : value.toString();
    }

    private static String dateTime(LocalDateTime value) {
        return value == null ? null : value.format(DATE_TIME);
    }
}
