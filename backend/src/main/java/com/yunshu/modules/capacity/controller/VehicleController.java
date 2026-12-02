package com.yunshu.modules.capacity.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.capacity.dto.StatusUpdateRequest;
import com.yunshu.modules.capacity.dto.VehicleQuery;
import com.yunshu.modules.capacity.dto.VehicleSaveRequest;
import com.yunshu.modules.capacity.service.VehicleService;
import com.yunshu.modules.capacity.vo.CapacityPageVO;
import com.yunshu.modules.capacity.vo.VehicleFormOptionsVO;
import com.yunshu.modules.capacity.vo.VehicleOptionVO;
import com.yunshu.modules.capacity.vo.VehicleVO;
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
 * 运力管理 · 车辆管理（菜单 1902）。查看不限制，按钮权限由前端控制。
 */
@Tag(name = "运力管理-车辆管理")
@RestController
@RequestMapping("/api/v1/capacity/vehicles")
@RequiredArgsConstructor
public class VehicleController {

    private final VehicleService vehicleService;

    @Operation(summary = "车辆分页列表")
    @GetMapping("/page")
    public ApiResult<CapacityPageVO<VehicleVO>> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(vehicleService.page(VehicleQuery.from(params)));
    }

    @Operation(summary = "车辆表单下拉：类型/能源/车队归属/使用范围/车型/机构")
    @GetMapping("/form-options")
    public ApiResult<VehicleFormOptionsVO> formOptions() {
        return ApiResult.ok(vehicleService.formOptions());
    }

    @Operation(summary = "车辆下拉：按类型 + 当前部门使用范围过滤")
    @GetMapping("/options")
    public ApiResult<List<VehicleOptionVO>> options(@RequestParam(required = false) Integer category) {
        return ApiResult.ok(vehicleService.options(category));
    }

    @Operation(summary = "车辆详情（含证件）")
    @GetMapping("/{id}")
    public ApiResult<VehicleVO> detail(@PathVariable Long id) {
        return ApiResult.ok(vehicleService.detail(id));
    }

    @Operation(summary = "新增车辆")
    @PostMapping
    public ApiResult<Long> create(@Valid @RequestBody VehicleSaveRequest request) {
        return ApiResult.ok(vehicleService.create(request));
    }

    @Operation(summary = "编辑车辆")
    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable Long id,
                                  @Valid @RequestBody VehicleSaveRequest request) {
        vehicleService.update(id, request);
        return ApiResult.ok();
    }

    @Operation(summary = "启停车辆")
    @PutMapping("/{id}/status")
    public ApiResult<Void> updateStatus(@PathVariable Long id,
                                        @Valid @RequestBody StatusUpdateRequest request) {
        vehicleService.updateStatus(id, request.getStatus());
        return ApiResult.ok();
    }

    @Operation(summary = "删除车辆")
    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable Long id) {
        vehicleService.delete(id);
        return ApiResult.ok();
    }
}
