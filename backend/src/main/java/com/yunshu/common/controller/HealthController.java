package com.yunshu.common.controller;

import com.yunshu.common.result.ApiResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 健康检查：供本地与部署后自查，返回服务状态、版本与数据库连通性。
 * 不依赖登录态，不参与数据权限过滤。
 */
@Tag(name = "健康检查")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class HealthController {

    private final DataSource dataSource;

    @Value("${spring.application.name:yunshu-backend}")
    private String serviceName;

    @Operation(summary = "健康检查：服务状态、版本、数据库连通性")
    @GetMapping("/health")
    public ApiResult<Map<String, Object>> health() {
        Map<String, Object> database = new LinkedHashMap<>();
        long start = System.currentTimeMillis();
        boolean dbUp;
        try (Connection connection = dataSource.getConnection()) {
            dbUp = connection.isValid(2);
            database.put("status", dbUp ? "UP" : "DOWN");
        } catch (Exception e) {
            dbUp = false;
            database.put("status", "DOWN");
            database.put("error", e.getMessage());
        }
        database.put("latencyMs", System.currentTimeMillis() - start);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", dbUp ? "UP" : "DOWN");
        data.put("service", serviceName);
        data.put("version", resolveVersion());
        data.put("database", database);
        data.put("timestamp", OffsetDateTime.now().toString());
        return ApiResult.ok(data);
    }

    private String resolveVersion() {
        String version = getClass().getPackage().getImplementationVersion();
        return version == null ? "1.0.0-SNAPSHOT" : version;
    }
}
