package com.yunshu.modules.transfer.service;

import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.transfer.dto.TransferOutListQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 货物转出列表 CSV 导出：同步返回，UTF-8 BOM 保证 Excel 中文不乱码。
 * 列与前端列表默认可见列一致；导出口径 = 当前筛选全量，query.ids 非空时只导勾选记录。
 */
@Service
@RequiredArgsConstructor
public class TransferOutCsvService {

    private final TransferOutQueryService transferOutQueryService;

    public byte[] exportTransferOut(TransferOutListQuery query) {
        List<BizWaybill> rows = transferOutQueryService.listAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("运单号", "外转状态", "客户名称", "收货人", "收货电话", "收货地址",
                "目的网点", "承运商", "联系人", "联系电话", "外转单号",
                "外转费", "外转送货费", "费用合计", "转出时间", "签收人", "签收时间", "到站时间", "开单时间"));
        for (BizWaybill row : rows) {
            BigDecimal transferFee = nvl(row.getTransferFee());
            BigDecimal deliveryFee = nvl(row.getTransferDeliveryFee());
            appendLine(csv, List.of(
                    nullSafe(row.getWaybillNo()),
                    transferStatusName(row.getTransferStatus()),
                    nullSafe(row.getCustomerName()),
                    nullSafe(row.getReceiverName()),
                    nullSafe(row.getReceiverPhone()),
                    nullSafe(row.getReceiverAddress()),
                    nullSafe(row.getDestName()),
                    nullSafe(row.getCarrierName()),
                    nullSafe(row.getCarrierContact()),
                    nullSafe(row.getCarrierPhone()),
                    nullSafe(row.getTransferNo()),
                    money(transferFee),
                    money(deliveryFee),
                    money(transferFee.add(deliveryFee)),
                    time(row.getTransferTime()),
                    nullSafe(row.getSignName()),
                    time(row.getSignTime()),
                    time(row.getArriveTime()),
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

    private String money(BigDecimal value) {
        return value == null ? "" : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /** 外转状态：0 待转出 / 2 已转出 / 3 已签收（与列表文案一致） */
    private String transferStatusName(Integer value) {
        if (value == null) {
            return "";
        }
        return switch (value) {
            case 0 -> "待转出";
            case 2 -> "已转出";
            case 3 -> "已签收";
            default -> "";
        };
    }
}
