package cn.com.css.biz.rule;

import cn.com.css.biz.dto.RuleEvalResult;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 规则表达式沙箱：白名单运算符与函数，指标变量按「指标编码@文档」注入。
 * 表达式编译结果缓存，保存前强制编译与试算，避免运行期语法错误。
 */
@Component
public class RuleExpressionEngine {

    private static final int MAX_CACHE = 500;
    private static final Pattern DATE_PATTERN =
            Pattern.compile("(\\d{4})\\s*[-/.年]\\s*(\\d{1,2})\\s*[-/.月]\\s*(\\d{1,2})");

    private final Map<String, Node> cache = new ConcurrentHashMap<>();

    /**
     * 编译并试算表达式：结果为真通过、为假不通过、变量缺失依据不足。
     */
    public RuleEvalResult evaluate(String expression, Map<String, Object> variables) {
        Node node = compile(expression);
        EvalContext context = new EvalContext(variables);
        try {
            Object value = node.eval(context);
            if (!(value instanceof Boolean passed)) {
                throw new ExpressionException("判定表达式须返回布尔结果，当前为：" + text(value));
            }
            return passed
                    ? RuleEvalResult.pass("判定通过：表达式结果为真")
                    : RuleEvalResult.fail("判定不通过：表达式结果为假");
        } catch (MissingValueException e) {
            return RuleEvalResult.insufficient(List.of(e.getVariable()),
                    "依据不足：缺少指标值 " + e.getVariable());
        } catch (ExpressionException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ExpressionException("表达式求值失败：" + e.getMessage());
        }
    }

    /**
     * 预编译：语法错误时抛出 ExpressionException，供保存前校验调用。
     */
    public Node compile(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new ExpressionException("判定表达式不能为空");
        }
        String key = expression.trim();
        Node cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        Node node = new Parser(new Lexer(key).scan()).parse();
        if (cache.size() > MAX_CACHE) {
            cache.clear();
        }
        cache.put(key, node);
        return node;
    }

    // ============================================================
    // 词法
    // ============================================================
    private enum TokenType { NUMBER, STRING, IDENT, OP, LPAREN, RPAREN, COMMA, EOF }

    private record Token(TokenType type, String text, int pos) {
    }

    private static final class Lexer {

        private final String source;
        private int index;

        Lexer(String source) {
            this.source = source;
        }

        List<Token> scan() {
            List<Token> tokens = new ArrayList<>();
            while (index < source.length()) {
                char ch = source.charAt(index);
                if (Character.isWhitespace(ch)) {
                    index++;
                    continue;
                }
                if (Character.isDigit(ch) || (ch == '.' && index + 1 < source.length()
                        && Character.isDigit(source.charAt(index + 1)))) {
                    tokens.add(number());
                    continue;
                }
                if (ch == '\'' || ch == '"') {
                    tokens.add(string(ch));
                    continue;
                }
                if (Character.isLetter(ch) || ch == '_') {
                    tokens.add(identifier());
                    continue;
                }
                tokens.add(operator(ch));
            }
            tokens.add(new Token(TokenType.EOF, "", index));
            return tokens;
        }

        private Token number() {
            int start = index;
            while (index < source.length() && (Character.isDigit(source.charAt(index)) || source.charAt(index) == '.')) {
                index++;
            }
            return new Token(TokenType.NUMBER, source.substring(start, index), start);
        }

        private Token string(char quote) {
            int start = index;
            index++;
            StringBuilder builder = new StringBuilder();
            while (index < source.length()) {
                char ch = source.charAt(index);
                if (ch == '\\' && index + 1 < source.length()) {
                    index++;
                    builder.append(source.charAt(index));
                    index++;
                    continue;
                }
                if (ch == quote) {
                    index++;
                    return new Token(TokenType.STRING, builder.toString(), start);
                }
                builder.append(ch);
                index++;
            }
            throw new ExpressionException("第 " + (start + 1) + " 个字符起的字符串未闭合");
        }

        private Token identifier() {
            int start = index;
            while (index < source.length()) {
                char ch = source.charAt(index);
                if (Character.isLetterOrDigit(ch) || ch == '_' || ch == '@' || ch == '.' || ch == '-') {
                    index++;
                } else {
                    break;
                }
            }
            String text = source.substring(start, index);
            String upper = text.toUpperCase(Locale.ROOT);
            if ("AND".equals(upper) || "OR".equals(upper) || "NOT".equals(upper)) {
                return new Token(TokenType.OP, upper, start);
            }
            if ("TRUE".equals(upper) || "FALSE".equals(upper)) {
                return new Token(TokenType.IDENT, upper, start);
            }
            return new Token(TokenType.IDENT, text, start);
        }

        private Token operator(char ch) {
            int start = index;
            char next = index + 1 < source.length() ? source.charAt(index + 1) : '\0';
            String two = String.valueOf(ch) + next;
            if ("==".equals(two) || "!=".equals(two) || ">=".equals(two) || "<=".equals(two)
                    || "&&".equals(two) || "||".equals(two) || "<>".equals(two)) {
                index += 2;
                return new Token(TokenType.OP, "||".equals(two) ? "OR" : "&&".equals(two) ? "AND" : two, start);
            }
            index++;
            return switch (ch) {
                case '(' -> new Token(TokenType.LPAREN, "(", start);
                case ')' -> new Token(TokenType.RPAREN, ")", start);
                case ',' -> new Token(TokenType.COMMA, ",", start);
                case '+', '-', '*', '/', '%', '>', '<', '=', '!' -> new Token(TokenType.OP, String.valueOf(ch), start);
                default -> throw new ExpressionException("第 " + (start + 1) + " 个字符「" + ch + "」不在白名单内");
            };
        }
    }

    // ============================================================
    // 语法
    // ============================================================
    private static final class Parser {

        private final List<Token> tokens;
        private int position;

        Parser(List<Token> tokens) {
            this.tokens = tokens;
        }

        Node parse() {
            Node node = or();
            expect(TokenType.EOF, "表达式末尾存在无法识别的内容");
            return node;
        }

        private Node or() {
            Node left = and();
            while (matchOp("OR")) {
                Node right = and();
                Node l = left;
                left = ctx -> truth(l.eval(ctx)) || truth(right.eval(ctx));
            }
            return left;
        }

        private Node and() {
            Node left = not();
            while (matchOp("AND")) {
                Node right = not();
                Node l = left;
                left = ctx -> truth(l.eval(ctx)) && truth(right.eval(ctx));
            }
            return left;
        }

        private Node not() {
            if (matchOp("NOT") || matchOp("!")) {
                Node inner = not();
                return ctx -> !truth(inner.eval(ctx));
            }
            return comparison();
        }

        private Node comparison() {
            Node left = additive();
            Token token = peek();
            if (token.type() == TokenType.OP && isComparison(token.text())) {
                position++;
                Node right = additive();
                String op = token.text();
                return ctx -> compare(op, left.eval(ctx), right.eval(ctx));
            }
            return left;
        }

        private Node additive() {
            Node left = multiplicative();
            while (peek().type() == TokenType.OP
                    && ("+".equals(peek().text()) || "-".equals(peek().text()))) {
                String op = tokens.get(position++).text();
                Node right = multiplicative();
                Node l = left;
                left = ctx -> arithmetic(op, l.eval(ctx), right.eval(ctx));
            }
            return left;
        }

        private Node multiplicative() {
            Node left = unary();
            while (peek().type() == TokenType.OP
                    && ("*".equals(peek().text()) || "/".equals(peek().text()) || "%".equals(peek().text()))) {
                String op = tokens.get(position++).text();
                Node right = unary();
                Node l = left;
                left = ctx -> arithmetic(op, l.eval(ctx), right.eval(ctx));
            }
            return left;
        }

        private Node unary() {
            if (matchOp("-")) {
                Node inner = unary();
                return ctx -> number(inner.eval(ctx)).negate();
            }
            if (matchOp("+")) {
                return unary();
            }
            return primary();
        }

        private Node primary() {
            Token token = peek();
            switch (token.type()) {
                case NUMBER -> {
                    position++;
                    BigDecimal value = new BigDecimal(token.text());
                    return ctx -> value;
                }
                case STRING -> {
                    position++;
                    String value = token.text();
                    return ctx -> value;
                }
                case IDENT -> {
                    position++;
                    if ("TRUE".equals(token.text())) {
                        return ctx -> Boolean.TRUE;
                    }
                    if ("FALSE".equals(token.text())) {
                        return ctx -> Boolean.FALSE;
                    }
                    if (peek().type() == TokenType.LPAREN) {
                        position++;
                        List<Node> args = new ArrayList<>();
                        if (peek().type() != TokenType.RPAREN) {
                            args.add(or());
                            while (peek().type() == TokenType.COMMA) {
                                position++;
                                args.add(or());
                            }
                        }
                        expect(TokenType.RPAREN, "函数 " + token.text() + " 缺少右括号");
                        return function(token.text(), args);
                    }
                    String name = token.text();
                    return ctx -> ctx.variable(name);
                }
                case LPAREN -> {
                    position++;
                    Node inner = or();
                    expect(TokenType.RPAREN, "缺少右括号");
                    return inner;
                }
                default -> throw new ExpressionException("第 " + (token.pos() + 1) + " 个字符附近语法错误");
            }
        }

        private Node function(String name, List<Node> args) {
            String upper = name.toUpperCase(Locale.ROOT);
            int count = args.size();
            return switch (upper) {
                case "ABS" -> {
                    require(name, count, 1);
                    Node a = args.get(0);
                    yield ctx -> number(a.eval(ctx)).abs();
                }
                case "ROUND" -> {
                    requireRange(name, count, 1, 2);
                    Node a = args.get(0);
                    Node scale = count == 2 ? args.get(1) : null;
                    yield ctx -> {
                        int s = scale == null ? 0 : number(scale.eval(ctx)).intValue();
                        return number(a.eval(ctx)).setScale(s, RoundingMode.HALF_UP);
                    };
                }
                case "MIN", "MAX" -> {
                    if (count == 0) {
                        throw new ExpressionException("函数 " + name + " 至少需要一个参数");
                    }
                    boolean min = "MIN".equals(upper);
                    yield ctx -> {
                        BigDecimal result = null;
                        for (Node arg : args) {
                            BigDecimal value = number(arg.eval(ctx));
                            if (result == null || (min ? value.compareTo(result) < 0 : value.compareTo(result) > 0)) {
                                result = value;
                            }
                        }
                        return result;
                    };
                }
                case "LEN" -> {
                    require(name, count, 1);
                    Node a = args.get(0);
                    yield ctx -> BigDecimal.valueOf(text(a.eval(ctx)).length());
                }
                case "TRIM" -> {
                    require(name, count, 1);
                    Node a = args.get(0);
                    yield ctx -> text(a.eval(ctx)).trim();
                }
                case "NUM" -> {
                    require(name, count, 1);
                    Node a = args.get(0);
                    yield ctx -> number(a.eval(ctx));
                }
                case "TEXT" -> {
                    require(name, count, 1);
                    Node a = args.get(0);
                    yield ctx -> text(a.eval(ctx));
                }
                case "CONTAINS" -> {
                    require(name, count, 2);
                    Node a = args.get(0);
                    Node b = args.get(1);
                    yield ctx -> text(a.eval(ctx)).contains(text(b.eval(ctx)));
                }
                case "STARTS_WITH" -> {
                    require(name, count, 2);
                    Node a = args.get(0);
                    Node b = args.get(1);
                    yield ctx -> text(a.eval(ctx)).startsWith(text(b.eval(ctx)));
                }
                case "IS_EMPTY" -> {
                    require(name, count, 1);
                    Node a = args.get(0);
                    yield ctx -> text(a.eval(ctx)).isBlank();
                }
                case "EQ", "NE" -> {
                    require(name, count, 2);
                    Node a = args.get(0);
                    Node b = args.get(1);
                    boolean equals = "EQ".equals(upper);
                    yield ctx -> {
                        boolean same = looseEquals(a.eval(ctx), b.eval(ctx));
                        return equals == same;
                    };
                }
                case "SIMILAR" -> {
                    requireRange(name, count, 2, 3);
                    Node a = args.get(0);
                    Node b = args.get(1);
                    Node tolerance = count == 3 ? args.get(2) : null;
                    yield ctx -> {
                        Object left = a.eval(ctx);
                        Object right = b.eval(ctx);
                        BigDecimal ln = numberOrNull(left);
                        BigDecimal rn = numberOrNull(right);
                        if (ln == null || rn == null) {
                            return text(left).trim().equals(text(right).trim());
                        }
                        BigDecimal tol = tolerance == null ? BigDecimal.ZERO : number(tolerance.eval(ctx));
                        return ln.subtract(rn).abs().compareTo(tol) <= 0;
                    };
                }
                case "TEXT_SIMILAR" -> {
                    require(name, count, 3);
                    Node a = args.get(0);
                    Node b = args.get(1);
                    Node thresholdNode = args.get(2);
                    yield ctx -> {
                        String left = normalizeText(text(a.eval(ctx)));
                        String right = normalizeText(text(b.eval(ctx)));
                        BigDecimal thresholdValue = number(thresholdNode.eval(ctx));
                        double threshold = thresholdValue.doubleValue();
                        if (threshold < 0 || threshold > 1) {
                            throw new ExpressionException("文本相似度阈值须在 0~1 之间");
                        }
                        if (left.isEmpty() || right.isEmpty()) {
                            return false;
                        }
                        return textSimilarity(left, right) + 1e-9 >= threshold;
                    };
                }
                case "AMOUNT_EQ" -> {
                    require(name, count, 2);
                    Node a = args.get(0);
                    Node b = args.get(1);
                    yield ctx -> amountEquals(a.eval(ctx), b.eval(ctx));
                }
                case "DATE_BEFORE", "DATE_AFTER" -> {
                    require(name, count, 2);
                    Node a = args.get(0);
                    Node b = args.get(1);
                    boolean before = "DATE_BEFORE".equals(upper);
                    yield ctx -> {
                        LocalDate left = date(a.eval(ctx));
                        LocalDate right = date(b.eval(ctx));
                        return before ? left.isBefore(right) : left.isAfter(right);
                    };
                }
                default -> throw new ExpressionException("函数「" + name + "」不在白名单内");
            };
        }

        private void require(String name, int count, int expected) {
            if (count != expected) {
                throw new ExpressionException("函数 " + name + " 需要 " + expected + " 个参数");
            }
        }

        private void requireRange(String name, int count, int min, int max) {
            if (count < min || count > max) {
                throw new ExpressionException("函数 " + name + " 需要 " + min + "~" + max + " 个参数");
            }
        }

        private boolean isComparison(String text) {
            return switch (text) {
                case "==", "=", "!=", "<>", ">", ">=", "<", "<=" -> true;
                default -> false;
            };
        }

        private Token peek() {
            return tokens.get(position);
        }

        private boolean matchOp(String text) {
            Token token = peek();
            if (token.type() == TokenType.OP && token.text().equals(text)) {
                position++;
                return true;
            }
            return false;
        }

        private void expect(TokenType type, String message) {
            if (peek().type() != type) {
                throw new ExpressionException(message);
            }
            position++;
        }
    }

    // ============================================================
    // 求值
    // ============================================================
    public interface Node {
        Object eval(EvalContext context);
    }

    public static final class EvalContext {

        private final Map<String, Object> variables = new HashMap<>();

        public EvalContext(Map<String, Object> source) {
            if (source != null) {
                source.forEach((key, value) -> {
                    if (key != null) {
                        variables.put(key.trim().toLowerCase(Locale.ROOT), value);
                    }
                });
            }
        }

        Object variable(String name) {
            String key = name.toLowerCase(Locale.ROOT);
            if (!variables.containsKey(key)) {
                throw new MissingValueException(name);
            }
            Object value = variables.get(key);
            if (value == null || (value instanceof String s && s.isBlank())) {
                throw new MissingValueException(name);
            }
            return value;
        }
    }

    static final class MissingValueException extends RuntimeException {

        private final String variable;

        MissingValueException(String variable) {
            super(variable);
            this.variable = variable;
        }

        String getVariable() {
            return variable;
        }
    }

    // ============================================================
    // 值运算
    // ============================================================
    private static boolean truth(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof BigDecimal n) {
            return n.compareTo(BigDecimal.ZERO) != 0;
        }
        if (value instanceof String s) {
            if ("true".equalsIgnoreCase(s)) {
                return true;
            }
            if ("false".equalsIgnoreCase(s)) {
                return false;
            }
            throw new ExpressionException("无法将文本「" + s + "」作为布尔条件");
        }
        throw new ExpressionException("无法将结果作为布尔条件");
    }

    private static Object compare(String op, Object left, Object right) {
        BigDecimal ln = numberOrNull(left);
        BigDecimal rn = numberOrNull(right);
        int cmp;
        if (ln != null && rn != null) {
            cmp = ln.compareTo(rn);
        } else {
            cmp = text(left).trim().compareTo(text(right).trim());
        }
        return switch (op) {
            case "==", "=" -> cmp == 0;
            case "!=", "<>" -> cmp != 0;
            case ">" -> cmp > 0;
            case ">=" -> cmp >= 0;
            case "<" -> cmp < 0;
            case "<=" -> cmp <= 0;
            default -> throw new ExpressionException("不支持的比较运算符：" + op);
        };
    }

    private static boolean looseEquals(Object left, Object right) {
        BigDecimal ln = numberOrNull(left);
        BigDecimal rn = numberOrNull(right);
        if (ln != null && rn != null) {
            return ln.compareTo(rn) == 0;
        }
        return text(left).trim().equals(text(right).trim());
    }

    private static Object arithmetic(String op, Object left, Object right) {
        if ("+".equals(op) && (left instanceof String || right instanceof String)) {
            return text(left) + text(right);
        }
        BigDecimal a = number(left);
        BigDecimal b = number(right);
        return switch (op) {
            case "+" -> a.add(b);
            case "-" -> a.subtract(b);
            case "*" -> a.multiply(b);
            case "/" -> {
                if (b.compareTo(BigDecimal.ZERO) == 0) {
                    throw new ExpressionException("除数不能为 0");
                }
                yield a.divide(b, 6, RoundingMode.HALF_UP);
            }
            case "%" -> {
                if (b.compareTo(BigDecimal.ZERO) == 0) {
                    throw new ExpressionException("取模除数不能为 0");
                }
                yield a.remainder(b);
            }
            default -> throw new ExpressionException("不支持的算术运算符：" + op);
        };
    }

    public static BigDecimal number(Object value) {
        BigDecimal parsed = numberOrNull(value);
        if (parsed == null) {
            throw new ExpressionException("「" + text(value) + "」不是有效数值");
        }
        return parsed;
    }

    private static BigDecimal numberOrNull(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal n) {
            return n;
        }
        if (value instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        String raw = String.valueOf(value).trim().replace(",", "").replace("，", "");
        if (raw.endsWith("万元")) {
            raw = raw.substring(0, raw.length() - 2).trim();
        }
        if (raw.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(raw);
        } catch (NumberFormatException e) {
            return firstAmount(value);
        }
    }

    private static final Pattern AMOUNT_PATTERN = Pattern.compile("[-+]?\\d[\\d,]*(?:\\.\\d+)?");

    /** 从“总投资 45,300.00 万元”等含单位/说明的文本中提取金额，并统一换算为万元。 */
    private static BigDecimal amountInWan(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        String raw = String.valueOf(value).trim();
        Matcher matcher = AMOUNT_PATTERN.matcher(raw);
        if (!matcher.find()) {
            return null;
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(matcher.group().replace(",", "").replace("，", ""));
        } catch (NumberFormatException e) {
            return null;
        }
        if (raw.contains("亿元")) {
            return amount.multiply(BigDecimal.valueOf(10_000));
        }
        if (raw.contains("元") && !raw.contains("万元")) {
            return amount.divide(BigDecimal.valueOf(10_000), 6, RoundingMode.HALF_UP);
        }
        return amount;
    }

    private static boolean amountEquals(Object left, Object right) {
        BigDecimal a = amountInWan(left);
        BigDecimal b = amountInWan(right);
        if (a == null || b == null) {
            return false;
        }
        if (a.compareTo(b) == 0) {
            return true;
        }
        BigDecimal roundedA = a.setScale(0, RoundingMode.DOWN);
        BigDecimal roundedB = b.setScale(0, RoundingMode.DOWN);
        return roundedA.compareTo(roundedB) == 0;
    }

    private static BigDecimal firstAmount(Object value) {
        return amountInWan(value);
    }

    private static String normalizeText(String value) {
        if (value == null) {
            return "";
        }
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC);
        return normalized.replaceAll("[\\s\\p{Cf}]+", "")
                .replaceAll("[《》\"'“”‘’()（）\\[\\]【】]", "")
                .toLowerCase(Locale.ROOT);
    }

    /** 基于编辑距离的相似度，返回 0~1；短文本也按字符差异稳定计算。 */
    private static double textSimilarity(String left, String right) {
        int maxLength = Math.max(left.length(), right.length());
        if (maxLength == 0) {
            return 1.0;
        }
        return 1.0 - (double) levenshtein(left, right) / maxLength;
    }

    private static int levenshtein(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }

    public static String text(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal n) {
            BigDecimal stripped = n.stripTrailingZeros();
            return stripped.scale() < 0 ? stripped.setScale(0, RoundingMode.UNNECESSARY).toPlainString()
                    : stripped.toPlainString();
        }
        return String.valueOf(value);
    }

    private static LocalDate date(Object value) {
        Matcher matcher = DATE_PATTERN.matcher(text(value));
        if (!matcher.find()) {
            throw new ExpressionException("「" + text(value) + "」不是有效日期");
        }
        return LocalDate.of(Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)));
    }
}
