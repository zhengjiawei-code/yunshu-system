package com.yunshu.modules.finance.recon.formula;

import com.yunshu.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 对账公式解析器单测：覆盖 README §5.5 校验矩阵（1/2/3/4/6/7/8/9 的解析器部分），
 * 并用家伟 Q18 的两个基数示例做手算一致性校验。
 * 矩阵第 5/10/11/12 条属于 Service 层（只读 403 / 重名 / 默认唯一 / 引用 409），不在此文件覆盖。
 */
class ReconFormulaParserTest {

    private static final int SETTLE = 1;
    private static final int SHARE = 2;

    private static Map<String, BigDecimal> ctx(Object... pairs) {
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            Object value = pairs[i + 1];
            map.put((String) pairs[i], value instanceof BigDecimal decimal
                    ? decimal : new BigDecimal(value.toString()));
        }
        return map;
    }

    /* ---------------- 校验矩阵 ---------------- */

    @Test
    void row1RejectsSyntaxErrorWithPosition() {
        BizException ex = assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("COLLECT + * COD", SHARE, false));
        assertEquals(400, ex.getCode());
        assertTrue(ex.getMessage().startsWith("公式语法错误：第 "), ex.getMessage());

        assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("ROUND(COLLECT * RATIO / 100, 2", SHARE, true));
        assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("COLLECT COD", SHARE, false));
    }

    @Test
    void row2RejectsUndefinedVariable() {
        BizException ex = assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("COLLECT + UNKNOWN_FEE", SHARE, false));
        assertEquals("公式包含未定义变量：UNKNOWN_FEE", ex.getMessage());
    }

    @Test
    void row2RejectsMergedCollectFeeToken() {
        // COLLECT_FEE 已与 COLLECT 合并（同取 biz_waybill.collect_fee），旧 token 不再接受
        BizException ex = assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("COLLECT_FEE * RATIO / 100", SHARE, false));
        assertEquals("公式包含未定义变量：COLLECT_FEE", ex.getMessage());
    }

    @Test
    void row3RejectsVariableOutsideFormulaType() {
        BizException settleRatio = assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("COLLECT * RATIO", SETTLE, false));
        assertEquals("结算公式不能引用结算比例", settleRatio.getMessage());

        BizException shareLoop = assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("COLLECT - LANDING_SHARE", SHARE, true));
        assertEquals("落货分成公式不能引用落货分成合计（会自我循环）", shareLoop.getMessage());
    }

    @Test
    void row4ShareFormulaMustReferenceRatio() {
        BizException ex = assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("ROUND(TOTAL_FEE * 0.05, 2)", SHARE, true));
        assertEquals("按比例结算的落货分成公式必须引用结算比例 RATIO", ex.getMessage());
        // 结算公式不要求 RATIO
        assertEquals(0, ReconFormulaParser
                .compile("ROUND(COLLECT, 2)", SETTLE, false).variableDefs().size() - 1);
    }

    @Test
    void row6RejectsFunctionOutsideWhitelist() {
        BizException ex = assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("IF(COLLECT > 0, COLLECT, 0)", SHARE, false));
        assertEquals("不支持的函数：IF", ex.getMessage());
        assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("SUM(COLLECT, COD)", SHARE, false));
        assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("POW(COLLECT, 2)", SHARE, false));
    }

    @Test
    void row7RejectsDivideByZero() {
        BizException constant = assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("ROUND(COLLECT / 0, 2)", SHARE, true));
        assertEquals("公式存在除零风险", constant.getMessage());

        BizException runtime = assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("COLLECT / COD", SHARE, false)
                        .eval(ctx("COLLECT", "100", "COD", "0", "RATIO", "3")));
        assertEquals("公式除数不能为 0", runtime.getMessage());
    }

    @Test
    void row8RejectsPureConstantExpression() {
        BizException ex = assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("ROUND(100 * 3 / 100, 2)", SHARE, false));
        assertEquals("公式至少引用一个费用变量", ex.getMessage());
    }

    @Test
    void row9RejectsNegativeLandingShareOnTrial() {
        // 解析器只负责求值；负数拦截在 Service.trial 里，这里确认求值结果可被判负
        BigDecimal result = ReconFormulaParser
                .compile("ROUND(REBATE * RATIO / 100, 2)", SHARE, true)
                .eval(ctx("REBATE", "100", "RATIO", "-3"));
        assertEquals(-1, result.signum());
    }

    @Test
    void rejectsTooLongExpressionTooManyTokensTooDeepNesting() {
        String tooLong = "COLLECT" + " + COLLECT".repeat(120);
        assertTrue(tooLong.length() > ReconFormulaParser.MAX_LENGTH);
        assertEquals("公式长度不能超过 1000 个字符", assertThrows(BizException.class,
                () -> ReconFormulaParser.compile(tooLong, SETTLE, false)).getMessage());

        String tooManyTokens = "COD" + " + COD".repeat(160);
        assertEquals("公式 token 数不能超过 300 个", assertThrows(BizException.class,
                () -> ReconFormulaParser.compile(tooManyTokens, SETTLE, false)).getMessage());

        String tooDeep = "(".repeat(20) + "COLLECT" + ")".repeat(20);
        assertEquals("公式嵌套层级不能超过 16 层", assertThrows(BizException.class,
                () -> ReconFormulaParser.compile(tooDeep, SETTLE, false)).getMessage());
    }

    @Test
    void rejectsBlankExpression() {
        assertEquals("请输入公式表达式", assertThrows(BizException.class,
                () -> ReconFormulaParser.compile("  ", SHARE, true)).getMessage());
        assertThrows(BizException.class, () -> ReconFormulaParser.compile(null, SHARE, true));
    }

    /** 恶意样本：分号、赋值、方法调用、方括号、@ # $ 一律拒绝（README §8 R4） */
    @Test
    void rejectsMaliciousSamples() {
        String[] samples = {
                "COLLECT; DROP TABLE sys_recon_formula",
                "System.exit(0)",
                "COLLECT + Runtime.getRuntime()",
                "COLLECT = 0",
                "COLLECT[0]",
                "@COLLECT",
                "#COLLECT",
                "$COLLECT",
                "COLLECT ? 1 : 2",
                "COLLECT -- 注释"
        };
        for (String sample : samples) {
            assertThrows(BizException.class,
                    () -> ReconFormulaParser.compile(sample, SHARE, false), sample);
        }
    }

    /* ---------------- 求值：手算一致 ---------------- */

    @Test
    void seededSettleFormulaMatchesManualCalculation() {
        // V65 种子表达式：到付 + 代收款 − 落货分成 − 到站三项 − 派送两项 − 外转两项
        String seed = "COLLECT + COD - LANDING_SHARE - ARRIVE_TRANSPORT - ARRIVE_UNLOAD "
                + "- ARRIVE_OTHER - DISPATCH - DISPATCH_OTHER - TRANSFER - TRANSFER_DELIVERY";
        ReconFormulaParser.Compiled compiled = ReconFormulaParser.compile(seed, SETTLE, false);
        assertEquals(10, compiled.variables().size());

        BigDecimal net = compiled.eval(ctx(
                "COLLECT", "1000", "COD", "50", "LANDING_SHARE", "100",
                "ARRIVE_TRANSPORT", "20", "ARRIVE_UNLOAD", "10", "ARRIVE_OTHER", "5",
                "DISPATCH", "15", "DISPATCH_OTHER", "3", "TRANSFER", "7", "TRANSFER_DELIVERY", "2"));
        // 1000 + 50 - 100 - 20 - 10 - 5 - 15 - 3 - 7 - 2 = 888
        assertEquals(new BigDecimal("888"), net);
    }

    @Test
    void q18BaseExampleMatchesManualCalculation() {
        String expression = "ROUND((PREPAID + COLLECT + MONTHLY + RETURN_FEE - REBATE) * RATIO / 100, 2)";
        ReconFormulaParser.Compiled compiled = ReconFormulaParser.compile(expression, SHARE, true);
        assertEquals(6, compiled.variables().size());

        BigDecimal share = compiled.eval(ctx(
                "PREPAID", "100", "COLLECT", "200", "MONTHLY", "300",
                "RETURN_FEE", "50", "REBATE", "10", "RATIO", "3.5"));
        // 基数 640 × 3.5% = 22.40
        assertEquals(new BigDecimal("22.40"), share);
    }

    @Test
    void defaultCollectRatioExampleRoundsHalfUp() {
        BigDecimal share = ReconFormulaParser
                .compile("ROUND(COLLECT * RATIO / 100, 2)", SHARE, true)
                .eval(ctx("COLLECT", "1333.33", "RATIO", "4"));
        // 1333.33 × 4% = 53.3332 → 53.33
        assertEquals(new BigDecimal("53.33"), share);
    }

    @Test
    void divisionKeepsTenDecimalsBeforeFinalRound() {
        BigDecimal value = ReconFormulaParser
                .compile("COLLECT / 3", SHARE, false)
                .eval(ctx("COLLECT", "1", "RATIO", "1"));
        assertEquals(0, new BigDecimal("0.3333333333").compareTo(value));
    }

    @Test
    void supportsFunctionsUnaryAndFullWidthOperators() {
        BigDecimal value = ReconFormulaParser.compile(
                        "MAX(ABS(-COLLECT), COD) × 2 ÷ 4 + MIN(COLLECT, 10) - ROUND(1.005, 2)",
                        SHARE, false)
                .eval(ctx("COLLECT", "20", "COD", "5", "RATIO", "1"));
        // MAX(20,5)=20 → 20×2÷4=10；MIN(20,10)=10；ROUND(1.005,2)=1.01（HALF_UP）
        assertEquals(0, new BigDecimal("18.99").compareTo(value));
    }

    @Test
    void unaryMinusAndNestedParentheses() {
        BigDecimal value = ReconFormulaParser
                .compile("ROUND(-(COLLECT - (COD + 3)) * RATIO / 100, 2)", SHARE, true)
                .eval(ctx("COLLECT", "50", "COD", "30", "RATIO", "10"));
        // -(50 - 33) = -17；×10% = -1.70
        assertEquals(new BigDecimal("-1.70"), value);
    }
}
