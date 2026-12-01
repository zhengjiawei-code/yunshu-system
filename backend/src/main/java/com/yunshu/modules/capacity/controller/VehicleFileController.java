package com.yunshu.modules.capacity.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.capacity.service.VehicleFileService;
import com.yunshu.modules.capacity.vo.VehicleFileVO;
import com.yunshu.modules.capacity.vo.VehicleOcrResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 车辆证件文件：上传、鉴权查看、OCR 占位。GET 必须登录，流式返回不暴露静态目录。
 */
@Tag(name = "运力管理-车辆证件")
@RestController
@RequestMapping("/api/v1/capacity/vehicle-files")
@RequiredArgsConstructor
public class VehicleFileController {

    private final VehicleFileService fileService;

    @Operation(summary = "上传证件（jpg/png/pdf，≤10MB）")
    @PostMapping
    public ApiResult<VehicleFileVO> upload(@RequestParam("file") MultipartFile file,
                                           @RequestParam("docType") String docType,
                                           @RequestParam(value = "side", required = false) String side) {
        return ApiResult.ok(fileService.upload(file, docType, side));
    }

    @Operation(summary = "查看证件文件（被车辆引用或上传人本人可读）")
    @GetMapping("/{id}")
    public ResponseEntity<Resource> view(@PathVariable Long id) {
        VehicleFileService.FileContent content = fileService.load(id);
        Resource resource = new FileSystemResource(content.path());
        String encoded = URLEncoder.encode(content.originalName() == null ? "file" : content.originalName(),
                StandardCharsets.UTF_8).replace("+", "%20");
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(content.contentType());
        } catch (Exception ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(content.path().toFile().length())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"file\"; filename*=UTF-8''" + encoded)
                .body(resource);
    }

    @Operation(summary = "OCR 占位：固定返回未启用")
    @PostMapping("/{id}/ocr")
    public ApiResult<VehicleOcrResultVO> ocr(@PathVariable Long id) {
        return ApiResult.ok(fileService.ocr(id));
    }
}
