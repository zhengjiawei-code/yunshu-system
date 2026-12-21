package com.yunshu.modules.finance.recon.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.finance.recon.dto.ReconFormulaRollbackRequest;
import com.yunshu.modules.finance.recon.dto.ReconFormulaSaveRequest;
import com.yunshu.modules.finance.recon.dto.ReconFormulaTrialRequest;
import com.yunshu.modules.finance.recon.entity.SysReconFormula;
import com.yunshu.modules.finance.recon.entity.SysReconFormulaHistory;
import com.yunshu.modules.finance.recon.formula.ReconFormulaParser;
import com.yunshu.modules.finance.recon.formula.ReconFormulaVariables;
import com.yunshu.modules.finance.recon.mapper.SysReconFormulaHistoryMapper;
import com.yunshu.modules.finance.recon.mapper.SysReconFormulaMapper;
import com.yunshu.modules.finance.recon.vo.ReconFormulaCatalogVO;
import com.yunshu.modules.finance.recon.vo.ReconFormulaHistoryVO;
import com.yunshu.modules.finance.recon.vo.ReconFormulaTrialVO;
import com.yunshu.modules.finance.recon.vo.ReconFormulaVO;
import com.yunshu.modules.finance.recon.vo.ReconFormulaVariableVO;
import com.yunshu.modules.operation.entity.BizWaybill;
import com.yunshu.modules.operation.mapper.BizWaybillMapper;
import com.yunshu.modules.system.dept.entity.SysDept;
import com.yunshu.modules.system.dept.mapper.SysDeptMapper;
import com.yunshu.modules.system.dept.service.UserOrgService;
import com.yunshu.modules.system.user.entity.SysUser;
import com.yunshu.modules.system.user.mapper.SysUserMapper;
import com.yunshu.modules.transport.entity.SysFeeType;
import com.yunshu.modules.transport.mapper.SysFeeTypeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 对账公式服务：结算公式（type=1，内置只读）+ 落货分成公式（type=2，可配置）。
 * <p>
 * 关键口径：
 * <ul>
 *   <li>默认唯一性只按 formula_type 分组（不区分 settle_mode），库上不建唯一索引，
 *       由本类事务 + {@code SELECT ... FOR UPDATE} 保证「先全清、再置 1」不撞索引；</li>
 *   <li>每次保存 version+1 并写 sys_recon_formula_history，保留最近 20 版；</li>
 *   <li>formula_type=1 一律只读：编辑/启停/删除/回滚直接 403；</li>
 *   <li>删除前检查 sys_dept.landing_share_formula_id 引用，被引用返回 409。</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ReconFormulaService {

    private static final int TYPE_SETTLE = 1;
    private static final int TYPE_SHARE = 2;
    /** 落货分成公式当前只用于「按比例」结算 */
    private static final int SETTLE_MODE_RATIO = 2;
    private static final long HQ_DEPT_ID = 1L;
    private static final int HISTORY_LIMIT = 20;

    private static final int CHANGE_CREATE = 1;
    private static final int CHANGE_UPDATE = 2;
    private static final int CHANGE_SET_DEFAULT = 3;
    private static final int CHANGE_DISABLE = 4;
    private static final int CHANGE_ENABLE = 5;
    private static final int CHANGE_ROLLBACK = 6;
    private static final int CHANGE_DELETE = 7;

    private static final Map<Integer, String> CHANGE_TYPE_NAME = Map.of(
            CHANGE_CREATE, "新增",
            CHANGE_UPDATE, "编辑",
            CHANGE_SET_DEFAULT, "设为默认",
            CHANGE_DISABLE, "停用",
            CHANGE_ENABLE, "启用",
            CHANGE_ROLLBACK, "回滚",
            CHANGE_DELETE, "删除"
    );

    private final SysReconFormulaMapper formulaMapper;
    private final SysReconFormulaHistoryMapper historyMapper;
    private final SysDeptMapper deptMapper;
    private final SysUserMapper userMapper;
    private final BizWaybillMapper waybillMapper;
    private final SysFeeTypeMapper feeTypeMapper;
    private final UserOrgService userOrgService;

    /* ---------------- 查询 ---------------- */

    /** 财务配置页整页数据：结算公式 + 落货分成列表 + 变量字典 */
    public ReconFormulaCatalogVO catalog() {
        ReconFormulaCatalogVO vo = new ReconFormulaCatalogVO();
        List<SysReconFormula> all = formulaMapper.selectList(Wrappers.<SysReconFormula>lambdaQuery()
                .orderByAsc(SysReconFormula::getFormulaType)
                .orderByDesc(SysReconFormula::getIsDefault)
                .orderByAsc(SysReconFormula::getId));
        Map<Long, Long> refs = referencedCount(all.stream().map(SysReconFormula::getId).toList());
        Map<Long, String> userNames = userNames(all);
        for (SysReconFormula formula : all) {
            if (Objects.equals(TYPE_SETTLE, formula.getFormulaType())) {
                if (vo.getSettleFormula() == null) {
                    vo.setSettleFormula(toVO(formula, refs, userNames));
                }
            } else {
                if (vo.getShareFormulas() == null) {
                    vo.setShareFormulas(new ArrayList<>());
                }
                vo.getShareFormulas().add(toVO(formula, refs, userNames));
            }
        }
        if (vo.getShareFormulas() == null) {
            vo.setShareFormulas(List.of());
        }
        vo.setVariables(variables());
        vo.setSettleVariables(variables(TYPE_SETTLE));
        return vo;
    }

    public List<ReconFormulaVO> list(Integer formulaType) {
        List<SysReconFormula> rows = formulaMapper.selectList(Wrappers.<SysReconFormula>lambdaQuery()
                .eq(formulaType != null, SysReconFormula::getFormulaType, formulaType)
                .orderByDesc(SysReconFormula::getIsDefault)
                .orderByAsc(SysReconFormula::getId));
        Map<Long, Long> refs = referencedCount(rows.stream().map(SysReconFormula::getId).toList());
        Map<Long, String> userNames = userNames(rows);
        return rows.stream().map(row -> toVO(row, refs, userNames)).toList();
    }

    public ReconFormulaVO detail(Long id) {
        SysReconFormula formula = require(id);
        return toVO(formula, referencedCount(List.of(id)), userNames(List.of(formula)));
    }

    /** 变量字典：默认返回落货分成公式可用变量；type=1 返回结算公式可用变量 */
    public List<ReconFormulaVariableVO> variables() {
        return variables(TYPE_SHARE);
    }

    public List<ReconFormulaVariableVO> variables(int formulaType) {
        List<ReconFormulaVariables.Variable> defs = ReconFormulaVariables.allowedFor(formulaType);
        Map<String, String> feeNames = feeNameMap(defs.stream()
                .map(ReconFormulaVariables.Variable::token).toList());
        List<ReconFormulaVariableVO> list = new ArrayList<>();
        for (ReconFormulaVariables.Variable variable : defs) {
            ReconFormulaVariableVO vo = new ReconFormulaVariableVO();
            vo.setToken(variable.token());
            String label = feeNames.getOrDefault(variable.token(), variable.label());
            vo.setLabel(label);
            vo.setCode(ReconFormulaVariables.displayCode(variable.token()));
            vo.setDisplay(ReconFormulaVariables.display(variable.token(), label));
            vo.setScope(variable.scope());
            vo.setAmount(variable.amount());
            vo.setSource(variable.source());
            list.add(vo);
        }
        return list;
    }

    /**
     * 变量 token → 费用名称：费用项类变量按 fee_code 回查 sys_fee_type.fee_name（以费用管理页为准，
     * 改名后这里自动跟随）；运单字段类变量用字典内置中文名。查不到时回退字典名。
     */
    private Map<String, String> feeNameMap(List<String> tokens) {
        Map<String, String> tokenToFeeCode = new LinkedHashMap<>();
        for (String token : tokens) {
            String feeCode = ReconFormulaVariables.feeCodeOf(token);
            if (feeCode != null) {
                tokenToFeeCode.put(token, feeCode);
            }
        }
        Map<String, String> result = new HashMap<>();
        if (tokenToFeeCode.isEmpty()) {
            return result;
        }
        List<SysFeeType> types = feeTypeMapper.selectList(Wrappers.<SysFeeType>lambdaQuery()
                .in(SysFeeType::getFeeCode, tokenToFeeCode.values()));
        Map<String, String> feeNames = new HashMap<>();
        for (SysFeeType type : types) {
            feeNames.put(type.getFeeCode(), type.getFeeName());
        }
        tokenToFeeCode.forEach((token, feeCode) -> {
            String name = feeNames.get(feeCode);
            if (name != null && !name.isBlank()) {
                result.put(token, name);
            }
        });
        return result;
    }

    /** 当前默认落货分成公式；不存在或已停用返回 null */
    public SysReconFormula defaultShareFormula() {
        return formulaMapper.selectOne(Wrappers.<SysReconFormula>lambdaQuery()
                .eq(SysReconFormula::getFormulaType, TYPE_SHARE)
                .eq(SysReconFormula::getIsDefault, true)
                .last("LIMIT 1"));
    }

    /**
     * 机构侧选用落货分成公式：id 为空表示跟随默认（Q43/Q44）。
     * 公式必须存在、属于 type=2 且处于启用状态，否则 400 阻断并提示去财务配置。
     */
    public SysReconFormula resolveShareFormula(Long formulaId) {
        if (formulaId == null) {
            SysReconFormula fallback = defaultShareFormula();
            if (fallback == null) {
                throw new BizException(400, "请先在 财务配置 → 对账公式 设置默认落货分成公式");
            }
            if (!Objects.equals(1, fallback.getStatus())) {
                throw new BizException(400, "默认落货分成公式已停用，请重新配置");
            }
            return fallback;
        }
        SysReconFormula formula = formulaMapper.selectById(formulaId);
        if (formula == null || !Objects.equals(TYPE_SHARE, formula.getFormulaType())) {
            throw new BizException(400, "所引用落货分成公式不存在，请重新配置");
        }
        if (!Objects.equals(1, formula.getStatus())) {
            throw new BizException(400, "所引用落货分成公式已停用，请重新配置");
        }
        return formula;
    }

    public List<ReconFormulaHistoryVO> history(Long id) {
        require(id);
        List<SysReconFormulaHistory> rows = historyMapper.selectList(
                Wrappers.<SysReconFormulaHistory>lambdaQuery()
                        .eq(SysReconFormulaHistory::getFormulaId, id)
                        .orderByDesc(SysReconFormulaHistory::getVersion)
                        .orderByDesc(SysReconFormulaHistory::getId));
        Map<Long, String> names = userNameMap(rows.stream().map(SysReconFormulaHistory::getChangeBy)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        return rows.stream().map(row -> toHistoryVO(row, names)).toList();
    }

    /* ---------------- 写操作 ---------------- */

    @Transactional(rollbackFor = Exception.class)
    public ReconFormulaVO create(ReconFormulaSaveRequest request) {
        Long operator = requireHqOperator();
        String name = requireName(request.getFormulaName());
        ReconFormulaParser.compile(request.getExpression(), TYPE_SHARE, true);
        ReconFormulaVariables.requireBase(request.getBaseVar());
        if (existsName(TYPE_SHARE, name, null)) {
            throw new BizException(400, "已存在同名落货分成公式：" + name);
        }

        SysReconFormula entity = new SysReconFormula();
        entity.setFormulaType(TYPE_SHARE);
        entity.setSettleMode(SETTLE_MODE_RATIO);
        entity.setFormulaName(name);
        entity.setExpression(request.getExpression().trim());
        entity.setBaseVar(request.getBaseVar().trim().toUpperCase(Locale.ROOT));
        entity.setDescription(trim(request.getDescription()));
        entity.setIsBuiltin(false);
        entity.setIsDefault(false);
        entity.setStatus(1);
        entity.setVersion(1);
        entity.setDeptId(HQ_DEPT_ID);
        entity.setCreateBy(operator);
        entity.setUpdateBy(operator);
        formulaMapper.insert(entity);

        // 首条公式或显式勾选默认 → 占为默认（同组唯一）
        boolean makeDefault = Boolean.TRUE.equals(request.getIsDefault())
                || defaultShareFormula() == null;
        String remark = makeDefault ? "新增并设为默认" : "新增";
        if (makeDefault) {
            clearDefault(TYPE_SHARE, entity.getId());
            entity.setIsDefault(true);
            entity.setUpdateBy(operator);
            formulaMapper.updateById(entity);
        }
        saveHistory(entity, CHANGE_CREATE, operator, remark);
        return detail(entity.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public ReconFormulaVO update(Long id, ReconFormulaSaveRequest request) {
        Long operator = requireHqOperator();
        SysReconFormula existing = requireEditable(id);
        if (request.getVersion() != null && !Objects.equals(request.getVersion(), existing.getVersion())) {
            throw new BizException(409, "公式已被他人修改，请刷新后重试");
        }
        String name = requireName(request.getFormulaName());
        ReconFormulaParser.compile(request.getExpression(), TYPE_SHARE, true);
        ReconFormulaVariables.requireBase(request.getBaseVar());
        if (existsName(TYPE_SHARE, name, id)) {
            throw new BizException(400, "已存在同名落货分成公式：" + name);
        }

        existing.setFormulaName(name);
        existing.setExpression(request.getExpression().trim());
        existing.setBaseVar(request.getBaseVar().trim().toUpperCase(Locale.ROOT));
        existing.setDescription(trim(request.getDescription()));
        existing.setVersion(existing.getVersion() + 1);
        existing.setUpdateBy(operator);
        if (Boolean.TRUE.equals(request.getIsDefault()) && !Boolean.TRUE.equals(existing.getIsDefault())) {
            if (!Objects.equals(1, existing.getStatus())) {
                throw new BizException(400, "停用公式不能设为默认");
            }
            clearDefault(TYPE_SHARE, id);
            existing.setIsDefault(true);
        }
        formulaMapper.updateById(existing);
        saveHistory(existing, CHANGE_UPDATE, operator, null);
        return detail(id);
    }

    /** 设为默认：分组锁 + 先全清再置 1（不建唯一索引，避免中间态冲突） */
    @Transactional(rollbackFor = Exception.class)
    public ReconFormulaVO setDefault(Long id) {
        Long operator = requireHqOperator();
        SysReconFormula target = requireEditable(id);
        if (!Objects.equals(1, target.getStatus())) {
            throw new BizException(400, "停用公式不能设为默认");
        }
        List<SysReconFormula> group = formulaMapper.selectList(Wrappers.<SysReconFormula>lambdaQuery()
                .eq(SysReconFormula::getFormulaType, TYPE_SHARE)
                .last("FOR UPDATE"));
        for (SysReconFormula row : group) {
            if (Boolean.TRUE.equals(row.getIsDefault()) && !Objects.equals(row.getId(), id)) {
                row.setIsDefault(false);
                row.setUpdateBy(operator);
                formulaMapper.updateById(row);
            }
        }
        target.setIsDefault(true);
        target.setUpdateBy(operator);
        formulaMapper.updateById(target);
        saveHistory(target, CHANGE_SET_DEFAULT, operator, null);
        return detail(id);
    }

    /**
     * 启用/停用。停用「默认公式」时同步清空 is_default：否则系统会停在
     * 「默认公式已停用」的死锁状态（新建公式不会自动占默认、网点也无法保存按比例配置）。
     * 依赖该默认公式的网点数由 dependentDeptCount 返回，供前端提示「需重新指定默认公式」。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReconFormulaVO updateStatus(Long id, Integer status) {
        Long operator = requireHqOperator();
        SysReconFormula target = requireEditable(id);
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(400, "状态只能是 0 停用 1 启用");
        }
        if (Objects.equals(target.getStatus(), status)) {
            return detail(id);
        }
        boolean wasDefault = Boolean.TRUE.equals(target.getIsDefault());
        target.setStatus(status);
        if (status == 0 && wasDefault) {
            target.setIsDefault(false);
        }
        target.setUpdateBy(operator);
        formulaMapper.updateById(target);
        saveHistory(target, status == 1 ? CHANGE_ENABLE : CHANGE_DISABLE, operator,
                status == 0 && wasDefault ? "停用并取消默认（依赖该公式的按比例网点需重新指定）" : null);
        return detail(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Long operator = requireHqOperator();
        SysReconFormula target = requireEditable(id);
        long refs = countDeptRefs(id);
        if (refs > 0) {
            throw new BizException(409, "公式已被 " + refs + " 个网点引用，请先解除引用");
        }
        saveHistory(target, CHANGE_DELETE, operator, null);
        formulaMapper.deleteById(id);
    }

    /** 回滚到历史版本：以快照为入参走保存，生成新版本（不覆盖历史） */
    @Transactional(rollbackFor = Exception.class)
    public ReconFormulaVO rollback(Long id, ReconFormulaRollbackRequest request) {
        Long operator = requireHqOperator();
        SysReconFormula existing = requireEditable(id);
        if (request.getVersion() != null && !Objects.equals(request.getVersion(), existing.getVersion())) {
            throw new BizException(409, "公式已被他人修改，请刷新后重试");
        }
        SysReconFormulaHistory target = historyMapper.selectOne(
                Wrappers.<SysReconFormulaHistory>lambdaQuery()
                        .eq(SysReconFormulaHistory::getFormulaId, id)
                        .eq(SysReconFormulaHistory::getVersion, request.getTargetVersion())
                        .orderByDesc(SysReconFormulaHistory::getId)
                        .last("LIMIT 1"));
        if (target == null) {
            throw new BizException(400, "该历史版本不存在，无法回滚");
        }
        ReconFormulaParser.compile(target.getExpression(), TYPE_SHARE, true);
        ReconFormulaVariables.requireBase(target.getBaseVar());

        existing.setFormulaName(target.getFormulaName());
        existing.setExpression(target.getExpression());
        existing.setBaseVar(target.getBaseVar());
        existing.setDescription(target.getDescription());
        existing.setVersion(existing.getVersion() + 1);
        existing.setUpdateBy(operator);
        formulaMapper.updateById(existing);
        saveHistory(existing, CHANGE_ROLLBACK, operator, "回滚自 v" + target.getVersion());
        return detail(id);
    }

    /* ---------------- 试算 ---------------- */

    public ReconFormulaTrialVO trial(ReconFormulaTrialRequest request) {
        int formulaType = request.getFormulaType() == null ? TYPE_SHARE : request.getFormulaType();
        String expression = request.getExpression();
        String baseVar = null;
        if (!StringUtils.hasText(expression)) {
            if (request.getFormulaId() == null) {
                throw new BizException(400, "请提供表达式或公式ID");
            }
            SysReconFormula saved = require(request.getFormulaId());
            expression = saved.getExpression();
            formulaType = saved.getFormulaType();
            baseVar = saved.getBaseVar();
        }
        ReconFormulaParser.Compiled compiled = ReconFormulaParser.compile(
                expression, formulaType, formulaType == TYPE_SHARE);

        Map<String, BigDecimal> context = new LinkedHashMap<>();
        BizWaybill waybill = null;
        if (request.getWaybillId() != null) {
            waybill = waybillMapper.selectById(request.getWaybillId());
            if (waybill == null) {
                throw new BizException(400, "样例运单不存在");
            }
            context.putAll(waybillVariables(waybill));
        }
        if (request.getRatio() != null) {
            context.put(ReconFormulaVariables.RATIO, request.getRatio());
        }
        if (request.getVariables() != null) {
            request.getVariables().forEach((key, value) -> {
                if (key != null && value != null) {
                    context.put(key.trim().toUpperCase(Locale.ROOT), value);
                }
            });
        }

        BigDecimal result = compiled.eval(context);
        if (formulaType == TYPE_SHARE && result.signum() < 0) {
            throw new BizException(400, "落货分成试算为负数，请检查公式");
        }

        ReconFormulaTrialVO vo = new ReconFormulaTrialVO();
        vo.setFormulaType(formulaType);
        vo.setExpression(compiled.expression());
        vo.setBaseVar(baseVar);
        vo.setRatio(context.get(ReconFormulaVariables.RATIO));
        vo.setResult(result);
        if (waybill != null) {
            vo.setWaybillId(waybill.getId());
            vo.setWaybillNo(waybill.getWaybillNo());
        }
        List<ReconFormulaTrialVO.Line> lines = new ArrayList<>();
        Map<String, String> feeNames = feeNameMap(compiled.variables());
        for (ReconFormulaVariables.Variable variable : compiled.variableDefs()) {
            ReconFormulaTrialVO.Line line = new ReconFormulaTrialVO.Line();
            line.setToken(variable.token());
            String label = feeNames.getOrDefault(variable.token(), variable.label());
            line.setLabel(label);
            line.setCode(ReconFormulaVariables.displayCode(variable.token()));
            line.setDisplay(ReconFormulaVariables.display(variable.token(), label));
            line.setValue(context.getOrDefault(variable.token(), BigDecimal.ZERO));
            lines.add(line);
        }
        vo.setVariables(lines);
        return vo;
    }

    /* ---------------- 内部实现 ---------------- */

    private SysReconFormula require(Long id) {
        if (id == null) {
            throw new BizException(400, "公式ID不能为空");
        }
        SysReconFormula formula = formulaMapper.selectById(id);
        if (formula == null) {
            throw new BizException(400, "公式不存在或已删除");
        }
        return formula;
    }

    /** 取可写公式：结算公式（内置）一律 403 */
    private SysReconFormula requireEditable(Long id) {
        SysReconFormula formula = require(id);
        if (Boolean.TRUE.equals(formula.getIsBuiltin()) || Objects.equals(TYPE_SETTLE, formula.getFormulaType())) {
            throw new BizException(403, "结算公式为系统固定口径，不可修改");
        }
        return formula;
    }

    private String requireName(String name) {
        if (!StringUtils.hasText(name)) {
            throw new BizException(400, "请输入公式名称");
        }
        return name.trim();
    }

    private boolean existsName(int formulaType, String name, Long excludeId) {
        Long count = formulaMapper.selectCount(Wrappers.<SysReconFormula>lambdaQuery()
                .eq(SysReconFormula::getFormulaType, formulaType)
                .eq(SysReconFormula::getFormulaName, name)
                .ne(excludeId != null, SysReconFormula::getId, excludeId));
        if (count != null && count > 0) {
            return true;
        }
        // 逻辑删除行仍占用唯一键 (formula_type, formula_name)：复用同名会直接撞库，必须提前拦
        return formulaMapper.selectDeletedNames(formulaType).stream()
                .anyMatch(item -> item != null && item.equalsIgnoreCase(name));
    }

    private void clearDefault(int formulaType, Long keepId) {
        List<SysReconFormula> rows = formulaMapper.selectList(Wrappers.<SysReconFormula>lambdaQuery()
                .eq(SysReconFormula::getFormulaType, formulaType)
                .eq(SysReconFormula::getIsDefault, true)
                .ne(keepId != null, SysReconFormula::getId, keepId));
        for (SysReconFormula row : rows) {
            row.setIsDefault(false);
            formulaMapper.updateById(row);
        }
    }

    private void saveHistory(SysReconFormula formula, int changeType, Long operator, String remark) {
        SysReconFormulaHistory history = new SysReconFormulaHistory();
        history.setFormulaId(formula.getId());
        history.setVersion(formula.getVersion());
        history.setFormulaName(formula.getFormulaName());
        history.setExpression(formula.getExpression());
        history.setBaseVar(formula.getBaseVar());
        history.setDescription(formula.getDescription());
        history.setIsDefault(Boolean.TRUE.equals(formula.getIsDefault()));
        history.setStatus(formula.getStatus());
        history.setChangeType(changeType);
        history.setChangeBy(operator);
        history.setChangeTime(LocalDateTime.now());
        history.setChangeRemark(remark);
        historyMapper.insert(history);
        trimHistory(formula.getId());
    }

    /** 只保留最近 20 版（对齐毛利公式 HISTORY_LIMIT） */
    private void trimHistory(Long formulaId) {
        List<SysReconFormulaHistory> rows = historyMapper.selectList(
                Wrappers.<SysReconFormulaHistory>lambdaQuery()
                        .eq(SysReconFormulaHistory::getFormulaId, formulaId)
                        .orderByDesc(SysReconFormulaHistory::getId));
        if (rows.size() <= HISTORY_LIMIT) {
            return;
        }
        List<Long> stale = rows.subList(HISTORY_LIMIT, rows.size()).stream()
                .map(SysReconFormulaHistory::getId)
                .toList();
        historyMapper.deleteBatchIds(stale);
    }

    private long countDeptRefs(Long formulaId) {
        Long count = deptMapper.selectCount(Wrappers.<SysDept>lambdaQuery()
                .eq(SysDept::getLandingShareFormulaId, formulaId));
        return count == null ? 0L : count;
    }

    private Map<Long, Long> referencedCount(List<Long> formulaIds) {
        Map<Long, Long> result = new HashMap<>();
        if (formulaIds == null || formulaIds.isEmpty()) {
            return result;
        }
        List<SysDept> depts = deptMapper.selectList(Wrappers.<SysDept>lambdaQuery()
                .in(SysDept::getLandingShareFormulaId, formulaIds));
        for (SysDept dept : depts) {
            result.merge(dept.getLandingShareFormulaId(), 1L, Long::sum);
        }
        return result;
    }

    /** 依赖默认公式的按比例网点数：settle_mode=2 且未显式指定公式（留空=跟随默认） */
    private long defaultDependentCount(Long formulaId) {
        Long count = deptMapper.selectCount(Wrappers.<SysDept>lambdaQuery()
                .eq(SysDept::getDeptType, 5)
                .eq(SysDept::getSettleMode, SETTLE_MODE_RATIO)
                .and(wrapper -> wrapper.isNull(SysDept::getLandingShareFormulaId)
                        .or().eq(SysDept::getLandingShareFormulaId, formulaId)));
        return count == null ? 0L : count;
    }

    /**
     * 公式写操作的唯一入口校验：对账公式是总部级配置，仅总部机构用户可写。
     * <p>
     * 总部判定口径沿用 {@link UserOrgService#current()}：从登录人主机构按 parent_id 上溯，
     * 命中 {@code sys_dept.dept_type=1}（总部）即视为总部用户；命中 dept_type=2（公司）即分公司用户。
     * 这里不依赖 {@code dept_id=1}（部门可直属总部），也不新增权限码 ——
     * 菜单/按钮级权限留到 V71 统一补（见 README §7.1 P0-A 待办）。
     */
    private Long requireHqOperator() {
        UserOrgService.UserOrg org = userOrgService.current();
        if (!org.hq()) {
            throw new BizException(403, "对账公式为总部级配置，仅总部机构用户可维护");
        }
        return org.userId();
    }

    private Map<Long, String> userNames(List<SysReconFormula> formulas) {
        Set<Long> ids = new HashSet<>();
        for (SysReconFormula formula : formulas) {
            if (formula.getCreateBy() != null) {
                ids.add(formula.getCreateBy());
            }
            if (formula.getUpdateBy() != null) {
                ids.add(formula.getUpdateBy());
            }
        }
        return userNameMap(ids);
    }

    private Map<Long, String> userNameMap(Set<Long> ids) {
        Map<Long, String> names = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return names;
        }
        for (SysUser user : userMapper.selectBatchIds(ids)) {
            names.put(user.getId(), user.getRealName());
        }
        return names;
    }

    private ReconFormulaVO toVO(SysReconFormula formula, Map<Long, Long> refs, Map<Long, String> userNames) {
        ReconFormulaVO vo = new ReconFormulaVO();
        vo.setId(formula.getId());
        vo.setFormulaType(formula.getFormulaType());
        vo.setSettleMode(formula.getSettleMode());
        vo.setFormulaName(formula.getFormulaName());
        vo.setExpression(formula.getExpression());
        vo.setBaseVar(formula.getBaseVar());
        vo.setDescription(formula.getDescription());
        vo.setIsBuiltin(formula.getIsBuiltin());
        vo.setIsDefault(formula.getIsDefault());
        vo.setStatus(formula.getStatus());
        vo.setVersion(formula.getVersion());
        vo.setEditable(!Boolean.TRUE.equals(formula.getIsBuiltin()));
        vo.setReferencedDeptCount(refs.getOrDefault(formula.getId(), 0L));
        if (Objects.equals(TYPE_SHARE, formula.getFormulaType())
                && Boolean.TRUE.equals(formula.getIsDefault())) {
            vo.setDependentDeptCount(defaultDependentCount(formula.getId()));
        }
        vo.setCreateByName(userNames.get(formula.getCreateBy()));
        vo.setUpdateByName(userNames.get(formula.getUpdateBy()));
        vo.setCreateTime(formula.getCreateTime());
        vo.setUpdateTime(formula.getUpdateTime());
        return vo;
    }

    private ReconFormulaHistoryVO toHistoryVO(SysReconFormulaHistory row, Map<Long, String> names) {
        ReconFormulaHistoryVO vo = new ReconFormulaHistoryVO();
        vo.setId(row.getId());
        vo.setFormulaId(row.getFormulaId());
        vo.setVersion(row.getVersion());
        vo.setFormulaName(row.getFormulaName());
        vo.setExpression(row.getExpression());
        vo.setBaseVar(row.getBaseVar());
        vo.setDescription(row.getDescription());
        vo.setIsDefault(row.getIsDefault());
        vo.setStatus(row.getStatus());
        vo.setChangeType(row.getChangeType());
        vo.setChangeTypeName(CHANGE_TYPE_NAME.getOrDefault(row.getChangeType(), "未知"));
        vo.setChangeByName(names.get(row.getChangeBy()));
        vo.setChangeTime(row.getChangeTime());
        vo.setChangeRemark(row.getChangeRemark());
        return vo;
    }

    /** 运单字段 → 变量；COLLECT 与 COLLECT_FEE 同源（都映射 collect_fee），不重复计算 */
    private Map<String, BigDecimal> waybillVariables(BizWaybill waybill) {
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        map.put("TOTAL_FEE", nvl(waybill.getTotalFee()));
        map.put("VALID_FREIGHT", nvl(waybill.getValidFreight()));
        map.put("PREPAID", nvl(waybill.getPrepaidFee()));
        map.put("COLLECT_FEE", nvl(waybill.getCollectFee()));
        map.put("COLLECT", nvl(waybill.getCollectFee()));
        map.put("MONTHLY", nvl(waybill.getMonthlyFee()));
        map.put("RETURN_FEE", nvl(waybill.getReturnFee()));
        map.put("REBATE", nvl(waybill.getRebateTotal()));
        map.put("COD", nvl(waybill.getCodAmount()));
        map.put("WEIGHT", nvl(waybill.getWeight()));
        map.put("VOLUME", nvl(waybill.getVolume()));
        map.put("PIECES", waybill.getQuantity() == null
                ? BigDecimal.ZERO : BigDecimal.valueOf(waybill.getQuantity()));
        return map;
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String trim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
