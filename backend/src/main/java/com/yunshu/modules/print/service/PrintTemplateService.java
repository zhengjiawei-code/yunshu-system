package com.yunshu.modules.print.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.print.dto.PrintTemplateSaveRequest;
import com.yunshu.modules.print.entity.SysPrintTemplate;
import com.yunshu.modules.print.mapper.SysPrintTemplateMapper;
import com.yunshu.modules.print.vo.EffectiveTemplateVO;
import com.yunshu.modules.print.vo.PrintTemplateVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 小票模版：个人默认 → 全局默认 → 内置兜底。 */
@Service
@RequiredArgsConstructor
public class PrintTemplateService {

    public static final String SCOPE_GLOBAL = "GLOBAL";
    public static final String SCOPE_PERSONAL = "PERSONAL";

    private static final String DEFAULT_FOOTER =
            "感谢您对君达集配的认可。\n无包装货物，保丢不保损。本次托运未声明货物价值货物毁损灭失，双方约定按本次运费的3倍赔偿，最高不超过3000元";

    private final SysPrintTemplateMapper mapper;
    private final ObjectMapper objectMapper;
    private final PrintPermissionService permissionService;

    public List<PrintTemplateVO> list(String scope) {
        String normalized = normalizeScope(scope);
        Long ownerId = SCOPE_PERSONAL.equals(normalized) ? currentUserId() : null;
        List<SysPrintTemplate> rows = mapper.selectList(Wrappers.<SysPrintTemplate>lambdaQuery()
                .eq(SysPrintTemplate::getScope, normalized)
                .eq(SCOPE_PERSONAL.equals(normalized), SysPrintTemplate::getOwnerUserId, ownerId)
                .eq(SysPrintTemplate::getStatus, 1)
                .orderByDesc(SysPrintTemplate::getIsDefault)
                .orderByAsc(SysPrintTemplate::getId));
        return rows.stream().map(this::toVO).toList();
    }

    public EffectiveTemplateVO effective() {
        Long ownerId = currentUserId();
        SysPrintTemplate personal = mapper.selectOne(Wrappers.<SysPrintTemplate>lambdaQuery()
                .eq(SysPrintTemplate::getScope, SCOPE_PERSONAL)
                .eq(SysPrintTemplate::getOwnerUserId, ownerId)
                .eq(SysPrintTemplate::getIsDefault, 1)
                .eq(SysPrintTemplate::getStatus, 1)
                .last("LIMIT 1"));
        if (personal != null) {
            return effective(personal, SCOPE_PERSONAL);
        }
        SysPrintTemplate global = mapper.selectOne(Wrappers.<SysPrintTemplate>lambdaQuery()
                .eq(SysPrintTemplate::getScope, SCOPE_GLOBAL)
                .eq(SysPrintTemplate::getIsDefault, 1)
                .eq(SysPrintTemplate::getStatus, 1)
                .last("LIMIT 1"));
        if (global != null) {
            return effective(global, SCOPE_GLOBAL);
        }
        return effective(builtin(), "BUILTIN");
    }

    public SysPrintTemplate requireVisible(Long id) {
        SysPrintTemplate template = id == null ? null : mapper.selectById(id);
        if (template == null || !Integer.valueOf(1).equals(template.getStatus())) {
            throw new BizException("小票模版不存在或已停用");
        }
        if (SCOPE_GLOBAL.equals(template.getScope())) {
            return template;
        }
        if (!currentUserId().equals(template.getOwnerUserId())) {
            throw new BizException(403, "无权使用该小票模版");
        }
        return template;
    }

    @Transactional(rollbackFor = Exception.class)
    public PrintTemplateVO create(PrintTemplateSaveRequest request) {
        String scope = normalizeScope(request.getScope());
        Long ownerId = null;
        if (SCOPE_GLOBAL.equals(scope)) {
            permissionService.requireConfigEdit();
        } else {
            ownerId = currentUserId();
        }
        validateName(scope, ownerId, request.getName(), null);
        SysPrintTemplate entity = new SysPrintTemplate();
        entity.setScope(scope);
        entity.setOwnerUserId(ownerId);
        apply(entity, request);
        entity.setIsDefault(Boolean.TRUE.equals(request.getIsDefault()) ? 1 : 0);
        entity.setStatus(request.getStatus() == null ? 1 : (request.getStatus() == 1 ? 1 : 0));
        entity.setCreateBy(currentUserId());
        entity.setCreateTime(LocalDateTime.now());
        mapper.insert(entity);
        if (entity.getIsDefault() == 1) {
            clearOtherDefaults(scope, ownerId, entity.getId());
        } else if (countActive(scope, ownerId) == 1) {
            setDefault(entity.getId());
        }
        return toVO(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public PrintTemplateVO update(Long id, PrintTemplateSaveRequest request) {
        SysPrintTemplate entity = requireOwned(id);
        validateName(entity.getScope(), entity.getOwnerUserId(), request.getName(), id);
        apply(entity, request);
        if (request.getStatus() != null) {
            if (Integer.valueOf(1).equals(entity.getIsDefault()) && request.getStatus() == 0) {
                throw new BizException("默认模版不能停用，请先设置其他默认");
            }
            entity.setStatus(request.getStatus() == 1 ? 1 : 0);
        }
        entity.setUpdateBy(currentUserId());
        entity.setUpdateTime(LocalDateTime.now());
        mapper.updateById(entity);
        if (Boolean.TRUE.equals(request.getIsDefault())) {
            setDefault(id);
        }
        return toVO(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SysPrintTemplate entity = requireOwned(id);
        if (Integer.valueOf(1).equals(entity.getIsDefault()) && countActive(entity.getScope(), entity.getOwnerUserId()) > 1) {
            throw new BizException("请先设置其他默认模版");
        }
        mapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public PrintTemplateVO setDefault(Long id) {
        SysPrintTemplate entity = requireOwned(id);
        clearOtherDefaults(entity.getScope(), entity.getOwnerUserId(), id);
        entity.setIsDefault(1);
        entity.setStatus(1);
        entity.setUpdateBy(currentUserId());
        entity.setUpdateTime(LocalDateTime.now());
        mapper.updateById(entity);
        return toVO(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public PrintTemplateVO copyToPersonal(Long id) {
        SysPrintTemplate source = requireVisible(id);
        SysPrintTemplate copy = new SysPrintTemplate();
        copy.setScope(SCOPE_PERSONAL);
        copy.setOwnerUserId(currentUserId());
        copy.setName(uniqueName(SCOPE_PERSONAL, currentUserId(), source.getName() + "（副本）"));
        copy.setPaperWidthMm(source.getPaperWidthMm());
        copy.setTitle(source.getTitle());
        copy.setShowJson(source.getShowJson());
        copy.setFooterShow(source.getFooterShow());
        copy.setFooterText(source.getFooterText());
        copy.setIsDefault(0);
        copy.setStatus(1);
        copy.setCreateBy(currentUserId());
        copy.setCreateTime(LocalDateTime.now());
        mapper.insert(copy);
        return toVO(copy);
    }

    public Map<String, Boolean> defaultShow() {
        Map<String, Boolean> show = new LinkedHashMap<>();
        show.put("relatedNo", true);
        show.put("dest", true);
        show.put("sender", true);
        show.put("receiver", true);
        show.put("goods", true);
        show.put("quantity", true);
        show.put("weight", true);
        show.put("volume", true);
        show.put("freightFee", true);
        show.put("deliveryFee", true);
        show.put("totalFee", true);
        show.put("payMethod", true);
        show.put("codAmount", true);
        show.put("collectTotal", true);
        show.put("waitNotice", true);
        show.put("receiptCount", true);
        show.put("remark", true);
        show.put("qrCode", true);
        show.put("signature", true);
        show.put("showTitle", true);
        show.put("showHotline", true);
        show.put("showLogo", false);
        show.put("showFooter", true);
        return show;
    }

    private void apply(SysPrintTemplate entity, PrintTemplateSaveRequest request) {
        entity.setName(request.getName() == null ? null : request.getName().trim());
        entity.setPaperWidthMm(request.getPaperWidthMm() == null ? 80 : Math.max(58, Math.min(80, request.getPaperWidthMm())));
        entity.setTitle(PrintConfigService.trim(request.getTitle(), 128));
        Map<String, Boolean> show = request.getShow() == null ? defaultShow() : mergeShow(request.getShow());
        try {
            entity.setShowJson(objectMapper.writeValueAsString(show));
        } catch (Exception e) {
            throw new BizException("模版字段配置序列化失败");
        }
        entity.setFooterShow(Boolean.FALSE.equals(request.getFooterShow()) ? 0 : 1);
        entity.setFooterText(PrintConfigService.trim(request.getFooterText(), 1000));
        if (entity.getTitle() == null) {
            entity.setTitle("君达集配客户联");
        }
    }

    private Map<String, Boolean> mergeShow(Map<String, Boolean> input) {
        Map<String, Boolean> show = defaultShow();
        input.forEach((key, value) -> {
            if (show.containsKey(key)) {
                show.put(key, Boolean.TRUE.equals(value));
            }
        });
        return show;
    }

    private void validateName(String scope, Long ownerId, String name, Long excludeId) {
        if (name == null || name.trim().isEmpty()) {
            throw new BizException("模版名称不能为空");
        }
        long count = mapper.selectCount(Wrappers.<SysPrintTemplate>lambdaQuery()
                .eq(SysPrintTemplate::getScope, scope)
                .eq(SCOPE_PERSONAL.equals(scope), SysPrintTemplate::getOwnerUserId, ownerId)
                .eq(SysPrintTemplate::getName, name.trim())
                .ne(excludeId != null, SysPrintTemplate::getId, excludeId));
        if (count > 0) {
            throw new BizException("同一范围下模版名称不能重复");
        }
    }

    private String uniqueName(String scope, Long ownerId, String base) {
        String name = base;
        int index = 2;
        while (mapper.selectCount(Wrappers.<SysPrintTemplate>lambdaQuery()
                .eq(SysPrintTemplate::getScope, scope)
                .eq(SysPrintTemplate::getOwnerUserId, ownerId)
                .eq(SysPrintTemplate::getName, name)) > 0) {
            name = base + index++;
        }
        return name;
    }

    private SysPrintTemplate requireOwned(Long id) {
        SysPrintTemplate entity = id == null ? null : mapper.selectById(id);
        if (entity == null) {
            throw new BizException("小票模版不存在");
        }
        if (SCOPE_GLOBAL.equals(entity.getScope())) {
            permissionService.requireConfigEdit();
            return entity;
        }
        if (!currentUserId().equals(entity.getOwnerUserId())) {
            throw new BizException(403, "无权修改该小票模版");
        }
        return entity;
    }

    private void clearOtherDefaults(String scope, Long ownerId, Long keepId) {
        mapper.update(null, Wrappers.<SysPrintTemplate>lambdaUpdate()
                .eq(SysPrintTemplate::getScope, scope)
                .eq(SCOPE_PERSONAL.equals(scope), SysPrintTemplate::getOwnerUserId, ownerId)
                .eq(SysPrintTemplate::getIsDefault, 1)
                .ne(SysPrintTemplate::getId, keepId)
                .set(SysPrintTemplate::getIsDefault, 0));
    }

    private long countActive(String scope, Long ownerId) {
        return mapper.selectCount(Wrappers.<SysPrintTemplate>lambdaQuery()
                .eq(SysPrintTemplate::getScope, scope)
                .eq(SCOPE_PERSONAL.equals(scope), SysPrintTemplate::getOwnerUserId, ownerId)
                .eq(SysPrintTemplate::getStatus, 1));
    }

    private String normalizeScope(String scope) {
        return SCOPE_GLOBAL.equalsIgnoreCase(scope) ? SCOPE_GLOBAL : SCOPE_PERSONAL;
    }

    private Long currentUserId() {
        DataScopeContext context = DataScopeContext.current();
        if (context == null || context.getUserId() == null) {
            throw new BizException(401, "登录已失效，请重新登录");
        }
        return context.getUserId();
    }

    public PrintTemplateVO toVO(SysPrintTemplate entity) {
        PrintTemplateVO vo = new PrintTemplateVO();
        vo.setId(entity.getId());
        vo.setScope(entity.getScope());
        vo.setOwnerUserId(entity.getOwnerUserId());
        vo.setName(entity.getName());
        vo.setPaperWidthMm(entity.getPaperWidthMm());
        vo.setTitle(entity.getTitle());
        vo.setShow(parseShow(entity.getShowJson()));
        vo.setFooterShow(Integer.valueOf(1).equals(entity.getFooterShow()));
        vo.setFooterText(entity.getFooterText());
        vo.setIsDefault(Integer.valueOf(1).equals(entity.getIsDefault()));
        vo.setStatus(entity.getStatus());
        return vo;
    }

    private Map<String, Boolean> parseShow(String json) {
        if (json == null || json.isBlank()) {
            return defaultShow();
        }
        try {
            return mergeShow(objectMapper.readValue(json, new TypeReference<Map<String, Boolean>>() {
            }));
        } catch (Exception e) {
            return defaultShow();
        }
    }

    private EffectiveTemplateVO effective(SysPrintTemplate template, String source) {
        EffectiveTemplateVO vo = new EffectiveTemplateVO();
        vo.setTemplate(toVO(template));
        vo.setSource(source);
        return vo;
    }

    private SysPrintTemplate builtin() {
        SysPrintTemplate template = new SysPrintTemplate();
        template.setId(0L);
        template.setScope(SCOPE_GLOBAL);
        template.setName("内置客户联");
        template.setPaperWidthMm(80);
        template.setTitle("君达集配客户联");
        template.setFooterShow(1);
        template.setFooterText(DEFAULT_FOOTER);
        template.setIsDefault(1);
        template.setStatus(1);
        template.setShowJson(toJson(defaultShow()));
        return template;
    }

    private String toJson(Map<String, Boolean> show) {
        try {
            return objectMapper.writeValueAsString(show);
        } catch (Exception e) {
            return "{}";
        }
    }
}
