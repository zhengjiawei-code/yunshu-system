package com.yunshu.modules.capacity.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.capacity.dto.DriverQuery;
import com.yunshu.modules.capacity.dto.DriverSaveRequest;
import com.yunshu.modules.capacity.dto.StatusUpdateRequest;
import com.yunshu.modules.capacity.service.DriverService;
import com.yunshu.modules.capacity.vo.CapacityPageVO;
import com.yunshu.modules.capacity.vo.DriverFormOptionsVO;
import com.yunshu.modules.capacity.vo.DriverVO;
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

import java.util.Map;

/**
 * 运力管理 · 司机管理（菜单 1901）。查看不限制，按钮权限由前端控制。
 */
@Tag(name = "运力管理-司机管理")
@RestController
@RequestMapping("/api/v1/capacity/drivers")
@RequiredArgsConstructor
public class DriverController {

    private final DriverService driverService;

    @Operation(summary = "司机分页列表")
    @GetMapping("/page")
    public ApiResult<CapacityPageVO<DriverVO>> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(driverService.page(DriverQuery.from(params)));
    }

    @Operation(summary = "司机表单下拉：使用范围/准驾车型/机构")
    @GetMapping("/form-options")
    public ApiResult<DriverFormOptionsVO> formOptions() {
        return ApiResult.ok(driverService.formOptions());
    }

    @Operation(summary = "司机详情（含证件照片）")
    @GetMapping("/{id}")
    public ApiResult<DriverVO> detail(@PathVariable Long id) {
        return ApiResult.ok(driverService.detail(id));
    }

    @Operation(summary = "新增司机")
    @PostMapping
    public ApiResult<Long> create(@Valid @RequestBody DriverSaveRequest request) {
        return ApiResult.ok(driverService.create(request));
    }

    @Operation(summary = "编辑司机")
    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable Long id,
                                  @Valid @RequestBody DriverSaveRequest request) {
        driverService.update(id, request);
        return ApiResult.ok();
    }

    @Operation(summary = "启停司机")
    @PutMapping("/{id}/status")
    public ApiResult<Void> updateStatus(@PathVariable Long id,
                                        @Valid @RequestBody StatusUpdateRequest request) {
        driverService.updateStatus(id, request.getStatus());
        return ApiResult.ok();
    }

    @Operation(summary = "删除司机")
    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable Long id) {
        driverService.delete(id);
        return ApiResult.ok();
    }
}
