package com.yunshu.modules.customer.service;

import com.yunshu.modules.customer.dto.SalespersonQuery;
import com.yunshu.modules.customer.vo.SalespersonVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 业务员列表 CSV 导出：同步返回，UTF-8 BOM 保证 Excel 中文不乱码。
 * 导出走服务层 listAll（当前筛选全量）；query.ids 非空时仅导出勾选记录。
 */
@Service
@RequiredArgsConstructor
public class SalespersonCsvService {

    private final SalespersonService salespersonService;

    public byte[] exportSalespersons(SalespersonQuery query) {
        List<SalespersonVO> rows = salespersonService.listAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("业务员姓名", "电话", "所属组织", "状态", "备注", "修改时间"));
        for (SalespersonVO row : rows) {
            appendLine(csv, List.of(
                    nullSafe(row.getSalespersonName()),
                    nullSafe(row.getPhone()),
                    nullSafe(row.getDeptName()),
                    statusName(row.getStatus()),
                    nullSafe(row.getRemark()),
                    time(row.getUpdateTime())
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

    private String statusName(Integer status) {
        return status != null && status == 1 ? "启用" : "停用";
    }

    private String time(LocalDateTime value) {
        return value == null ? "" : value.toString().replace('T', ' ');
    }
}
