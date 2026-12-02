package com.yunshu.modules.customer.support;

import com.yunshu.common.exception.BizException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** 月结合同落盘：yunshu.upload.dir/customer/contract/yyyyMM/uuid.ext，DB 只存相对路径 */
@Component
public class CustomerContractStorage {

    private static final long MAX_SIZE = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "pdf");
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "application/pdf");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");

    @Value("${yunshu.upload.dir:${user.home}/.yunshu/upload}")
    private String uploadDir;

    public record StoredFile(String relativePath, String originalName, String contentType, long size) {
    }

    public StoredFile store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要上传的合同文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BizException("合同文件不能超过 10MB");
        }
        String originalName = file.getOriginalFilename() == null ? "contract" : file.getOriginalFilename();
        String extension = extensionOf(originalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BizException("合同仅支持 jpg / png / pdf 文件");
        }
        String contentType = file.getContentType() == null
                ? contentTypeOf(extension) : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new BizException("合同仅支持 jpg / png / pdf 文件");
        }
        String folder = "customer/contract/" + LocalDate.now().format(MONTH);
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path root = root();
        Path target = root.resolve(folder).resolve(fileName).normalize();
        if (!target.startsWith(root)) {
            throw new BizException("文件路径不合法");
        }
        try {
            Files.createDirectories(target.getParent());
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new BizException(500, "合同保存失败，请稍后重试");
        }
        return new StoredFile(folder + "/" + fileName, originalName, contentType, file.getSize());
    }

    public Path resolve(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            throw new BizException("合同路径为空");
        }
        Path root = root();
        Path target = root.resolve(relativePath).normalize();
        if (!target.startsWith(root)) {
            throw new BizException(403, "合同路径不合法");
        }
        if (!Files.exists(target)) {
            throw new BizException(404, "合同文件不存在或已被清理");
        }
        return target;
    }

    public String contentTypeOfPath(String relativePath) {
        return contentTypeOf(extensionOf(relativePath));
    }

    private Path root() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    private String extensionOf(String name) {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String contentTypeOf(String extension) {
        return switch (extension) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "pdf" -> "application/pdf";
            default -> "application/octet-stream";
        };
    }
}
