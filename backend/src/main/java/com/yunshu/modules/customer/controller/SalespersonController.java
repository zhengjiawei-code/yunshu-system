package com.yunshu.modules.customer.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.customer.dto.SalespersonQuery;
import com.yunshu.modules.customer.dto.SalespersonSaveRequest;
import com.yunshu.modules.customer.dto.CustomerStatusRequest;
import com.yunshu.modules.customer.service.SalespersonCsvService;
import com.yunshu.modules.customer.service.SalespersonService;
import com.yunshu.modules.customer.vo.SalespersonPageVO;
import com.yunshu.modules.customer.vo.SalespersonVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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

/** 客户管理-业务员主数据 */
@Tag(name = "客户管理-业务员")
@RestController
@RequestMapping("/api/v1/customer/salespersons")
@RequiredArgsConstructor
public class SalespersonController {

    private final SalespersonService salespersonService;

    private final SalespersonCsvService salespersonCsvService;

    @Operation(summary = "业务员分页")
    @GetMapping("/page")
    public ApiResult<SalespersonPageVO> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(salespersonService.page(SalespersonQuery.from(params)));
    }

    @Operation(summary = "导出业务员列表（当前筛选全量；传 ids 只导勾选记录）")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Map<String, String> params) {
        byte[] data = salespersonCsvService.exportSalespersons(SalespersonQuery.from(params));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=customer-salesperson.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(data);
    }

    @Operation(summary = "启用业务员下拉")
    @GetMapping("/options")
    public ApiResult<List<SalespersonVO>> options() {
        return ApiResult.ok(salespersonService.options());
    }

    @Operation(summary = "业务员详情")
    @GetMapping("/{id}")
    public ApiResult<SalespersonVO> detail(@PathVariable Long id) {
        return ApiResult.ok(salespersonService.detail(id));
    }

    @Operation(summary = "新增业务员")
    @PostMapping
    public ApiResult<Long> create(@RequestBody @Valid SalespersonSaveRequest request) {
        return ApiResult.ok(salespersonService.create(request));
    }

    @Operation(summary = "编辑业务员")
    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable Long id, @RequestBody @Valid SalespersonSaveRequest request) {
        salespersonService.update(id, request);
        return ApiResult.ok();
    }

    @Operation(summary = "启用/停用业务员")
    @PutMapping("/{id}/status")
    public ApiResult<Void> status(@PathVariable Long id, @RequestBody @Valid CustomerStatusRequest request) {
        salespersonService.updateStatus(id, request.getStatus());
        return ApiResult.ok();
    }

    @Operation(summary = "删除业务员（被客户绑定时拒绝）")
    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable Long id) {
        salespersonService.delete(id);
        return ApiResult.ok();
    }
}
