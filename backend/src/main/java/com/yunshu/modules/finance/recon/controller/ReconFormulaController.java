package com.yunshu.modules.finance.recon.controller;

import com.yunshu.common.result.ApiResult;
import com.yunshu.modules.finance.recon.dto.ReconFormulaRollbackRequest;
import com.yunshu.modules.finance.recon.dto.ReconFormulaSaveRequest;
import com.yunshu.modules.finance.recon.dto.ReconFormulaStatusRequest;
import com.yunshu.modules.finance.recon.dto.ReconFormulaTrialRequest;
import com.yunshu.modules.finance.recon.service.ReconFormulaService;
import com.yunshu.modules.finance.recon.vo.ReconFormulaCatalogVO;
import com.yunshu.modules.finance.recon.vo.ReconFormulaHistoryVO;
import com.yunshu.modules.finance.recon.vo.ReconFormulaTrialVO;
import com.yunshu.modules.finance.recon.vo.ReconFormulaVO;
import com.yunshu.modules.finance.recon.vo.ReconFormulaVariableVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

/**
 * 财务配置 · 对账公式（网点对账 P0-A）。
 * 结算公式为系统内置只读；落货分成公式支持 CRUD + 默认唯一 + 版本历史 + 回滚 + 试算。
 * 权限沿用菜单/按钮种子（本切片不新增权限码）。
 */
@Tag(name = "系统配置-对账公式")
@RestController
@RequestMapping("/api/v1/system/config/recon-formula")
@RequiredArgsConstructor
public class ReconFormulaController {

    private final ReconFormulaService reconFormulaService;

    @Operation(summary = "对账公式配置页：结算公式 + 落货分成列表 + 变量字典")
    @GetMapping
    public ApiResult<ReconFormulaCatalogVO> catalog() {
        return ApiResult.ok(reconFormulaService.catalog());
    }

    @Operation(summary = "公式列表（可按类型过滤）")
    @GetMapping("/list")
    public ApiResult<List<ReconFormulaVO>> list(@RequestParam(required = false) Integer formulaType) {
        return ApiResult.ok(reconFormulaService.list(formulaType));
    }

    @Operation(summary = "变量字典：formulaType=2（默认）落货分成变量，=1 结算公式变量")
    @GetMapping("/variables")
    public ApiResult<List<ReconFormulaVariableVO>> variables(
            @RequestParam(required = false, defaultValue = "2") Integer formulaType) {
        return ApiResult.ok(reconFormulaService.variables(formulaType));
    }

    @Operation(summary = "公式详情")
    @GetMapping("/{id}")
    public ApiResult<ReconFormulaVO> detail(@PathVariable Long id) {
        return ApiResult.ok(reconFormulaService.detail(id));
    }

    @Operation(summary = "新增落货分成公式（首条自动设为默认）")
    @PostMapping
    public ApiResult<ReconFormulaVO> create(@RequestBody @Valid ReconFormulaSaveRequest request) {
        return ApiResult.ok(reconFormulaService.create(request));
    }

    @Operation(summary = "编辑落货分成公式（版本自增，写历史）")
    @PutMapping("/{id}")
    public ApiResult<ReconFormulaVO> update(@PathVariable Long id,
                                            @RequestBody @Valid ReconFormulaSaveRequest request) {
        return ApiResult.ok(reconFormulaService.update(id, request));
    }

    @Operation(summary = "设为默认公式（同类型唯一）")
    @PostMapping("/{id}/default")
    public ApiResult<ReconFormulaVO> setDefault(@PathVariable Long id) {
        return ApiResult.ok(reconFormulaService.setDefault(id));
    }

    @Operation(summary = "启用/停用公式")
    @PostMapping("/{id}/status")
    public ApiResult<ReconFormulaVO> updateStatus(@PathVariable Long id,
                                                  @RequestBody @Valid ReconFormulaStatusRequest request) {
        return ApiResult.ok(reconFormulaService.updateStatus(id, request.getStatus()));
    }

    @Operation(summary = "删除公式（被网点引用时 409）")
    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable Long id) {
        reconFormulaService.delete(id);
        return ApiResult.ok(null);
    }

    @Operation(summary = "公式变更历史（最近 20 版）")
    @GetMapping("/{id}/history")
    public ApiResult<List<ReconFormulaHistoryVO>> history(@PathVariable Long id) {
        return ApiResult.ok(reconFormulaService.history(id));
    }

    @Operation(summary = "回滚到历史版本（生成新版本）")
    @PostMapping("/{id}/rollback")
    public ApiResult<ReconFormulaVO> rollback(@PathVariable Long id,
                                              @RequestBody @Valid ReconFormulaRollbackRequest request) {
        return ApiResult.ok(reconFormulaService.rollback(id, request));
    }

    @Operation(summary = "公式试算（不落库，允许草稿表达式）")
    @PostMapping("/trial")
    public ApiResult<ReconFormulaTrialVO> trial(@RequestBody ReconFormulaTrialRequest request) {
        return ApiResult.ok(reconFormulaService.trial(request));
    }
}
