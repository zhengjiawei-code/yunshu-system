package com.yunshu.modules.pickup.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.pickup.dto.PickupConfirmRequest;
import com.yunshu.modules.pickup.dto.PickupListQuery;
import com.yunshu.modules.pickup.dto.PickupToDispatchRequest;
import com.yunshu.modules.pickup.service.PickupQueryService;
import com.yunshu.modules.pickup.service.PickupService;
import com.yunshu.modules.pickup.vo.PickupConfirmVO;
import com.yunshu.modules.pickup.vo.PickupPageVO;
import com.yunshu.modules.pickup.vo.PickupRecordPageVO;
import com.yunshu.modules.pickup.vo.PickupToDispatchVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

/** 提货管理 · 客户提货：可提货运单列表、确认提货、自提改送货、提货记录 */
@Tag(name = "提货管理-客户提货")
@RestController
@RequestMapping("/api/v1/pickup")
@RequiredArgsConstructor
public class PickupController {

    private final PickupQueryService pickupQueryService;

    private final PickupService pickupService;

    @Operation(summary = "可提货运单列表：到站待提 + 自提 + 直达，分页/排序/列筛选/合计")
    @GetMapping("/waybills")
    public ApiResult<PickupPageVO> waybills(@RequestParam Map<String, String> params) {
        return ApiResult.ok(pickupQueryService.page(PickupListQuery.from(params)));
    }

    @Operation(summary = "确认提货（批量，同一收货人）：状态改为已签收并写提货记录")
    @PostMapping("/confirm")
    public ApiResult<PickupConfirmVO> confirm(@RequestBody PickupConfirmRequest request) {
        return ApiResult.ok(pickupService.confirm(request));
    }

    @Operation(summary = "自提改送货（批量，逐票返回成功/失败）")
    @PostMapping("/to-dispatch")
    public ApiResult<PickupToDispatchVO> toDispatch(@RequestBody PickupToDispatchRequest request) {
        return ApiResult.ok(pickupService.toDispatch(request));
    }

    @Operation(summary = "提货记录列表（追溯）")
    @GetMapping("/records")
    public ApiResult<PickupRecordPageVO> records(
            @RequestParam(required = false) String receiverName,
            @RequestParam(required = false) String pickupName,
            @RequestParam(required = false)
            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            @RequestParam(required = false)
            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endTime,
            @RequestParam(required = false) Long deptId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(pickupService.records(page, pageSize, receiverName, pickupName,
                startTime, endTime, deptId));
    }
}
