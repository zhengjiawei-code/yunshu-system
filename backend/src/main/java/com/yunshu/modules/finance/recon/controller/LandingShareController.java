package com.yunshu.modules.finance.recon.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.finance.recon.service.LandingShareService;
import com.yunshu.modules.finance.recon.vo.LandingShareTripVO;
import com.yunshu.modules.finance.recon.vo.LandingShareWaybillVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 落货分成（网点对账 P0.5）：车次明细查询 + 按新配置重算。
 * 发车/取消发车的计算与清空在 {@code TripDepartService} 内同事务触发，不经本控制器。
 */
@Tag(name = "财务-落货分成")
@RestController
@RequestMapping("/api/v1/finance/recon/landing-share")
@RequiredArgsConstructor
public class LandingShareController {

    private final LandingShareService landingShareService;

    @Operation(summary = "车次落货分成明细（逐配载单元 + 合计）")
    @GetMapping("/trip/{tripId}")
    public ApiResult<LandingShareTripVO> tripDetail(@PathVariable Long tripId) {
        return ApiResult.ok(landingShareService.tripDetail(tripId));
    }

    @Operation(summary = "运单落货分成（一票多车逐车次明细，供列表 hover 与详情分区）")
    @GetMapping("/waybill/{waybillId}")
    public ApiResult<LandingShareWaybillVO> waybillDetail(@PathVariable Long waybillId) {
        return ApiResult.ok(landingShareService.waybillDetail(waybillId));
    }

    @Operation(summary = "按新配置重算车次落货分成（仅总部、已发车、未生成对账账单）")
    @PostMapping("/trip/{tripId}/recalc")
    public ApiResult<LandingShareTripVO> recalc(@PathVariable Long tripId) {
        return ApiResult.ok(landingShareService.recalcTrip(tripId));
    }
}
