package com.yunshu.modules.print.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.print.dto.PrintConfigSaveRequest;
import com.yunshu.modules.print.service.PrintConfigService;
import com.yunshu.modules.print.vo.PrintConfigVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "开单打印-全局配置")
@RestController
@RequestMapping("/api/v1/print")
@RequiredArgsConstructor
public class PrintConfigController {

    private final PrintConfigService configService;

    @Operation(summary = "全局打印配置（标签尺寸/方向/上限/公司/热线/清单纸张）")
    @GetMapping("/config")
    public ApiResult<PrintConfigVO> get() {
        return ApiResult.ok(configService.get());
    }

    @Operation(summary = "保存全局打印配置")
    @PutMapping("/config")
    public ApiResult<PrintConfigVO> save(@RequestBody PrintConfigSaveRequest request) {
        return ApiResult.ok(configService.save(request));
    }
}
