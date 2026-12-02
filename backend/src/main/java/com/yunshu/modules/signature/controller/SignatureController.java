package com.yunshu.modules.signature.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.signature.dto.CancelApplyRequest;
import com.yunshu.modules.signature.dto.CancelApproveRequest;
import com.yunshu.modules.signature.dto.CancelRevokeRequest;
import com.yunshu.modules.signature.dto.SignatureListQuery;
import com.yunshu.modules.signature.dto.SignatureSignRequest;
import com.yunshu.modules.signature.service.SignatureQueryService;
import com.yunshu.modules.signature.service.SignatureService;
import com.yunshu.modules.signature.vo.CancelApplyPageVO;
import com.yunshu.modules.signature.vo.CancelApplyResultVO;
import com.yunshu.modules.signature.vo.CancelApproveVO;
import com.yunshu.modules.signature.vo.SignaturePageVO;
import com.yunshu.modules.signature.vo.SignatureSignVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 签收管理：运单签收 + 取消签收审批 */
@Tag(name = "签收管理")
@RestController
@RequestMapping("/api/v1/signature")
@RequiredArgsConstructor
public class SignatureController {

    private final SignatureQueryService queryService;

    private final SignatureService signatureService;

    @Operation(summary = "待签收列表：到站待提/到站待送/到站待转，分页/排序/列筛选/合计")
    @GetMapping("/waybills/pending")
    public ApiResult<SignaturePageVO> pending(@RequestParam Map<String, String> params) {
        return ApiResult.ok(queryService.pagePending(SignatureListQuery.from(params)));
    }

    @Operation(summary = "已签收列表：已签收 + 最新取消申请，分页/排序/列筛选/合计")
    @GetMapping("/waybills/signed")
    public ApiResult<SignaturePageVO> signed(@RequestParam Map<String, String> params) {
        return ApiResult.ok(queryService.pageSigned(SignatureListQuery.from(params)));
    }

    @Operation(summary = "运单签收（批量，按状态分流到提货/派送/外转）")
    @PostMapping("/sign")
    public ApiResult<SignatureSignVO> sign(@RequestBody SignatureSignRequest request) {
        return ApiResult.ok(signatureService.sign(request));
    }

    @Operation(summary = "申请取消签收（批量）")
    @PostMapping("/cancel-applies")
    public ApiResult<CancelApplyResultVO> applyCancel(@RequestBody CancelApplyRequest request) {
        return ApiResult.ok(signatureService.applyCancel(request));
    }

    @Operation(summary = "取消签收申请列表（分页/排序/列筛选）")
    @GetMapping("/cancel-applies")
    public ApiResult<CancelApplyPageVO> cancelApplies(@RequestParam Map<String, String> params) {
        return ApiResult.ok(queryService.pageCancelApplies(SignatureListQuery.from(params)));
    }

    @Operation(summary = "审批取消签收申请（通过/驳回）")
    @PostMapping("/cancel-applies/approve")
    public ApiResult<CancelApproveVO> approve(@RequestBody CancelApproveRequest request) {
        return ApiResult.ok(signatureService.approve(request));
    }

    @Operation(summary = "撤销待审批的取消签收申请")
    @PostMapping("/cancel-applies/revoke")
    public ApiResult<Map<String, Object>> revoke(@RequestBody CancelRevokeRequest request) {
        return ApiResult.ok(signatureService.revoke(request));
    }
}
