package com.yunshu.modules.export.provider;

import com.yunshu.modules.export.dto.ExportSnapshot;
import com.yunshu.modules.signature.dto.SignatureListQuery;
import com.yunshu.modules.signature.service.SignatureQueryService;
import com.yunshu.modules.signature.vo.SignaturePageVO;
import com.yunshu.modules.signature.vo.SignatureWaybillVO;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/** 运单签收两个 Tab 的导出基类：复用列表查询，筛选/排序/数据权限完全一致。 */
abstract class AbstractSignatureWaybillExportProvider implements ExportProvider {

    protected static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final int REQUEST_PAGE_SIZE = 1000;

    protected final SignatureQueryService queryService;

    protected AbstractSignatureWaybillExportProvider(SignatureQueryService queryService) {
        this.queryService = queryService;
    }

    protected abstract SignaturePageVO page(SignatureListQuery query);

    protected abstract List<ExportColumn<SignatureWaybillVO>> columns();

    @Override
    public long count(ExportSnapshot snapshot) {
        return page(toQuery(snapshot, 1, 1)).getTotal();
    }

    @Override
    public void write(ExportSnapshot snapshot, RowSink sink, IntConsumer progress) {
        List<ExportColumn<SignatureWaybillVO>> columns = selectColumns(snapshot.getColumns());
        sink.header(columns.stream().map(ExportColumn::label).toList());

        int page = 1;
        int processed = 0;
        while (true) {
            SignaturePageVO result = page(toQuery(snapshot, page, REQUEST_PAGE_SIZE));
            List<SignatureWaybillVO> records = result.getData();
            if (records == null || records.isEmpty()) {
                break;
            }
            for (SignatureWaybillVO record : records) {
                List<Object> values = new ArrayList<>(columns.size());
                for (ExportColumn<SignatureWaybillVO> column : columns) {
                    values.add(column.valueOf(record));
                }
                sink.row(values);
            }
            processed += records.size();
            progress.accept(processed);
            long effective = result.getPageSize();
            if (effective <= 0 || records.size() < effective) {
                break;
            }
            page++;
        }
    }

    private List<ExportColumn<SignatureWaybillVO>> selectColumns(List<String> requested) {
        List<ExportColumn<SignatureWaybillVO>> all = columns();
        if (requested == null || requested.isEmpty()) {
            return all;
        }
        Map<String, ExportColumn<SignatureWaybillVO>> index = new LinkedHashMap<>();
        for (ExportColumn<SignatureWaybillVO> column : all) {
            index.put(column.key(), column);
        }
        List<ExportColumn<SignatureWaybillVO>> selected = new ArrayList<>();
        LinkedHashSet<String> visited = new LinkedHashSet<>();
        for (String key : requested) {
            if (key == null || !visited.add(key)) {
                continue;
            }
            ExportColumn<SignatureWaybillVO> column = index.get(key.trim());
            if (column != null) {
                selected.add(column);
            }
        }
        return selected.isEmpty() ? all : selected;
    }

    private SignatureListQuery toQuery(ExportSnapshot snapshot, int page, int pageSize) {
        SignatureListQuery query = new SignatureListQuery();
        query.setPage(page);
        query.setPageSize(pageSize);
        if (snapshot != null) {
            query.setSortBy(snapshot.getSortBy());
            query.setSortOrder(snapshot.getSortOrder());
            if (snapshot.getFilters() != null) {
                snapshot.getFilters().forEach((key, value) -> {
                    if (key == null || value == null) {
                        return;
                    }
                    String normalized = key.startsWith("f_") ? key.substring(2) : key;
                    query.getFilters().put(normalized, value);
                });
            }
        }
                if (snapshot != null && snapshot.getIds() != null) {
            query.setIds(snapshot.getIds());
        }
return query;
    }

    protected static String formatDateTime(LocalDateTime value) {
        return value == null ? null : value.format(DATE_TIME);
    }
}
