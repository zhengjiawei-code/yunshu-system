package com.yunshu.modules.finance.recon.formula;

import com.yunshu.common.exception.BizException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 对账公式解析器：递归下降 + 白名单求值，不引入任何表达式库（避免 SpEL/Aviator 的 RCE 面）。
 * <p>
 * 语法（EBNF）：
 * <pre>
 * expr    := term { ('+' | '-') term }
 * term    := unary { ('*' | '/') unary }
 * unary   := ('-' | '+')? primary
 * primary := NUMBER | VARIABLE | FUNC '(' expr [',' expr] ')' | '(' expr ')'
 * FUNC    := 'ROUND' | 'MAX' | 'MIN' | 'ABS'
 * </pre>
 * 禁止：字符串、赋值、比较、逻辑运算、分号、注释、方法调用、[]、{}、@、#、$。
 * 全程 BigDecimal；除法 scale=10 HALF_UP；落点由表达式里的 ROUND(x,2) 控制。
 */
public final class ReconFormulaParser {

    /** 表达式最大长度 */
    public static final int MAX_LENGTH = 1000;
    /** token 数上限（防超长表达式拖慢解析） */
    public static final int MAX_TOKENS = 300;
    /** 括号/函数嵌套上限（防栈溢出） */
    public static final int MAX_DEPTH = 16;
    /** ROUND 精度上限 */
    private static final int MAX_SCALE = 6;
    /** 除法中间精度 */
    private static final int DIV_SCALE = 10;

    private static final Set<String> FUNCTIONS = Set.of("ROUND", "MAX", "MIN", "ABS");

    private final String text;
    private final int formulaType;
    private final Set<String> variables = new LinkedHashSet<>();
    private int pos;
    private int tokenCount;
    private int depth;

    private ReconFormulaParser(String text, int formulaType) {
        this.text = normalize(text);
        this.formulaType = formulaType;
    }

    /**
     * 编译并全量校验表达式。
     *
     * @param expression  表达式原文
     * @param formulaType 1=结算公式 2=落货分成公式
     * @param requireRatio 落货分成公式是否必须出现 RATIO（按比例结算时为 true）
     */
    public static Compiled compile(String expression, int formulaType, boolean requireRatio) {
        if (expression == null || expression.isBlank()) {
            throw new BizException(400, "请输入公式表达式");
        }
        if (expression.length() > MAX_LENGTH) {
            throw new BizException(400, "公式长度不能超过 " + MAX_LENGTH + " 个字符");
        }
        ReconFormulaParser parser = new ReconFormulaParser(expression, formulaType);
        Node root = parser.parseAll();
        if (parser.variables.isEmpty()) {
            throw new BizException(400, "公式至少引用一个费用变量");
        }
        if (requireRatio && !parser.variables.contains(ReconFormulaVariables.RATIO)) {
            throw new BizException(400, "按比例结算的落货分成公式必须引用结算比例 RATIO");
        }
        return new Compiled(expression.trim(), formulaType, List.copyOf(parser.variables), root);
    }

    /** 编译结果：变量清单 + 可反复求值的 AST */
    public record Compiled(String expression, int formulaType, List<String> variables, Node root) {

        /** 求值；上下文缺失的变量按 0 处理（试算场景允许只填部分变量） */
        public BigDecimal eval(Map<String, BigDecimal> context) {
            return root.eval(context == null ? Map.of() : context);
        }

        /** 逐项回填后的变量实际取值，供前端试算明细展示 */
        public List<ReconFormulaVariables.Variable> variableDefs() {
            List<ReconFormulaVariables.Variable> list = new ArrayList<>();
            for (String token : variables) {
                ReconFormulaVariables.Variable variable = ReconFormulaVariables.find(token);
                if (variable != null) {
                    list.add(variable);
                }
            }
            return list;
        }
    }

    /* ---------------- AST ---------------- */

    /** 表达式节点；仅本类可见，外部只用 Compiled.eval */
    public sealed interface Node permits Num, Var, Neg, Bin, Func {
        BigDecimal eval(Map<String, BigDecimal> context);
    }

    public record Num(BigDecimal value) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> context) {
            return value;
        }
    }

    public record Var(String token) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> context) {
            BigDecimal value = context.get(token);
            return value == null ? BigDecimal.ZERO : value;
        }
    }

    public record Neg(Node inner) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> context) {
            return inner.eval(context).negate();
        }
    }

    public record Bin(char op, Node left, Node right) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> context) {
            BigDecimal l = left.eval(context);
            BigDecimal r = right.eval(context);
            return switch (op) {
                case '+' -> l.add(r);
                case '-' -> l.subtract(r);
                case '*' -> l.multiply(r);
                case '/' -> {
                    if (r.signum() == 0) {
                        throw new BizException(400, "公式除数不能为 0");
                    }
                    yield l.divide(r, DIV_SCALE, RoundingMode.HALF_UP);
                }
                default -> throw new BizException(400, "不支持的运算符：" + op);
            };
        }
    }

    public record Func(String name, List<Node> args) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> context) {
            return switch (name) {
                case "ABS" -> args.get(0).eval(context).abs();
                case "MAX" -> args.get(0).eval(context).max(args.get(1).eval(context));
                case "MIN" -> args.get(0).eval(context).min(args.get(1).eval(context));
                case "ROUND" -> round(args.get(0).eval(context), args.get(1).eval(context));
                default -> throw new BizException(400, "不支持的函数：" + name);
            };
        }

        private static BigDecimal round(BigDecimal value, BigDecimal scale) {
            int digits;
            try {
                digits = scale.stripTrailingZeros().intValueExact();
            } catch (ArithmeticException ex) {
                throw new BizException(400, "ROUND 精度必须是 0-" + MAX_SCALE + " 的整数");
            }
            if (digits < 0 || digits > MAX_SCALE) {
                throw new BizException(400, "ROUND 精度必须是 0-" + MAX_SCALE + " 的整数");
            }
            return value.setScale(digits, RoundingMode.HALF_UP);
        }
    }

    /* ---------------- 递归下降 ---------------- */

    private Node parseAll() {
        Node node = parseExpr();
        skipSpace();
        if (pos < text.length()) {
            throw syntaxError();
        }
        return node;
    }

    private Node parseExpr() {
        Node node = parseTerm();
        while (true) {
            skipSpace();
            char c = peek();
            if (c == '+' || c == '-') {
                pos++;
                token();
                node = new Bin(c, node, parseTerm());
            } else {
                return node;
            }
        }
    }

    private Node parseTerm() {
        Node node = parseUnary();
        while (true) {
            skipSpace();
            char c = peek();
            if (c == '*' || c == '/') {
                pos++;
                token();
                Node right = parseUnary();
                if (c == '/' && right instanceof Num num && num.value().signum() == 0) {
                    throw new BizException(400, "公式存在除零风险");
                }
                node = new Bin(c, node, right);
            } else {
                return node;
            }
        }
    }

    private Node parseUnary() {
        skipSpace();
        char c = peek();
        if (c == '-' || c == '+') {
            pos++;
            token();
            Node inner = parseUnary();
            return c == '-' ? new Neg(inner) : inner;
        }
        return parsePrimary();
    }

    private Node parsePrimary() {
        skipSpace();
        if (pos >= text.length()) {
            throw syntaxError();
        }
        char c = text.charAt(pos);
        if (c == '(') {
            pos++;
            token();
            enter();
            Node node = parseExpr();
            skipSpace();
            if (peek() != ')') {
                throw syntaxError();
            }
            pos++;
            token();
            leave();
            return node;
        }
        if (Character.isDigit(c)) {
            return parseNumber();
        }
        if (Character.isLetter(c) || c == '_') {
            String name = parseIdentifier();
            skipSpace();
            if (peek() == '(') {
                return parseFunction(name);
            }
            return parseVariable(name);
        }
        throw syntaxError();
    }

    private Node parseNumber() {
        int start = pos;
        while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
            pos++;
        }
        if (pos < text.length() && text.charAt(pos) == '.') {
            pos++;
            int fractionStart = pos;
            while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
                pos++;
            }
            if (fractionStart == pos) {
                throw syntaxError();
            }
        }
        token();
        return new Num(new BigDecimal(text.substring(start, pos)));
    }

    private String parseIdentifier() {
        int start = pos;
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if (Character.isLetterOrDigit(c) || c == '_') {
                pos++;
            } else {
                break;
            }
        }
        return text.substring(start, pos).toUpperCase(Locale.ROOT);
    }

    private Node parseVariable(String name) {
        token();
        ReconFormulaVariables.require(name, formulaType);
        variables.add(name);
        return new Var(name);
    }

    private Node parseFunction(String name) {
        if (!FUNCTIONS.contains(name)) {
            throw new BizException(400, "不支持的函数：" + name);
        }
        pos++;
        token();
        enter();
        List<Node> args = new ArrayList<>();
        args.add(parseExpr());
        skipSpace();
        while (peek() == ',') {
            pos++;
            token();
            args.add(parseExpr());
            skipSpace();
        }
        if (peek() != ')') {
            throw syntaxError();
        }
        pos++;
        token();
        leave();
        int expected = "ABS".equals(name) ? 1 : 2;
        if (args.size() != expected) {
            throw new BizException(400, "函数 " + name + " 需要 " + expected + " 个参数，当前 " + args.size() + " 个");
        }
        return new Func(name, args);
    }

    private void enter() {
        depth++;
        if (depth > MAX_DEPTH) {
            throw new BizException(400, "公式嵌套层级不能超过 " + MAX_DEPTH + " 层");
        }
    }

    private void leave() {
        depth--;
    }

    private void token() {
        tokenCount++;
        if (tokenCount > MAX_TOKENS) {
            throw new BizException(400, "公式 token 数不能超过 " + MAX_TOKENS + " 个");
        }
    }

    private char peek() {
        return pos < text.length() ? text.charAt(pos) : '\0';
    }

    private void skipSpace() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }

    private BizException syntaxError() {
        int at = Math.min(pos + 1, text.length());
        String snippet = text.substring(Math.min(pos, text.length()),
                Math.min(pos + 10, text.length()));
        return new BizException(400, "公式语法错误：第 " + at + " 个字符附近 "
                + (snippet.isBlank() ? "（公式末尾）" : snippet));
    }

    /** 全角符号归一，用户从 Excel 粘贴的公式也能直接保存 */
    private static String normalize(String text) {
        return text.replace('×', '*')
                .replace('÷', '/')
                .replace('（', '(')
                .replace('）', ')')
                .replace('，', ',')
                .replace('＋', '+')
                .replace('－', '-')
                .replace('　', ' ');
    }
}
