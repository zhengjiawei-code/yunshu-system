package com.yunshu.modules.print.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.print.dto.ReprintResultRequest;
import com.yunshu.modules.print.dto.ReprintTaskRequest;
import com.yunshu.modules.print.service.PrintReprintService;
import com.yunshu.modules.print.vo.ReprintLogPageVO;
import com.yunshu.modules.print.vo.ReprintTaskVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "开单打印-批量补打")
@RestController
@RequestMapping("/api/v1/print/reprint")
@RequiredArgsConstructor
public class PrintReprintController {

    private final PrintReprintService reprintService;

    @Operation(summary = "创建补打任务：手动份数、写 PENDING 留痕、返回逐票打印数据")
    @PostMapping("/task")
    public ApiResult<ReprintTaskVO> task(
            @CookieValue(name = PrintMachineConfigController.MACHINE_COOKIE, required = false) String cookieKey,
            @RequestBody ReprintTaskRequest request) {
        return ApiResult.ok(reprintService.create(request, cookieKey));
    }

    @Operation(summary = "回传逐票打印结果")
    @PostMapping("/result")
    public ApiResult<Void> result(@RequestBody ReprintResultRequest request) {
        reprintService.report(request);
        return ApiResult.ok(null);
    }

    @Operation(summary = "补打留痕分页查询")
    @GetMapping("/logs")
    public ApiResult<ReprintLogPageVO> logs(@RequestParam(required = false) Long page,
                                            @RequestParam(required = false) Long pageSize,
                                            @RequestParam(required = false) String batchNo,
                                            @RequestParam(required = false) String waybillNo,
                                            @RequestParam(required = false) String type,
                                            @RequestParam(required = false) String status) {
        return ApiResult.ok(reprintService.page(page, pageSize, batchNo, waybillNo, type, status));
    }
}
