package com.yunshu.modules.export.provider;

import com.yunshu.modules.capacity.dto.VehicleQuery;
import com.yunshu.modules.capacity.service.VehicleService;
import com.yunshu.modules.capacity.vo.CapacityPageVO;
import com.yunshu.modules.capacity.vo.VehicleVO;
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
 * 车辆列表导出（taskType=vehicle），筛选/排序与列表同口径。
 */
@Component
@RequiredArgsConstructor
public class VehicleExportProvider implements ExportProvider {

    public static final String TASK_TYPE = "vehicle";

    private static final int DEFAULT_PAGE_SIZE = 100;

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final List<ExportColumn<VehicleVO>> COLUMNS = List.of(
            new ExportColumn<>("plateNo", "车牌号", VehicleVO::getPlateNo),
            new ExportColumn<>("vehicleCategoryText", "车辆类型", VehicleVO::getVehicleCategoryText),
            new ExportColumn<>("modelName", "车型", v -> v.getModelName() == null ? v.getVehicleType() : v.getModelName()),
            new ExportColumn<>("modelLengthM", "车长(米)", VehicleVO::getModelLengthM),
            new ExportColumn<>("vehicleLoad", "额定重量(kg)", VehicleVO::getVehicleLoad),
            new ExportColumn<>("vehicleVolume", "额定体积(m³)", VehicleVO::getVehicleVolume),
            new ExportColumn<>("energyTypeText", "能源类型", VehicleVO::getEnergyTypeText),
            new ExportColumn<>("fleetOwnershipText", "车队归属", VehicleVO::getFleetOwnershipText),
            new ExportColumn<>("deptName", "归属部门", VehicleVO::getDeptName),
            new ExportColumn<>("usageScopeText", "使用范围", VehicleVO::getUsageScopeText),
            new ExportColumn<>("driverName", "司机", VehicleVO::getDriverName),
            new ExportColumn<>("driverPhone", "司机电话", VehicleVO::getDriverPhone),
            new ExportColumn<>("status", "状态", v -> Boolean.TRUE.equals(v.getStatus()) ? "启用" : "停用"),
            new ExportColumn<>("remark", "备注", VehicleVO::getRemark),
            new ExportColumn<>("updateByName", "修改人", VehicleVO::getUpdateByName),
            new ExportColumn<>("updateTime", "修改时间",
                    v -> v.getUpdateTime() == null ? null : v.getUpdateTime().format(DATE_TIME))
    );

    private final VehicleService vehicleService;

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String fileBaseName() {
        return "车辆列表";
    }

    @Override
    public long count(ExportSnapshot snapshot) {
        return vehicleService.page(toQuery(snapshot, 1, 1)).getTotal();
    }

    @Override
    public void write(ExportSnapshot snapshot, RowSink sink, IntConsumer progress) {
        List<ExportColumn<VehicleVO>> columns = selectColumns(snapshot.getColumns());
        sink.header(columns.stream().map(ExportColumn::label).toList());

        int pageSize = normalizePageSize(snapshot.getPageSize());
        int page = 1;
        int processed = 0;
        while (true) {
            CapacityPageVO<VehicleVO> result = vehicleService.page(toQuery(snapshot, page, pageSize));
            List<VehicleVO> records = result.getRecords();
            if (records == null || records.isEmpty()) {
                break;
            }
            for (VehicleVO record : records) {
                List<Object> values = new ArrayList<>(columns.size());
                for (ExportColumn<VehicleVO> column : columns) {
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

    private List<ExportColumn<VehicleVO>> selectColumns(List<String> requested) {
        if (requested == null || requested.isEmpty()) {
            return COLUMNS;
        }
        Map<String, ExportColumn<VehicleVO>> index = new LinkedHashMap<>();
        COLUMNS.forEach(column -> index.put(column.key(), column));
        List<ExportColumn<VehicleVO>> selected = new ArrayList<>();
        LinkedHashSet<String> visited = new LinkedHashSet<>();
        for (String key : requested) {
            if (key == null || !visited.add(key)) {
                continue;
            }
            String normalized = switch (key.trim()) {
                case "vehicleType", "vehicleTypeText" -> "modelName";
                case "vehicleCategory" -> "vehicleCategoryText";
                case "energyType" -> "energyTypeText";
                case "fleetOwnership" -> "fleetOwnershipText";
                case "usageScope" -> "usageScopeText";
                default -> key.trim();
            };
            ExportColumn<VehicleVO> column = index.get(normalized);
            if (column != null) {
                selected.add(column);
            }
        }
        return selected.isEmpty() ? COLUMNS : selected;
    }

    private VehicleQuery toQuery(ExportSnapshot snapshot, int page, int pageSize) {
        Map<String, String> filters = new LinkedHashMap<>();
        if (snapshot != null && snapshot.getFilters() != null) {
            snapshot.getFilters().forEach((key, value) -> {
                if (key == null || value == null) {
                    return;
                }
                String normalized = key.startsWith("f_") ? key.substring(2) : key;
                if ("vehicleCategoryText".equals(normalized)) {
                    normalized = "vehicleCategory";
                } else if ("energyTypeText".equals(normalized)) {
                    normalized = "energyType";
                } else if ("fleetOwnershipText".equals(normalized)) {
                    normalized = "fleetOwnership";
                } else if ("usageScopeText".equals(normalized)) {
                    normalized = "usageScope";
                } else if ("deptName".equals(normalized)) {
                    normalized = "deptId";
                }
                filters.put(normalized, value);
            });
        }
        filters.put("page", String.valueOf(page));
        filters.put("pageSize", String.valueOf(pageSize));
        VehicleQuery query = VehicleQuery.from(filters);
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
