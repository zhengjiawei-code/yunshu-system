package com.yunshu.modules.finance.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.finance.dto.BillActionRequest;
import com.yunshu.modules.finance.dto.BillListQuery;
import com.yunshu.modules.finance.entity.BizVerificationOplog;
import com.yunshu.modules.finance.service.BillService;
import com.yunshu.modules.finance.service.FinanceCsvService;
import com.yunshu.modules.finance.vo.BillDetailVO;
import com.yunshu.modules.finance.vo.BillPageVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 财务管理 · 账单中心（核销 + 对账共用） */
@Tag(name = "财务管理-账单中心")
@RestController
@RequestMapping("/api/v1/finance/bills")
@RequiredArgsConstructor
public class BillController {

    private final BillService billService;
    private final FinanceCsvService csvService;

    @Operation(summary = "账单分页：审核 / 结算两个 Tab")
    @GetMapping("/page")
    public ApiResult<BillPageVO> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(billService.page(BillListQuery.from(params)));
    }

    @Operation(summary = "账单详情（含明细与操作日志）")
    @GetMapping("/{id}")
    public ApiResult<BillDetailVO> detail(@PathVariable Long id) {
        return ApiResult.ok(billService.detail(id));
    }

    @Operation(summary = "审核通过 / 驳回")
    @PostMapping("/{id}/audit")
    public ApiResult<BillDetailVO> audit(@PathVariable Long id, @RequestBody BillActionRequest request) {
        return ApiResult.ok(billService.audit(id, request));
    }

    @Operation(summary = "取消审核")
    @PostMapping("/{id}/cancel-audit")
    public ApiResult<BillDetailVO> cancelAudit(@PathVariable Long id, @RequestBody BillActionRequest request) {
        return ApiResult.ok(billService.cancelAudit(id, request));
    }

    @Operation(summary = "结算（整单全额）")
    @PostMapping("/{id}/settle")
    public ApiResult<BillDetailVO> settle(@PathVariable Long id,
                                          @RequestBody(required = false) BillActionRequest request) {
        return ApiResult.ok(billService.settle(id, request == null ? new BillActionRequest() : request));
    }

    @Operation(summary = "取消结算")
    @PostMapping("/{id}/cancel-settle")
    public ApiResult<BillDetailVO> cancelSettle(@PathVariable Long id, @RequestBody BillActionRequest request) {
        return ApiResult.ok(billService.cancelSettle(id, request));
    }

    @Operation(summary = "撤销账单（逻辑删除）")
    @PostMapping("/{id}/revoke")
    public ApiResult<Void> revoke(@PathVariable Long id, @RequestBody BillActionRequest request) {
        billService.revoke(id, request);
        return ApiResult.ok();
    }

    @Operation(summary = "账单操作日志")
    @GetMapping("/oplogs")
    public ApiResult<List<BizVerificationOplog>> oplogs(@RequestParam String billNo) {
        return ApiResult.ok(billService.oplogs(billNo));
    }

    @Operation(summary = "账单导出 CSV")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Map<String, String> params) {
        byte[] data = csvService.exportBills(BillListQuery.from(params));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=bills.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(data);
    }
}
