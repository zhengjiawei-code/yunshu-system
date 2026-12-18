package com.yunshu.modules.export.provider;

import com.yunshu.modules.export.dto.ExportSnapshot;
import com.yunshu.modules.signature.dto.SignatureListQuery;
import com.yunshu.modules.signature.entity.BizSignCancelApply;
import com.yunshu.modules.signature.service.SignatureQueryService;
import com.yunshu.modules.signature.vo.CancelApplyPageVO;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/** 取消签收审批列表导出（taskType=signApply）。 */
@Component
public class SignApplyExportProvider implements ExportProvider {

    public static final String TASK_TYPE = "signApply";

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final int REQUEST_PAGE_SIZE = 1000;

    private static final List<ExportColumn<BizSignCancelApply>> COLUMNS = List.of(
            new ExportColumn<>("applyNo", "申请单号", BizSignCancelApply::getApplyNo),
            new ExportColumn<>("waybillNo", "运单号", BizSignCancelApply::getWaybillNo),
            new ExportColumn<>("status", "运单实时状态", BizSignCancelApply::getStatusText),
            new ExportColumn<>("beforeStatus", "签收前状态", BizSignCancelApply::getBeforeStatusText),
            new ExportColumn<>("applyReason", "取消原因", BizSignCancelApply::getApplyReason),
            new ExportColumn<>("applyUserName", "申请人", BizSignCancelApply::getApplyUserName),
            new ExportColumn<>("applyTime", "申请时间", a -> format(a.getApplyTime())),
            new ExportColumn<>("approveStatus", "审批状态", BizSignCancelApply::getApproveStatusText),
            new ExportColumn<>("approveUserName", "审批人", BizSignCancelApply::getApproveUserName),
            new ExportColumn<>("approveTime", "审批时间", a -> format(a.getApproveTime())),
            new ExportColumn<>("approveRemark", "审批意见", BizSignCancelApply::getApproveRemark),
            new ExportColumn<>("approveTip", "系统提示", BizSignCancelApply::getApproveTip)
    );

    private final SignatureQueryService queryService;

    public SignApplyExportProvider(SignatureQueryService queryService) {
        this.queryService = queryService;
    }

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String fileBaseName() {
        return "取消签收审批";
    }

    @Override
    public long count(ExportSnapshot snapshot) {
        return queryService.pageCancelApplies(toQuery(snapshot, 1, 1)).getTotal();
    }

    @Override
    public void write(ExportSnapshot snapshot, RowSink sink, IntConsumer progress) {
        List<ExportColumn<BizSignCancelApply>> columns = selectColumns(snapshot.getColumns());
        sink.header(columns.stream().map(ExportColumn::label).toList());

        int page = 1;
        int processed = 0;
        while (true) {
            CancelApplyPageVO result = queryService.pageCancelApplies(toQuery(snapshot, page, REQUEST_PAGE_SIZE));
            List<BizSignCancelApply> records = result.getData();
            if (records == null || records.isEmpty()) {
                break;
            }
            for (BizSignCancelApply record : records) {
                List<Object> values = new ArrayList<>(columns.size());
                for (ExportColumn<BizSignCancelApply> column : columns) {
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

    private List<ExportColumn<BizSignCancelApply>> selectColumns(List<String> requested) {
        if (requested == null || requested.isEmpty()) {
            return COLUMNS;
        }
        Map<String, ExportColumn<BizSignCancelApply>> index = new LinkedHashMap<>();
        for (ExportColumn<BizSignCancelApply> column : COLUMNS) {
            index.put(column.key(), column);
        }
        List<ExportColumn<BizSignCancelApply>> selected = new ArrayList<>();
        LinkedHashSet<String> visited = new LinkedHashSet<>();
        for (String key : requested) {
            if (key == null || !visited.add(key)) {
                continue;
            }
            ExportColumn<BizSignCancelApply> column = index.get(key.trim());
            if (column != null) {
                selected.add(column);
            }
        }
        return selected.isEmpty() ? COLUMNS : selected;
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

    private static String format(LocalDateTime value) {
        return value == null ? null : value.format(DATE_TIME);
    }
}
