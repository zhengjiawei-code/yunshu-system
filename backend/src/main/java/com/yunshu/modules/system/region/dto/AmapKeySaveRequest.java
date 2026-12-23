package com.yunshu.modules.system.region.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 高德地图 Web 服务 key 保存请求；留空表示清空库内配置（回退环境变量或本地识别）。
 */
@Data
@Schema(description = "高德地图 key 保存请求")
public class AmapKeySaveRequest {

    @Size(max = 128, message = "高德地图 key 长度不能超过 128 个字符")
    @Schema(description = "高德地图 Web 服务 key，留空表示清空")
    private String amapKey;
}
