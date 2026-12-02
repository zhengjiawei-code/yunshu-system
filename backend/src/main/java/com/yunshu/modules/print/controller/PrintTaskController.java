package com.yunshu.modules.print.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.print.service.PrintTaskService;
import com.yunshu.modules.print.vo.PrintTaskVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "开单打印-打印数据")
@RestController
@RequestMapping("/api/v1/print")
@RequiredArgsConstructor
public class PrintTaskController {

    private final PrintTaskService taskService;

    @Operation(summary = "运单打印数据：标签/小票结构化数据，无预览、无 PDF")
    @GetMapping("/waybills/{id}/task")
    public ApiResult<PrintTaskVO> task(@PathVariable Long id,
                                       @RequestParam(required = false) Long templateId,
                                       @RequestParam(required = false) Integer labelCopies,
                                       @RequestParam(required = false) Integer receiptCopies) {
        return ApiResult.ok(taskService.build(id, templateId, labelCopies, receiptCopies));
    }
}
