package com.yunshu.modules.finance.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.finance.dto.FinanceTradeQuery;
import com.yunshu.modules.finance.service.FinanceCsvService;
import com.yunshu.modules.finance.service.FinanceTradeQueryService;
import com.yunshu.modules.finance.vo.FinanceTradeDetailVO;
import com.yunshu.modules.finance.vo.FinanceTradePageVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 财务管理 · 收支交易明细（只读台账，由账单中心结算生成） */
@Tag(name = "财务管理-收支交易明细")
@RestController
@RequestMapping("/api/v1/finance/trades")
@RequiredArgsConstructor
public class FinanceTradeController {

    private final FinanceTradeQueryService tradeQueryService;
    private final FinanceCsvService csvService;

    @Operation(summary = "交易流水分页（含统计卡口径）")
    @GetMapping("/page")
    public ApiResult<FinanceTradePageVO> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(tradeQueryService.page(FinanceTradeQuery.from(params)));
    }

    @Operation(summary = "交易流水详情（交易 + 关联单据 + 操作日志）")
    @GetMapping("/{id}")
    public ApiResult<FinanceTradeDetailVO> detail(@PathVariable Long id) {
        return ApiResult.ok(tradeQueryService.detail(id));
    }

    @Operation(summary = "交易流水导出 CSV")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Map<String, String> params) {
        byte[] data = csvService.exportTrades(FinanceTradeQuery.from(params));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=finance-trades.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(data);
    }
}
