package com.yunshu.modules.delivery.service;

import com.yunshu.modules.delivery.dto.DispatchListQuery;
import com.yunshu.modules.operation.constant.WaybillEnums;
import com.yunshu.modules.operation.entity.BizWaybill;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 货物派送列表 CSV 导出：同步返回，UTF-8 BOM 保证 Excel 中文不乱码。
 * 列与前端列表默认可见列一致；导出口径 = 当前筛选全量，query.ids 非空时只导勾选记录。
 */
@Service
@RequiredArgsConstructor
public class DispatchCsvService {

    private final DispatchQueryService dispatchQueryService;

    public byte[] exportDispatch(DispatchListQuery query) {
        List<BizWaybill> rows = dispatchQueryService.listAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("运单号", "运单状态", "关联单号", "客户名称", "到站时间", "支付方式",
                "送货类型", "送货车型", "收货人", "收货电话", "收货地址", "货物名称",
                "数量", "重量(kg)", "体积(m³)", "到付运费", "代收货款", "派送费", "派送其他费",
                "回单", "等通知"));
        for (BizWaybill row : rows) {
            appendLine(csv, List.of(
                    nullSafe(row.getWaybillNo()),
                    nullSafe(WaybillEnums.Status.labelOf(row.getStatus())),
                    nullSafe(row.getRelatedNo()),
                    nullSafe(row.getCustomerName()),
                    time(row.getArriveTime()),
                    nullSafe(WaybillEnums.PayMethod.labelOf(row.getPayMethod())),
                    deliveryTypeName(row.getDeliveryType()),
                    nullSafe(row.getDeliveryVehicleType()),
                    nullSafe(row.getReceiverName()),
                    nullSafe(row.getReceiverPhone()),
                    nullSafe(row.getReceiverAddress()),
                    nullSafe(row.getGoodsName()),
                    number(row.getQuantity() == null ? null : BigDecimal.valueOf(row.getQuantity())),
                    number(row.getWeight()),
                    number(row.getVolume()),
                    money(row.getCollectFee()),
                    money(row.getCodAmount()),
                    money(row.getDispatchFee()),
                    money(row.getDispatchOtherFee()),
                    yesNo(row.getNeedReceipt()),
                    yesNo(row.getWaitNotice())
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

    private String yesNo(Integer value) {
        if (value == null) {
            return "";
        }
        return value == 1 ? "是" : "否";
    }

    private String deliveryTypeName(Integer value) {
        if (value == null) {
            return "";
        }
        return value == 1 ? "专车配送" : value == 2 ? "拼车配送" : "";
    }
}
