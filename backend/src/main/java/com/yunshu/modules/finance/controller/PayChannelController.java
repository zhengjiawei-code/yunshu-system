package com.yunshu.modules.finance.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.finance.dto.PayChannelListQuery;
import com.yunshu.modules.finance.dto.PayChannelRequest;
import com.yunshu.modules.finance.entity.SysPayChannel;
import com.yunshu.modules.finance.service.FinanceCsvService;
import com.yunshu.modules.finance.service.PayChannelService;
import com.yunshu.modules.finance.vo.PayChannelPageVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 财务管理 · 收支方式 */
@Tag(name = "财务管理-收支方式")
@RestController
@RequestMapping("/api/v1/finance/pay-channels")
@RequiredArgsConstructor
public class PayChannelController {

    private final PayChannelService payChannelService;
    private final FinanceCsvService csvService;

    @Operation(summary = "收支方式分页")
    @GetMapping("/page")
    public ApiResult<PayChannelPageVO> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(payChannelService.page(PayChannelListQuery.from(params)));
    }

    @Operation(summary = "启用的收支方式下拉；payDirection=1收款 2付款；deptId=目标单据机构，用于使用范围过滤")
    @GetMapping("/options")
    public ApiResult<List<SysPayChannel>> options(@RequestParam(required = false) Integer payDirection,
                                                  @RequestParam(required = false) Long deptId) {
        return ApiResult.ok(payChannelService.options(payDirection, deptId));
    }

    @Operation(summary = "新增收支方式")
    @PostMapping
    public ApiResult<SysPayChannel> create(@RequestBody PayChannelRequest request) {
        return ApiResult.ok(payChannelService.create(request));
    }

    @Operation(summary = "编辑收支方式")
    @PutMapping("/{id}")
    public ApiResult<SysPayChannel> update(@PathVariable Long id, @RequestBody PayChannelRequest request) {
        return ApiResult.ok(payChannelService.update(id, request));
    }

    @Operation(summary = "启用 / 停用")
    @PutMapping("/{id}/status")
    public ApiResult<SysPayChannel> toggle(@PathVariable Long id, @RequestParam Integer status) {
        return ApiResult.ok(payChannelService.toggle(id, status));
    }

    @Operation(summary = "收支方式导出 CSV")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Map<String, String> params) {
        byte[] data = csvService.exportPayChannels(PayChannelListQuery.from(params));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=pay-channels.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(data);
    }
}
