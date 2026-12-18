package com.yunshu.modules.delivery.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.delivery.dto.DispatchListQuery;
import com.yunshu.modules.delivery.dto.DispatchRemoveRequest;
import com.yunshu.modules.delivery.dto.DispatchSaveRequest;
import com.yunshu.modules.delivery.dto.DispatchSignRequest;
import com.yunshu.modules.delivery.service.DispatchCsvService;
import com.yunshu.modules.delivery.service.DispatchQueryService;
import com.yunshu.modules.delivery.service.DispatchService;
import com.yunshu.modules.delivery.vo.DispatchDetailVO;
import com.yunshu.modules.delivery.vo.DispatchPageVO;
import com.yunshu.modules.delivery.vo.DispatchSaveVO;
import com.yunshu.modules.delivery.vo.DispatchSignVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

import java.util.Map;

/**
 * 送货管理 · 货物派送。
 * 菜单 1601，路由 /delivery/dispatch。
 * 权限（前端按钮）：delivery:dispatch:add / edit / cancel / sign。
 */
@Tag(name = "送货管理-货物派送")
@RestController
@RequestMapping("/api/v1/delivery/dispatch")
@RequiredArgsConstructor
public class DeliveryDispatchController {

    private final DispatchQueryService dispatchQueryService;

    private final DispatchService dispatchService;

    private final DispatchCsvService dispatchCsvService;

    @Operation(summary = "派送运单列表（列筛选/排序/合计）")
    @GetMapping("/waybills")
    public ApiResult<DispatchPageVO> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(dispatchQueryService.page(DispatchListQuery.from(params)));
    }

    @Operation(summary = "导出派送运单列表（当前筛选全量；传 ids 只导勾选记录）")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Map<String, String> params) {
        byte[] data = dispatchCsvService.exportDispatch(DispatchListQuery.from(params));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=delivery-dispatch.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(data);
    }

    @Operation(summary = "派送任务详情（修改抽屉回显）")
    @GetMapping("/{id}")
    public ApiResult<DispatchDetailVO> detail(@PathVariable Long id) {
        return ApiResult.ok(dispatchService.detail(id));
    }

    @Operation(summary = "新建派送")
    @PostMapping("/create")
    public ApiResult<DispatchSaveVO> create(@Valid @RequestBody DispatchSaveRequest request) {
        return ApiResult.ok(dispatchService.create(request));
    }

    @Operation(summary = "修改派送（不可增减运单）")
    @PostMapping("/{id}/update")
    public ApiResult<DispatchSaveVO> update(@PathVariable Long id,
                                            @Valid @RequestBody DispatchSaveRequest request) {
        return ApiResult.ok(dispatchService.update(id, request));
    }

    @Operation(summary = "取消派送（勾选运单移出任务）")
    @PostMapping("/{id}/remove-items")
    public ApiResult<DispatchSaveVO> removeItems(@PathVariable Long id,
                                                 @Valid @RequestBody DispatchRemoveRequest request) {
        return ApiResult.ok(dispatchService.removeItems(id, request));
    }

    @Operation(summary = "派送签收")
    @PostMapping("/sign")
    public ApiResult<DispatchSignVO> sign(@Valid @RequestBody DispatchSignRequest request) {
        return ApiResult.ok(dispatchService.sign(request));
    }
}
