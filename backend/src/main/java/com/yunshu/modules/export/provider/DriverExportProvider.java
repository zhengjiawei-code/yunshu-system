package com.yunshu.modules.export.provider;

import com.yunshu.modules.capacity.dto.DriverQuery;
import com.yunshu.modules.capacity.service.DriverService;
import com.yunshu.modules.capacity.vo.CapacityPageVO;
import com.yunshu.modules.capacity.vo.DriverVO;
import com.yunshu.modules.export.dto.ExportSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * 司机列表导出（taskType=driver），筛选/排序与列表同口径。
 */
@Component
@RequiredArgsConstructor
public class DriverExportProvider implements ExportProvider {

    public static final String TASK_TYPE = "driver";

    private static final int DEFAULT_PAGE_SIZE = 100;

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final List<ExportColumn<DriverVO>> COLUMNS = List.of(
            new ExportColumn<>("driverName", "司机姓名", DriverVO::getDriverName),
            new ExportColumn<>("driverPhone", "电话", DriverVO::getDriverPhone),
            new ExportColumn<>("deptName", "所属机构", DriverVO::getDeptName),
            new ExportColumn<>("usageScopeText", "使用范围", DriverVO::getUsageScopeText),
            new ExportColumn<>("vehicleClass", "准驾车型", DriverVO::getVehicleClass),
            new ExportColumn<>("licenseExpiryDate", "证件有效期",
                    v -> v.getLicenseExpiryDate() == null ? null : v.getLicenseExpiryDate().format(DATE)),
            new ExportColumn<>("idCardNo", "身份证号", DriverVO::getIdCardNo),
            new ExportColumn<>("status", "状态", v -> Boolean.TRUE.equals(v.getStatus()) ? "启用" : "停用"),
            new ExportColumn<>("updateByName", "修改人", DriverVO::getUpdateByName),
            new ExportColumn<>("updateTime", "修改时间",
                    v -> v.getUpdateTime() == null ? null : v.getUpdateTime().format(DATE_TIME))
    );

    private final DriverService driverService;

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String fileBaseName() {
        return "司机列表";
    }

    @Override
    public long count(ExportSnapshot snapshot) {
        return driverService.page(toQuery(snapshot, 1, 1)).getTotal();
    }

    @Override
    public void write(ExportSnapshot snapshot, RowSink sink, IntConsumer progress) {
        List<ExportColumn<DriverVO>> columns = selectColumns(snapshot.getColumns());
        sink.header(columns.stream().map(ExportColumn::label).toList());

        int pageSize = normalizePageSize(snapshot.getPageSize());
        int page = 1;
        int processed = 0;
        while (true) {
            CapacityPageVO<DriverVO> result = driverService.page(toQuery(snapshot, page, pageSize));
            List<DriverVO> records = result.getRecords();
            if (records == null || records.isEmpty()) {
                break;
            }
            for (DriverVO record : records) {
                List<Object> values = new ArrayList<>(columns.size());
                for (ExportColumn<DriverVO> column : columns) {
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

    private List<ExportColumn<DriverVO>> selectColumns(List<String> requested) {
        if (requested == null || requested.isEmpty()) {
            return COLUMNS;
        }
        Map<String, ExportColumn<DriverVO>> index = new LinkedHashMap<>();
        COLUMNS.forEach(column -> index.put(column.key(), column));
        List<ExportColumn<DriverVO>> selected = new ArrayList<>();
        LinkedHashSet<String> visited = new LinkedHashSet<>();
        for (String key : requested) {
            if (key == null || !visited.add(key)) {
                continue;
            }
            String normalized = switch (key.trim()) {
                case "usageScope" -> "usageScopeText";
                default -> key.trim();
            };
            ExportColumn<DriverVO> column = index.get(normalized);
            if (column != null) {
                selected.add(column);
            }
        }
        return selected.isEmpty() ? COLUMNS : selected;
    }

    private DriverQuery toQuery(ExportSnapshot snapshot, int page, int pageSize) {
        Map<String, String> filters = new LinkedHashMap<>();
        if (snapshot != null && snapshot.getFilters() != null) {
            snapshot.getFilters().forEach((key, value) -> {
                if (key == null || value == null) {
                    return;
                }
                String normalized = key.startsWith("f_") ? key.substring(2) : key;
                String target = switch (normalized) {
                    case "usageScopeText" -> "usageScope";
                    case "deptName" -> "deptId";
                    default -> normalized;
                };
                filters.put(target, value);
            });
        }
        filters.put("page", String.valueOf(page));
        filters.put("pageSize", String.valueOf(pageSize));
        DriverQuery query = DriverQuery.from(filters);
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
}
