package com.yunshu.modules.capacity.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.capacity.dto.StatusUpdateRequest;
import com.yunshu.modules.capacity.dto.VehicleModelQuery;
import com.yunshu.modules.capacity.dto.VehicleModelSaveRequest;
import com.yunshu.modules.capacity.service.VehicleModelService;
import com.yunshu.modules.capacity.vo.CapacityPageVO;
import com.yunshu.modules.capacity.vo.VehicleModelOptionVO;
import com.yunshu.modules.capacity.vo.VehicleModelVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

/**
 * 运力管理 · 车型管理（菜单 1903）。查看不限制，按钮权限由前端控制。
 */
@Tag(name = "运力管理-车型管理")
@RestController
@RequestMapping("/api/v1/capacity/vehicle-models")
@RequiredArgsConstructor
public class VehicleModelController {

    private final VehicleModelService modelService;

    @Operation(summary = "车型分页列表")
    @GetMapping("/page")
    public ApiResult<CapacityPageVO<VehicleModelVO>> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(modelService.page(VehicleModelQuery.from(params)));
    }

    @Operation(summary = "车型下拉（按当前部门使用范围过滤）")
    @GetMapping("/options")
    public ApiResult<List<VehicleModelOptionVO>> options() {
        return ApiResult.ok(modelService.options());
    }

    @Operation(summary = "车型详情")
    @GetMapping("/{id}")
    public ApiResult<VehicleModelVO> detail(@PathVariable Long id) {
        return ApiResult.ok(modelService.detail(id));
    }

    @Operation(summary = "新增车型")
    @PostMapping
    public ApiResult<Long> create(@Valid @RequestBody VehicleModelSaveRequest request) {
        return ApiResult.ok(modelService.create(request));
    }

    @Operation(summary = "编辑车型")
    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable Long id,
                                  @Valid @RequestBody VehicleModelSaveRequest request) {
        modelService.update(id, request);
        return ApiResult.ok();
    }

    @Operation(summary = "启停车型")
    @PutMapping("/{id}/status")
    public ApiResult<Void> updateStatus(@PathVariable Long id,
                                        @Valid @RequestBody StatusUpdateRequest request) {
        modelService.updateStatus(id, request.getStatus());
        return ApiResult.ok();
    }

    @Operation(summary = "删除车型（被车辆引用时阻断）")
    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable Long id) {
        modelService.delete(id);
        return ApiResult.ok();
    }
}
