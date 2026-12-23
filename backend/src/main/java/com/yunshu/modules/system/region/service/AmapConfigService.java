package com.yunshu.modules.system.region.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.system.dept.service.UserOrgService;
import com.yunshu.modules.system.region.dto.AmapKeySaveRequest;
import com.yunshu.modules.system.region.vo.AmapKeyConfigVO;
import com.yunshu.modules.transport.entity.SysConfig;
import com.yunshu.modules.transport.mapper.SysConfigMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 高德地图 Web 服务 key 配置：持久化在 sys_config（region.amap_key）。
 * 取值优先级：系统配置 > 环境变量 yunshu.amap.key；识别时动态读取，保存后立即生效。
 */
@Service
@RequiredArgsConstructor
@DS("master")
public class AmapConfigService {

    public static final String CONFIG_KEY = "region.amap_key";
    private static final int MAX_KEY_LENGTH = 128;

    private final SysConfigMapper configMapper;
    private final UserOrgService userOrgService;

    @Value("${yunshu.amap.key:}")
    private String envAmapKey;

    /** 配置页回显：返回当前生效 key 与来源 */
    public AmapKeyConfigVO get() {
        String dbKey = normalized(dbKey());
        String envKey = normalized(envAmapKey);
        AmapKeyConfigVO vo = new AmapKeyConfigVO();
        if (StringUtils.hasText(dbKey)) {
            vo.setAmapKey(dbKey);
            vo.setSource("DB");
        } else if (StringUtils.hasText(envKey)) {
            vo.setAmapKey(envKey);
            vo.setSource("ENV");
        } else {
            vo.setAmapKey("");
            vo.setSource("NONE");
        }
        vo.setHasEnvKey(StringUtils.hasText(envKey));
        return vo;
    }

    /** 当前生效 key：库内配置优先，空则回退环境变量；均为空返回空串（走本地识别） */
    public String effectiveKey() {
        String dbKey = normalized(dbKey());
        if (StringUtils.hasText(dbKey)) {
            return dbKey;
        }
        return normalized(envAmapKey);
    }

    /** 保存 key：仅总部可维护；传空串表示清空库内配置 */
    @Transactional(rollbackFor = Exception.class)
    public AmapKeyConfigVO save(AmapKeySaveRequest request) {
        if (!userOrgService.current().hq()) {
            throw new BizException(403, "仅总部可维护高德地图 key");
        }
        String value = normalized(request.getAmapKey());
        if (value != null && value.length() > MAX_KEY_LENGTH) {
            throw new BizException(400, "高德地图 key 长度不能超过 " + MAX_KEY_LENGTH + " 个字符");
        }
        String saveValue = value == null ? "" : value;
        SysConfig config = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                .eq(SysConfig::getConfigKey, CONFIG_KEY)
                .last("LIMIT 1"));
        if (config == null) {
            SysConfig row = new SysConfig();
            row.setConfigKey(CONFIG_KEY);
            row.setConfigValue(saveValue);
            row.setConfigName("高德地图 Web 服务 key");
            row.setValueType("string");
            row.setRemark("开单收货地址自动识别省市区县乡镇；留空则回退环境变量或本地识别");
            configMapper.insert(row);
        } else {
            configMapper.update(null, new UpdateWrapper<SysConfig>()
                    .eq("id", config.getId())
                    .set("config_value", saveValue));
        }
        return get();
    }

    private String dbKey() {
        SysConfig config = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                .eq(SysConfig::getConfigKey, CONFIG_KEY)
                .last("LIMIT 1"));
        return config == null ? null : config.getConfigValue();
    }

    private String normalized(String key) {
        return key == null ? null : key.trim();
    }
}
