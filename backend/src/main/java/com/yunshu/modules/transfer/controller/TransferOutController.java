package com.yunshu.modules.transfer.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.transfer.dto.TransferOutCancelRequest;
import com.yunshu.modules.transfer.dto.TransferOutListQuery;
import com.yunshu.modules.transfer.dto.TransferOutSaveRequest;
import com.yunshu.modules.transfer.dto.TransferOutSignRequest;
import com.yunshu.modules.transfer.service.TransferOutCsvService;
import com.yunshu.modules.transfer.service.TransferOutQueryService;
import com.yunshu.modules.transfer.service.TransferOutService;
import com.yunshu.modules.transfer.vo.TransferOutDetailVO;
import com.yunshu.modules.transfer.vo.TransferOutPageVO;
import com.yunshu.modules.transfer.vo.TransferOutResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 外转管理 · 货物转出。
 * 菜单 1701，路由 /transfer/out。
 * 权限（前端按钮）：transfer:out:add / edit / cancel / sign。
 */
@Tag(name = "外转管理-货物转出")
@RestController
@RequestMapping("/api/v1/operation/transfer")
@RequiredArgsConstructor
public class TransferOutController {

    private final TransferOutQueryService transferOutQueryService;

    private final TransferOutService transferOutService;

    private final TransferOutCsvService transferOutCsvService;

    @Operation(summary = "外转运单列表（列筛选/排序/合计）")
    @GetMapping("/page")
    public ApiResult<TransferOutPageVO> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(transferOutQueryService.page(TransferOutListQuery.from(params)));
    }

    @Operation(summary = "导出外转运单列表（当前筛选全量；传 ids 只导勾选记录）")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Map<String, String> params) {
        byte[] data = transferOutCsvService.exportTransferOut(TransferOutListQuery.from(params));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=transfer-out.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(data);
    }

    @Operation(summary = "外转详情（修改抽屉回显）")
    @GetMapping("/detail")
    public ApiResult<TransferOutDetailVO> detail(@RequestParam List<Long> waybillIds) {
        return ApiResult.ok(transferOutService.detail(waybillIds));
    }

    @Operation(summary = "新建转出（批量，原子）")
    @PostMapping
    public ApiResult<TransferOutResultVO> create(@Valid @RequestBody TransferOutSaveRequest request) {
        return ApiResult.ok(transferOutService.create(request));
    }

    @Operation(summary = "修改转出（不可增减运单）")
    @PutMapping
    public ApiResult<TransferOutResultVO> update(@Valid @RequestBody TransferOutSaveRequest request) {
        return ApiResult.ok(transferOutService.update(request));
    }

    @Operation(summary = "取消转出（批量，原子）")
    @PostMapping("/cancel")
    public ApiResult<TransferOutResultVO> cancel(@Valid @RequestBody TransferOutCancelRequest request) {
        return ApiResult.ok(transferOutService.cancel(request));
    }

    @Operation(summary = "外转签收（批量，同一收货人）")
    @PostMapping("/sign")
    public ApiResult<TransferOutResultVO> sign(@Valid @RequestBody TransferOutSignRequest request) {
        return ApiResult.ok(transferOutService.sign(request));
    }
}
