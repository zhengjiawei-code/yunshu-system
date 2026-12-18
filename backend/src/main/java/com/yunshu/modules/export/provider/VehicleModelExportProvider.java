package com.yunshu.modules.export.provider;

import com.yunshu.modules.capacity.dto.VehicleModelQuery;
import com.yunshu.modules.capacity.service.VehicleModelService;
import com.yunshu.modules.capacity.vo.CapacityPageVO;
import com.yunshu.modules.capacity.vo.VehicleModelVO;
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
 * 车型列表导出（taskType=vehicle-model），筛选/排序与列表同口径。
 */
@Component
@RequiredArgsConstructor
public class VehicleModelExportProvider implements ExportProvider {

    public static final String TASK_TYPE = "vehicle-model";

    private static final int DEFAULT_PAGE_SIZE = 100;

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final List<ExportColumn<VehicleModelVO>> COLUMNS = List.of(
            new ExportColumn<>("modelName", "车型名称", VehicleModelVO::getModelName),
            new ExportColumn<>("lengthM", "车长(米)", VehicleModelVO::getLengthM),
            new ExportColumn<>("deptName", "归属部门", VehicleModelVO::getDeptName),
            new ExportColumn<>("usageScopeText", "使用范围", VehicleModelVO::getUsageScopeText),
            new ExportColumn<>("status", "状态", m -> Boolean.TRUE.equals(m.getStatus()) ? "启用" : "停用"),
            new ExportColumn<>("sortOrder", "排序", VehicleModelVO::getSortOrder),
            new ExportColumn<>("remark", "备注", VehicleModelVO::getRemark),
            new ExportColumn<>("updateByName", "修改人", VehicleModelVO::getUpdateByName),
            new ExportColumn<>("updateTime", "修改时间",
                    m -> m.getUpdateTime() == null ? null : m.getUpdateTime().format(DATE_TIME))
    );

    private final VehicleModelService modelService;

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String fileBaseName() {
        return "车型列表";
    }

    @Override
    public long count(ExportSnapshot snapshot) {
        return modelService.page(toQuery(snapshot, 1, 1)).getTotal();
    }

    @Override
    public void write(ExportSnapshot snapshot, RowSink sink, IntConsumer progress) {
        List<ExportColumn<VehicleModelVO>> columns = selectColumns(snapshot.getColumns());
        sink.header(columns.stream().map(ExportColumn::label).toList());

        int pageSize = normalizePageSize(snapshot.getPageSize());
        int page = 1;
        int processed = 0;
        while (true) {
            CapacityPageVO<VehicleModelVO> result = modelService.page(toQuery(snapshot, page, pageSize));
            List<VehicleModelVO> records = result.getRecords();
            if (records == null || records.isEmpty()) {
                break;
            }
            for (VehicleModelVO record : records) {
                List<Object> values = new ArrayList<>(columns.size());
                for (ExportColumn<VehicleModelVO> column : columns) {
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

    private List<ExportColumn<VehicleModelVO>> selectColumns(List<String> requested) {
        if (requested == null || requested.isEmpty()) {
            return COLUMNS;
        }
        Map<String, ExportColumn<VehicleModelVO>> index = new LinkedHashMap<>();
        COLUMNS.forEach(column -> index.put(column.key(), column));
        List<ExportColumn<VehicleModelVO>> selected = new ArrayList<>();
        LinkedHashSet<String> visited = new LinkedHashSet<>();
        for (String key : requested) {
            if (key == null || !visited.add(key)) {
                continue;
            }
            String normalized = switch (key.trim()) {
                case "usageScope" -> "usageScopeText";
                default -> key.trim();
            };
            ExportColumn<VehicleModelVO> column = index.get(normalized);
            if (column != null) {
                selected.add(column);
            }
        }
        return selected.isEmpty() ? COLUMNS : selected;
    }

    private VehicleModelQuery toQuery(ExportSnapshot snapshot, int page, int pageSize) {
        Map<String, String> filters = new LinkedHashMap<>();
        if (snapshot != null && snapshot.getFilters() != null) {
            snapshot.getFilters().forEach((key, value) -> {
                if (key == null || value == null) {
                    return;
                }
                String normalized = key.startsWith("f_") ? key.substring(2) : key;
                if ("usageScopeText".equals(normalized)) {
                    normalized = "usageScope";
                } else if ("deptName".equals(normalized)) {
                    normalized = "deptId";
                }
                filters.put(normalized, value);
            });
        }
        filters.put("page", String.valueOf(page));
        filters.put("pageSize", String.valueOf(pageSize));
        VehicleModelQuery query = VehicleModelQuery.from(filters);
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
