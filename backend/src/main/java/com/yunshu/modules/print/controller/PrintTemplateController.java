package com.yunshu.modules.print.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.print.dto.PrintTemplateSaveRequest;
import com.yunshu.modules.print.service.PrintTemplateService;
import com.yunshu.modules.print.vo.EffectiveTemplateVO;
import com.yunshu.modules.print.vo.PrintTemplateVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "开单打印-小票模版")
@RestController
@RequestMapping("/api/v1/print/templates")
@RequiredArgsConstructor
public class PrintTemplateController {

    private final PrintTemplateService templateService;

    @Operation(summary = "模版列表：GLOBAL 只读，PERSONAL 仅当前用户")
    @GetMapping
    public ApiResult<List<PrintTemplateVO>> list(@RequestParam(defaultValue = "PERSONAL") String scope) {
        return ApiResult.ok(templateService.list(scope));
    }

    @Operation(summary = "当前生效默认：个人默认 → 全局默认 → 内置")
    @GetMapping("/effective")
    public ApiResult<EffectiveTemplateVO> effective() {
        return ApiResult.ok(templateService.effective());
    }

    @Operation(summary = "新增模版")
    @PostMapping
    public ApiResult<PrintTemplateVO> create(@RequestBody PrintTemplateSaveRequest request) {
        return ApiResult.ok(templateService.create(request));
    }

    @Operation(summary = "修改模版")
    @PutMapping("/{id}")
    public ApiResult<PrintTemplateVO> update(@PathVariable Long id,
                                             @RequestBody PrintTemplateSaveRequest request) {
        return ApiResult.ok(templateService.update(id, request));
    }

    @Operation(summary = "删除模版：默认模版需先切换")
    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable Long id) {
        templateService.delete(id);
        return ApiResult.ok(null);
    }

    @Operation(summary = "设为默认：个人默认限本人，全局默认需管理员")
    @PutMapping("/{id}/default")
    public ApiResult<PrintTemplateVO> setDefault(@PathVariable Long id) {
        return ApiResult.ok(templateService.setDefault(id));
    }

    @Operation(summary = "复制为我的模版")
    @PostMapping("/{id}/copy-to-personal")
    public ApiResult<PrintTemplateVO> copyToPersonal(@PathVariable Long id) {
        return ApiResult.ok(templateService.copyToPersonal(id));
    }
}
