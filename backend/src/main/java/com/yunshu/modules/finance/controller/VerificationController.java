package com.yunshu.modules.finance.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.finance.dto.StartVerificationRequest;
import com.yunshu.modules.finance.dto.VerificationListQuery;
import com.yunshu.modules.finance.service.FinanceCsvService;
import com.yunshu.modules.finance.service.VerificationQueryService;
import com.yunshu.modules.finance.service.VerificationService;
import com.yunshu.modules.finance.vo.BillDetailVO;
import com.yunshu.modules.finance.vo.VerificationPageVO;
import com.yunshu.modules.finance.vo.VerificationTabVO;
import com.yunshu.modules.finance.vo.WaybillVerifyInfoVO;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 财务管理 · 核销管理 */
@Tag(name = "财务管理-核销管理")
@RestController
@RequestMapping("/api/v1/finance/verification")
@RequiredArgsConstructor
public class VerificationController {

    private final VerificationQueryService queryService;
    private final VerificationService verificationService;
    private final FinanceCsvService csvService;

    @Operation(summary = "核销首页分页：11 个 Tab，列筛选/排序/合计")
    @GetMapping("/page")
    public ApiResult<VerificationPageVO> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(queryService.page(VerificationListQuery.from(params)));
    }

    @Operation(summary = "Tab 费用列定义")
    @GetMapping("/options/{tab}")
    public ApiResult<VerificationTabVO> options(@PathVariable String tab) {
        return ApiResult.ok(queryService.tab(tab));
    }

    @Operation(summary = "发起核销：一张账单承载多张单据")
    @PostMapping("/start")
    public ApiResult<BillDetailVO> start(@RequestBody StartVerificationRequest request,
                                         @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(verificationService.start(request, idemKey));
    }

    @Operation(summary = "核销明细导出 CSV")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Map<String, String> params) {
        byte[] data = csvService.exportVerification(VerificationListQuery.from(params));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=verification.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(data);
    }

    @Operation(summary = "运单详情核销信息：一个费用项一行")
    @GetMapping("/waybill/{waybillId}/verify-info")
    public ApiResult<WaybillVerifyInfoVO> waybillVerifyInfo(@PathVariable Long waybillId,
                                                            @RequestParam Map<String, String> params) {
        return ApiResult.ok(queryService.waybillInfo(waybillId, VerificationListQuery.from(params)));
    }

    @Operation(summary = "运单详情核销信息导出 CSV")
    @GetMapping("/waybill/{waybillId}/verify-info/export")
    public ResponseEntity<byte[]> exportWaybillVerifyInfo(@PathVariable Long waybillId,
                                                          @RequestParam Map<String, String> params) {
        byte[] data = csvService.exportWaybillVerifyInfo(waybillId, VerificationListQuery.from(params));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=waybill-verification.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(data);
    }
}
