package com.yunshu.modules.print.service;

import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.modules.print.dto.PrintConfigSaveRequest;
import com.yunshu.modules.print.entity.SysPrintConfig;
import com.yunshu.modules.print.mapper.SysPrintConfigMapper;
import com.yunshu.modules.print.vo.PrintConfigVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** 全局打印配置：固定单行 id=1。 */
@Service
@RequiredArgsConstructor
public class PrintConfigService {

    private static final long CONFIG_ID = 1L;

    private final SysPrintConfigMapper mapper;
    private final PrintPermissionService permissionService;

    public PrintConfigVO get() {
        SysPrintConfig entity = mapper.selectById(CONFIG_ID);
        return toVO(entity == null ? defaults() : entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public PrintConfigVO save(PrintConfigSaveRequest request) {
        permissionService.requireConfigEdit();
        SysPrintConfig entity = mapper.selectById(CONFIG_ID);
        boolean insert = entity == null;
        if (insert) {
            entity = defaults();
            entity.setId(CONFIG_ID);
        }
        entity.setLabelWidthMm(clamp(request.getLabelWidthMm(), 40, 150, 70));
        entity.setLabelHeightMm(clamp(request.getLabelHeightMm(), 40, 200, 90));
        entity.setLabelOrientation("LANDSCAPE".equalsIgnoreCase(request.getLabelOrientation()) ? "LANDSCAPE" : "PORTRAIT");
        entity.setLabelMaxCopies(clamp(request.getLabelMaxCopies(), 1, 200, 50));
        entity.setCompanyName(trim(request.getCompanyName(), 128));
        entity.setHotline(trim(request.getHotline(), 64));
        entity.setLogoUrl(trim(request.getLogoUrl(), 512));
        entity.setManifestPaper(trim(request.getManifestPaper(), 32) == null ? "A4" : trim(request.getManifestPaper(), 32));
        entity.setManifestOrientation("LANDSCAPE".equalsIgnoreCase(request.getManifestOrientation()) ? "LANDSCAPE" : "PORTRAIT");
        DataScopeContext context = DataScopeContext.current();
        entity.setUpdateBy(context == null ? null : context.getUserId());
        entity.setUpdateTime(LocalDateTime.now());
        if (insert) {
            entity.setCreateTime(LocalDateTime.now());
            mapper.insert(entity);
        } else {
            mapper.updateById(entity);
        }
        return toVO(entity);
    }

    private SysPrintConfig defaults() {
        SysPrintConfig config = new SysPrintConfig();
        config.setLabelWidthMm(70);
        config.setLabelHeightMm(90);
        config.setLabelOrientation("PORTRAIT");
        config.setLabelMaxCopies(50);
        config.setCompanyName("君达集配");
        config.setHotline("4006065656");
        config.setManifestPaper("A4");
        config.setManifestOrientation("PORTRAIT");
        return config;
    }

    private PrintConfigVO toVO(SysPrintConfig entity) {
        PrintConfigVO vo = new PrintConfigVO();
        vo.setLabelWidthMm(entity.getLabelWidthMm());
        vo.setLabelHeightMm(entity.getLabelHeightMm());
        vo.setLabelOrientation(entity.getLabelOrientation());
        vo.setLabelMaxCopies(entity.getLabelMaxCopies());
        vo.setCompanyName(entity.getCompanyName());
        vo.setHotline(entity.getHotline());
        vo.setLogoUrl(entity.getLogoUrl());
        vo.setManifestPaper(entity.getManifestPaper());
        vo.setManifestOrientation(entity.getManifestOrientation());
        return vo;
    }

    static int clamp(Integer value, int min, int max, int fallback) {
        if (value == null) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    static String trim(String value, int max) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (text.isEmpty()) {
            return null;
        }
        return text.length() > max ? text.substring(0, max) : text;
    }
}
