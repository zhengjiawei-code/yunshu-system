package com.yunshu.modules.finance.recon.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.finance.recon.dto.BranchReconPreviewRequest;
import com.yunshu.modules.finance.recon.dto.BranchReconQuery;
import com.yunshu.modules.finance.recon.dto.BranchReconStartRequest;
import com.yunshu.modules.finance.recon.service.BranchReconQueryService;
import com.yunshu.modules.finance.recon.service.BranchReconService;
import com.yunshu.modules.finance.recon.vo.BranchReconPageVO;
import com.yunshu.modules.finance.recon.vo.BranchReconPreviewVO;
import com.yunshu.modules.finance.recon.vo.BranchReconWaybillRowVO;
import com.yunshu.modules.finance.vo.BillDetailVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 财务管理 · 网点对账（P1）。
 * 一句话口径：一张账单 = 一个运达网点 + 若干子车次；金额落 biz_verification_bill(bill_type=5/business_type=9)，
 * 审核/结算/撤销复用账单中心。
 */
@Tag(name = "财务管理-网点对账")
@RestController
@RequestMapping("/api/v1/finance/branch-recon")
@RequiredArgsConstructor
public class BranchReconController {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final BranchReconQueryService queryService;
    private final BranchReconService branchReconService;

    @Operation(summary = "首页分页：上列表=车次+运达网点行")
    @GetMapping("/page")
    public ApiResult<BranchReconPageVO> page(@RequestParam Map<String, String> params) {
        return ApiResult.ok(queryService.page(toQuery(params)));
    }

    @Operation(summary = "下列表：某子车次下的运单明细（运单×费用项矩阵金额）")
    @GetMapping("/waybills")
    public ApiResult<List<BranchReconWaybillRowVO>> waybills(@RequestParam Long tripDestId) {
        return ApiResult.ok(queryService.waybills(tripDestId));
    }

    @Operation(summary = "费用列定义")
    @GetMapping("/columns")
    public ApiResult<List<Map<String, Object>>> columns() {
        return ApiResult.ok(branchReconService.columns());
    }

    @Operation(summary = "可选运达网点（dept_type=5 且已配置结算方式）")
    @GetMapping("/dest-depts")
    public ApiResult<List<Map<String, Object>>> destDepts() {
        return ApiResult.ok(branchReconService.destDeptOptions());
    }

    @Operation(summary = "当前登录人是否为末端网点只读视角")
    @GetMapping("/read-mode")
    public ApiResult<Map<String, Object>> readMode() {
        Long deptId = branchReconService.readOnlyDeptId();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("readOnly", deptId != null);
        result.put("deptId", deptId);
        return ApiResult.ok(result);
    }

    @Operation(summary = "试算：只算不写，与发起共用同一段计算代码")
    @PostMapping("/preview")
    public ApiResult<BranchReconPreviewVO> preview(@RequestBody BranchReconPreviewRequest request) {
        return ApiResult.ok(branchReconService.preview(request));
    }

    @Operation(summary = "发起对账：一张账单承载同一运达网点的多个子车次")
    @PostMapping("/start")
    public ApiResult<BillDetailVO> start(@RequestBody BranchReconStartRequest request,
                                         @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(branchReconService.start(request, idemKey));
    }

    @Operation(summary = "对账详情：账单 + 明细 + 操作日志")
    @GetMapping("/detail/{billId}")
    public ApiResult<BillDetailVO> detail(@PathVariable Long billId) {
        return ApiResult.ok(branchReconService.detail(billId));
    }

    private BranchReconQuery toQuery(Map<String, String> params) {
        BranchReconQuery query = new BranchReconQuery();
        String depts = params.get("destDeptIds");
        if (depts != null && !depts.isBlank()) {
            query.setDestDeptIds(java.util.Arrays.stream(depts.split(","))
                    .map(String::trim).filter(text -> !text.isEmpty()).map(Long::valueOf).toList());
        }
        query.setTripNo(blankToNull(params.get("tripNo")));
        query.setWaybillNo(blankToNull(params.get("waybillNo")));
        query.setArriveFrom(parseTime(params.get("arriveFrom")));
        query.setArriveTo(parseTime(params.get("arriveTo")));
        String status = params.get("reconStatus");
        if (status != null && !status.isBlank() && !"all".equalsIgnoreCase(status)) {
            query.setReconStatus(Integer.valueOf(status.trim()));
        }
        String page = params.get("page");
        if (page != null && !page.isBlank()) {
            query.setPage(Integer.parseInt(page.trim()));
        }
        String pageSize = params.get("pageSize");
        if (pageSize != null && !pageSize.isBlank()) {
            query.setPageSize(Integer.parseInt(pageSize.trim()));
        }
        return query;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private LocalDateTime parseTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay();
            }
            return LocalDateTime.parse(text, DATE_TIME);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
