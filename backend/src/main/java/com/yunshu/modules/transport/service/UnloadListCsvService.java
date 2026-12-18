package com.yunshu.modules.transport.service;

import com.yunshu.modules.transport.dto.UnloadListQuery;
import com.yunshu.modules.transport.vo.UnloadListPageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 到货卸车列表 CSV 导出：同步返回，UTF-8 BOM 保证 Excel 中文不乱码。
 * 一行 = 一个子车次，列与前端列表默认可见列一致；
 * 导出口径 = 当前筛选全量，query.ids（biz_trip_dest.id）非空时只导勾选子车次。
 */
@Service
@RequiredArgsConstructor
public class UnloadListCsvService {

    private final TripUnloadService tripUnloadService;

    public byte[] exportUnloadList(UnloadListQuery query) {
        List<UnloadListPageVO.Row> rows = tripUnloadService.listAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("车次号", "子车次号", "子车次状态", "车次名称", "始发网点", "目的网点",
                "计划发车时间", "发车时间", "计划到站时间", "到车时间", "卸车时间",
                "车牌号", "司机", "车辆型号", "运单数", "件数", "重量(kg)", "体积(m³)",
                "到站付运输费", "到站卸车费", "到站其他费", "到付运费", "代收款合计", "创建时间"));
        for (UnloadListPageVO.Row row : rows) {
            appendLine(csv, List.of(
                    nullSafe(row.getTripNo()),
                    nullSafe(row.getSubTripNo()),
                    nullSafe(row.getSubStatusName()),
                    nullSafe(row.getTripName()),
                    nullSafe(row.getOriginDeptName()),
                    nullSafe(row.getDestDeptName()),
                    time(row.getPlanDepartTime()),
                    time(row.getDepartTime()),
                    time(row.getPlanArriveTime()),
                    time(row.getArriveTime()),
                    time(row.getUnloadTime()),
                    nullSafe(row.getPlateNo()),
                    nullSafe(row.getDriverName()),
                    nullSafe(row.getVehicleType()),
                    number(row.getUnitCount() == null ? null : BigDecimal.valueOf(row.getUnitCount())),
                    number(row.getQuantity() == null ? null : BigDecimal.valueOf(row.getQuantity())),
                    number(row.getWeight()),
                    number(row.getVolume()),
                    money(row.getArrivalTransportFee()),
                    fee(row.getArrivalUnloadFee(), row.getArrivalUnloadFeeValid()),
                    fee(row.getArrivalOtherFee(), row.getArrivalOtherFeeValid()),
                    money(row.getTotalCollectFreight()),
                    money(row.getCodAmount()),
                    time(row.getCreateTime())
            ));
        }
        return withBom(csv.toString());
    }

    private void appendLine(StringBuilder csv, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(escape(values.get(i)));
        }
        csv.append("\r\n");
    }

    private String escape(String value) {
        String text = value == null ? "" : value;
        if (text.contains("\"") || text.contains(",") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private byte[] withBom(String text) {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[body.length + 3];
        result[0] = (byte) 0xEF;
        result[1] = (byte) 0xBB;
        result[2] = (byte) 0xBF;
        System.arraycopy(body, 0, result, 3, body.length);
        return result;
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private String time(LocalDateTime value) {
        return value == null ? "" : value.toString().replace('T', ' ');
    }

    private String number(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    private String money(BigDecimal value) {
        return value == null ? "" : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** 到站费用：与原列表一致，已失效的金额后加「（无效）」标记 */
    private String fee(BigDecimal value, Boolean valid) {
        if (value == null) {
            return "";
        }
        String text = money(value);
        return Boolean.FALSE.equals(valid) ? text + "（无效）" : text;
    }
}
