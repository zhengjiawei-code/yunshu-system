package com.yunshu.modules.finance.recon.formula;

import com.yunshu.common.exception.BizException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 对账公式变量字典（后端唯一来源，前端 /recon-formula/variables 同源拉取）。
 * <p>
 * 两类公式共用同一套语法，但变量域不同：
 * <ul>
 *   <li>结算公式（formula_type=1）：9 项费用 + 落货分成合计，整单求值一次；</li>
 *   <li>落货分成公式（formula_type=2）：该票金额字段 + 结算比例 + 计量字段，按票求值。</li>
 * </ul>
 * 新增变量只改本枚举，数据库零变更。
 */
public final class ReconFormulaVariables {

    /** 仅结算公式可用 */
    public static final int SCOPE_SETTLE = 1;
    /** 仅落货分成公式可用 */
    public static final int SCOPE_SHARE = 2;
    /** 两类公式共用 */
    public static final int SCOPE_BOTH = 3;

    /** RATIO 是唯一允许在落货分成公式里出现的非金额变量 */
    public static final String RATIO = "RATIO";
    /** 落货分成合计：只能出现在结算公式，type=2 引用会自我循环 */
    public static final String LANDING_SHARE = "LANDING_SHARE";

    private static final Map<String, Variable> DICT = new LinkedHashMap<>();

    /**
     * 费用项类变量 → sys_fee_type.fee_code（展示编码）。
     * <p>
     * 表达式里写的是 token（如 ARRIVE_TRANSPORT），但业务口径认的是费用编码（FEE0012），
     * 因此展示统一用「费用名称(FEE0012)」，插回表达式仍用 token，两者不可混用：
     * 运单金额字段类变量（PREPAID/COLLECT_FEE…）没有独立费用编码，展示编码即 token 本身。
     */
    private static final Map<String, String> FEE_CODES = Map.of(
            "DISPATCH", "FEE0022",
            "DISPATCH_OTHER", "FEE0026",
            "TRANSFER", "FEE0023",
            "TRANSFER_DELIVERY", "FEE0027",
            "ARRIVE_TRANSPORT", "FEE0012",
            "ARRIVE_UNLOAD", "FEE0019",
            "ARRIVE_OTHER", "FEE0020",
            LANDING_SHARE, "RCP01");

    static {
        // —— 共用 ——
        register("COLLECT", "到付运费", SCOPE_BOTH, true, "biz_waybill.collect_fee");
        register("COD", "代收款", SCOPE_BOTH, true, "biz_waybill.cod_amount");
        register("DISPATCH", "派送费", SCOPE_BOTH, true, "biz_waybill_fee.FEE0022");
        register("DISPATCH_OTHER", "派送其他费", SCOPE_BOTH, true, "biz_waybill_fee.FEE0026");
        register("TRANSFER", "外转费", SCOPE_BOTH, true, "biz_waybill_fee.FEE0023");
        register("TRANSFER_DELIVERY", "外转送货费", SCOPE_BOTH, true, "biz_waybill_fee.FEE0027");
        register("ARRIVE_TRANSPORT", "到站付运输费", SCOPE_BOTH, true, "biz_waybill_fee.FEE0012（按车次分摊）");
        register("ARRIVE_UNLOAD", "到站卸车费", SCOPE_BOTH, true, "biz_waybill_fee.FEE0019（按车次分摊）");
        register("ARRIVE_OTHER", "到站其他费", SCOPE_BOTH, true, "biz_waybill_fee.FEE0020（按车次分摊）");

        // —— 仅结算公式 ——
        register(LANDING_SHARE, "落货分成合计", SCOPE_SETTLE, true, "由落货分成公式逐票算好后汇总");

        // —— 仅落货分成公式 ——
        register(RATIO, "结算比例", SCOPE_SHARE, false, "sys_dept.settle_ratio / 账单快照（单位：%）");
        register("TOTAL_FEE", "运单运费合计", SCOPE_SHARE, true, "biz_waybill.total_fee");
        register("VALID_FREIGHT", "有效运费", SCOPE_SHARE, true, "biz_waybill.valid_freight（已扣返款）");
        register("PREPAID", "现付运费", SCOPE_SHARE, true, "biz_waybill.prepaid_fee");
        register("COLLECT_FEE", "到付运费", SCOPE_SHARE, true, "biz_waybill.collect_fee");
        register("MONTHLY", "月结运费", SCOPE_SHARE, true, "biz_waybill.monthly_fee");
        register("RETURN_FEE", "回付运费", SCOPE_SHARE, true, "biz_waybill.return_fee");
        register("REBATE", "返款合计", SCOPE_SHARE, true, "biz_waybill.rebate_total");
        register("WEIGHT", "计费重量", SCOPE_SHARE, false, "biz_waybill.weight（千克）");
        register("VOLUME", "计费体积", SCOPE_SHARE, false, "biz_waybill.volume（立方米）");
        register("PIECES", "件数", SCOPE_SHARE, false, "biz_waybill.quantity");
    }

    private ReconFormulaVariables() {
    }

    /** 变量定义；amount=true 表示金额类（可作为落货分成公式的基数 base_var） */
    public record Variable(String token, String label, int scope, boolean amount, String source) {
    }

    private static void register(String token, String label, int scope, boolean amount, String source) {
        DICT.put(token, new Variable(token, label, scope, amount, source));
    }

    /** 全量字典（顺序即前端展示顺序） */
    public static List<Variable> all() {
        return new ArrayList<>(DICT.values());
    }

    /** 指定公式类型可用的变量 */
    public static List<Variable> allowedFor(int formulaType) {
        return DICT.values().stream().filter(item -> usable(item, formulaType)).toList();
    }

    public static Variable find(String token) {
        if (token == null) {
            return null;
        }
        return DICT.get(token.trim().toUpperCase(Locale.ROOT));
    }

    /** 展示编码：费用项类返回 fee_code，运单字段类返回 token 本身 */
    public static String displayCode(String token) {
        if (token == null) {
            return null;
        }
        String key = token.trim().toUpperCase(Locale.ROOT);
        Variable variable = DICT.get(key);
        return FEE_CODES.getOrDefault(key, key);
    }

    /** 该 token 关联的费用编码（仅费用项类变量有值），用于回查 sys_fee_type.fee_name */
    public static String feeCodeOf(String token) {
        return token == null ? null : FEE_CODES.get(token.trim().toUpperCase(Locale.ROOT));
    }

    /** 展示名：名称(编码)，全站统一格式，避免「PREPAID / 现付」各处写法不一致 */
    public static String display(String token, String label) {
        return label + "(" + displayCode(token) + ")";
    }

    /** 取变量并校验是否可用于该公式类型；不合法直接 400 */
    public static Variable require(String token, int formulaType) {
        Variable variable = find(token);
        if (variable == null) {
            throw new BizException(400, "公式包含未定义变量：" + token);
        }
        if (!usable(variable, formulaType)) {
            throw new BizException(400, denyMessage(variable, formulaType));
        }
        return variable;
    }

    /** 落货分成基数：必须是本类型可用的金额类变量 */
    public static Variable requireBase(String token) {
        Variable variable = find(token);
        if (variable == null) {
            throw new BizException(400, "基数变量未定义：" + token);
        }
        if (!usable(variable, 2) || !variable.amount()) {
            throw new BizException(400, "基数变量必须是落货分成公式可用的金额类变量：" + token);
        }
        return variable;
    }

    private static boolean usable(Variable variable, int formulaType) {
        if (formulaType == 1) {
            return variable.scope() == SCOPE_SETTLE || variable.scope() == SCOPE_BOTH;
        }
        return variable.scope() == SCOPE_SHARE || variable.scope() == SCOPE_BOTH;
    }

    private static String denyMessage(Variable variable, int formulaType) {
        if (formulaType == 2 && LANDING_SHARE.equals(variable.token())) {
            return "落货分成公式不能引用落货分成合计（会自我循环）";
        }
        if (formulaType == 1 && RATIO.equals(variable.token())) {
            return "结算公式不能引用结算比例";
        }
        return "变量 " + variable.token() + " 不能用于该类型公式";
    }
}
