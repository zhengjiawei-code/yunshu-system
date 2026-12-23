package com.yunshu.modules.system.region.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 高德地图 key 配置回显：source 表示当前生效 key 来源。
 */
@Data
@Schema(description = "高德地图 key 配置")
public class AmapKeyConfigVO {

    @Schema(description = "当前生效的高德 key（库内配置 > 环境变量），未配置为空串")
    private String amapKey;

    @Schema(description = "来源：DB=系统配置，ENV=环境变量，NONE=未配置")
    private String source;

    @Schema(description = "环境变量是否已配置兜底 key")
    private Boolean hasEnvKey;
}
