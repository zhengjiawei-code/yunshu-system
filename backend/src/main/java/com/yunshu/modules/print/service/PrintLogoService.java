package com.yunshu.modules.print.service;

import com.yunshu.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** 全局打印 Logo 落盘：yunshu.upload.dir/print/logo/{uuid}.{ext}，DB 只存相对地址。 */
@Service
@RequiredArgsConstructor
public class PrintLogoService {

    private static final long MAX_SIZE = 2L * 1024 * 1024;
    private static final String FOLDER = "print/logo";
    private static final String URL_PREFIX = "/api/v1/print/logo/";
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("png", "jpg", "jpeg");
    private static final Pattern SAFE_NAME = Pattern.compile("[0-9a-f]{32}\\.(png|jpg|jpeg)");

    private final PrintPermissionService permissionService;

    @Value("${yunshu.upload.dir:${user.home}/.yunshu/upload}")
    private String uploadDir;

    public String upload(MultipartFile file) {
        permissionService.requireConfigEdit();
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要上传的 Logo 图片");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BizException("Logo 图片不能超过 2MB");
        }
        String originalName = file.getOriginalFilename() == null ? "logo.png" : file.getOriginalFilename();
        String extension = extensionOf(originalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BizException("Logo 仅支持 png / jpg 图片");
        }
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path root = root();
        Path target = root.resolve(FOLDER).resolve(fileName).normalize();
        if (!target.startsWith(root)) {
            throw new BizException("文件路径不合法");
        }
        try {
            Files.createDirectories(target.getParent());
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new BizException(500, "Logo 保存失败，请稍后重试");
        }
        return URL_PREFIX + fileName;
    }

    public Path resolve(String fileName) {
        if (fileName == null || !SAFE_NAME.matcher(fileName).matches()) {
            throw new BizException(404, "Logo 不存在");
        }
        Path root = root();
        Path target = root.resolve(FOLDER).resolve(fileName).normalize();
        if (!target.startsWith(root) || !Files.exists(target)) {
            throw new BizException(404, "Logo 不存在");
        }
        return target;
    }

    public String contentType(String fileName) {
        String extension = extensionOf(fileName);
        return "png".equals(extension) ? "image/png" : "image/jpeg";
    }

    private Path root() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    private String extensionOf(String name) {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
