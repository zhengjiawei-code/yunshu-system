package com.yunshu.modules.print.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.print.service.PrintLogoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** 全局打印 Logo：上传需 system:config:print:edit；读取公开，供 C-Lodop 渲染打印内容时取图。 */
@Tag(name = "开单打印-Logo")
@RestController
@RequestMapping("/api/v1/print/logo")
@RequiredArgsConstructor
public class PrintLogoController {

    private final PrintLogoService logoService;

    @Operation(summary = "上传全局 Logo（png/jpg，≤2MB）")
    @PostMapping
    public ApiResult<String> upload(@RequestParam("file") MultipartFile file) {
        return ApiResult.ok(logoService.upload(file));
    }

    @Operation(summary = "读取 Logo 图片")
    @GetMapping("/{fileName:.+}")
    public ResponseEntity<Resource> view(@PathVariable String fileName) {
        Path path = logoService.resolve(fileName);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(logoService.contentType(fileName)))
                .contentLength(path.toFile().length())
                .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePublic())
                .body(new FileSystemResource(path));
    }
}
