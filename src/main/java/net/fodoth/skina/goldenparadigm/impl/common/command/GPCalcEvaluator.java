package net.fodoth.skina.goldenparadigm.impl.common.command;

import java.util.ArrayList;
import java.util.List;

/** 纯手写词法分析与递归下降求值器，用于 {@code /gpcalc} 指令。 */
public final class GPCalcEvaluator {

    /** 表达式最大长度。 */
    public static final int MAX_LENGTH = 256;

    /** 错误信息本地化键前缀。 */
    public static final String ERROR_KEY_PREFIX = "goldenparadigm.gpcalc.error";

    private GPCalcEvaluator() {
    }

    /** 带 1 起始位置信息的求值错误，消息通过翻译键本地化。 */
    public static final class CalcException extends Exception {

        private final int position;
        private final String messageKey;
        private final Object[] args;

        public CalcException(int position, String messageKey, Object... args) {
            super(messageKey);
            this.position = position;
            this.messageKey = messageKey;
            this.args = args.clone();
        }

        public int position() {
            return position;
        }

        public String messageKey() {
            return messageKey;
        }

        public Object[] args() {
            return args.clone();
        }
    }

    private enum TokenType {
        NUMBER,
        IDENT,
        PLUS,
        MINUS,
        STAR,
        SLASH,
        CARET,
        LPAREN,
        RPAREN,
        COMMA,
        EOF
    }

    private record Token(TokenType type, String lexeme, double number, int position) {
    }

    /** 求值入口，结果始终为有限 double，否则抛出 {@link CalcException}。 */
    public static double evaluate(String expression) throws CalcException {
        if (expression.length() > MAX_LENGTH) {
            throw error(MAX_LENGTH + 1, "expression_too_long", MAX_LENGTH);
        }
        List<Token> tokens = tokenize(expression);
        Parser parser = new Parser(tokens);
        double value = parser.parseExpression();
        Token trailing = parser.peek();
        if (trailing.type() != TokenType.EOF) {
            if (trailing.type() == TokenType.RPAREN) {
                throw error(trailing.position(), "unmatched_rparen");
            }
            throw error(trailing.position(), "unexpected_token", trailing.lexeme());
        }
        checkFinite(value, expression.length() + 1);
        return value;
    }

    /** 把结果格式化为适合聊天栏显示的文本。 */
    public static String format(double value) {
        if (value == 0.0) {
            return "0";
        }
        if (value == Math.rint(value) && Math.abs(value) < 1.0e15) {
            return Long.toString((long) value);
        }
        return Double.toString(value);
    }

    private static CalcException error(int position, String name, Object... args) {
        return new CalcException(position, ERROR_KEY_PREFIX + "." + name, args);
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isIdentifierStart(char c) {
        return Character.isLetter(c) || c == '_';
    }

    private static boolean isIdentifierPart(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static boolean allDigits(String text) {
        if (text.isEmpty()) {
            return false;
        }
        for (int index = 0; index < text.length(); index++) {
            if (!isDigit(text.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    private static List<Token> tokenize(String input) throws CalcException {
        List<Token> tokens = new ArrayList<>();
        int length = input.length();
        int index = 0;
        while (index < length) {
            char current = input.charAt(index);
            if (Character.isWhitespace(current)) {
                index++;
                continue;
            }
            int position = index + 1;
            if (isDigit(current) || current == '.') {
                int start = index;
                while (index < length) {
                    char c = input.charAt(index);
                    if (isDigit(c) || c == '.' || c == ',') {
                        index++;
                    } else {
                        break;
                    }
                }
                String raw = input.substring(start, index);
                String normalized = normalizeNumber(raw, position);
                double number;
                try {
                    number = Double.parseDouble(normalized);
                } catch (NumberFormatException invalid) {
                    throw error(position, "invalid_number", raw);
                }
                if (!Double.isFinite(number)) {
                    throw error(position, "non_finite");
                }
                int probe = skipWhitespace(input, index);
                int wordStart = probe;
                while (probe < length && isIdentifierPart(input.charAt(probe))) {
                    probe++;
                }
                if (probe > wordStart) {
                    double multiplier = suffixMultiplier(input.substring(wordStart, probe));
                    if (multiplier > 0.0) {
                        number *= multiplier;
                        if (!Double.isFinite(number)) {
                            throw error(position, "non_finite");
                        }
                        index = probe;
                    }
                }
                tokens.add(new Token(TokenType.NUMBER, raw, number, position));
                continue;
            }
            if (isIdentifierStart(current)) {
                int start = index;
                while (index < length && isIdentifierPart(input.charAt(index))) {
                    index++;
                }
                String text = input.substring(start, index);
                tokens.add(new Token(TokenType.IDENT, text, 0.0, position));
                continue;
            }
            TokenType type = switch (current) {
                case '+' -> TokenType.PLUS;
                case '-' -> TokenType.MINUS;
                case '*' -> TokenType.STAR;
                case '/' -> TokenType.SLASH;
                case '^' -> TokenType.CARET;
                case '(', '（' -> TokenType.LPAREN;
                case ')', '）' -> TokenType.RPAREN;
                case ',' -> TokenType.COMMA;
                default -> throw error(position, "illegal_character", String.valueOf(current));
            };
            tokens.add(new Token(type, String.valueOf(current), 0.0, position));
            index++;
        }
        tokens.add(new Token(TokenType.EOF, "", 0.0, length + 1));
        return tokens;
    }

    /** 校验数字写法并去掉千位分隔逗号；返回可交给 Double.parseDouble 的文本。 */
    private static String normalizeNumber(String raw, int position) throws CalcException {
        int dot = raw.indexOf('.');
        if (dot != raw.lastIndexOf('.')) {
            throw error(position, "invalid_number", raw);
        }
        String integerPart = dot < 0 ? raw : raw.substring(0, dot);
        String fraction = dot < 0 ? "" : raw.substring(dot + 1);
        boolean valid;
        if (integerPart.isEmpty()) {
            valid = !fraction.isEmpty() && allDigits(fraction);
        } else if (integerPart.indexOf(',') >= 0) {
            if (fraction.indexOf(',') >= 0) {
                valid = false;
            } else {
                String[] groups = integerPart.split(",", -1);
                valid = allDigits(groups[0]) && groups[0].length() <= 3;
                for (int group = 1; valid && group < groups.length; group++) {
                    valid = groups[group].length() == 3 && allDigits(groups[group]);
                }
                if (valid && !fraction.isEmpty()) {
                    valid = allDigits(fraction);
                }
            }
        } else {
            valid = allDigits(integerPart)
                    && (fraction.isEmpty() || allDigits(fraction));
        }
        if (!valid) {
            throw error(position, "invalid_number", raw);
        }
        return raw.replace(",", "");
    }

    private static int skipWhitespace(String input, int index) {
        int probe = index;
        while (probe < input.length() && Character.isWhitespace(input.charAt(probe))) {
            probe++;
        }
        return probe;
    }

    /** 后缀阶梯与 {@link net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat} 一致。 */
    private static double suffixMultiplier(String word) {
        if (word.length() != 1) {
            return -1.0;
        }
        return switch (Character.toLowerCase(word.charAt(0))) {
            case 'k' -> 1.0e3;
            case 'm' -> 1.0e6;
            case 'g' -> 1.0e9;
            case 't' -> 1.0e12;
            case 'p' -> 1.0e15;
            case 'e' -> 1.0e18;
            case 'z' -> 1.0e21;
            case 'y' -> 1.0e24;
            default -> -1.0;
        };
    }

    private static void checkFinite(double value, int position) throws CalcException {
        if (!Double.isFinite(value)) {
            throw error(position, "non_finite");
        }
    }

    private static final class Parser {

        private final List<Token> tokens;
        private int index;

        Parser(List<Token> tokens) {
            this.tokens = tokens;
        }

        Token peek() {
            return tokens.get(index);
        }

        private boolean match(TokenType type) {
            if (peek().type() != type) {
                return false;
            }
            index++;
            return true;
        }

        double parseExpression() throws CalcException {
            double value = parseTerm();
            while (true) {
                Token operator;
                if (match(TokenType.PLUS)) {
                    operator = tokens.get(index - 1);
                    double right = parseTerm();
                    value = checked(value + right, operator.position());
                } else if (match(TokenType.MINUS)) {
                    operator = tokens.get(index - 1);
                    double right = parseTerm();
                    value = checked(value - right, operator.position());
                } else {
                    return value;
                }
            }
        }

        private double parseTerm() throws CalcException {
            double value = parseFactor();
            while (true) {
                Token operator;
                if (match(TokenType.STAR)) {
                    operator = tokens.get(index - 1);
                    double right = parseFactor();
                    value = checked(value * right, operator.position());
                } else if (match(TokenType.SLASH)) {
                    operator = tokens.get(index - 1);
                    double right = parseFactor();
                    if (right == 0.0) {
                        throw error(operator.position(), "division_by_zero");
                    }
                    value = checked(value / right, operator.position());
                } else {
                    return value;
                }
            }
        }

        private double parseFactor() throws CalcException {
            if (match(TokenType.MINUS)) {
                return -parsePower();
            }
            match(TokenType.PLUS);
            return parsePower();
        }

        private double parsePower() throws CalcException {
            double base = parsePrimary();
            if (match(TokenType.CARET)) {
                Token operator = tokens.get(index - 1);
                // 右结合：2^3^2 = 2^(3^2)。
                double exponent = parseFactor();
                return checked(Math.pow(base, exponent), operator.position());
            }
            return base;
        }

        private double parsePrimary() throws CalcException {
            if (match(TokenType.NUMBER)) {
                return tokens.get(index - 1).number();
            }
            if (match(TokenType.LPAREN)) {
                double value = parseExpression();
                if (!match(TokenType.RPAREN)) {
                    throw error(peek().position(), "missing_closing_paren");
                }
                return value;
            }
            if (match(TokenType.IDENT)) {
                Token name = tokens.get(index - 1);
                if (!match(TokenType.LPAREN)) {
                    throw error(peek().position(), "expected_lparen", name.lexeme());
                }
                double argument = parseExpression();
                if (!match(TokenType.RPAREN)) {
                    throw error(peek().position(), "missing_closing_paren");
                }
                return applyFunction(name, argument);
            }
            Token token = peek();
            if (token.type() == TokenType.EOF) {
                throw error(token.position(), "unexpected_end");
            }
            if (token.type() == TokenType.RPAREN) {
                throw error(token.position(), "unmatched_rparen");
            }
            throw error(token.position(), "unexpected_token", token.lexeme());
        }

        private double applyFunction(Token name, double argument) throws CalcException {
            double result;
            switch (name.lexeme()) {
                case "log" -> {
                    if (argument <= 0.0) {
                        throw error(name.position(), "log_argument");
                    }
                    result = Math.log10(argument);
                }
                case "log10" -> {
                    if (argument <= 0.0) {
                        throw error(name.position(), "log10_argument");
                    }
                    result = Math.log10(argument);
                }
                case "ln" -> {
                    if (argument <= 0.0) {
                        throw error(name.position(), "ln_argument");
                    }
                    result = Math.log(argument);
                }
                case "exp" -> result = Math.exp(argument);
                default -> throw error(name.position(), "unknown_function", name.lexeme());
            }
            return checked(result, name.position());
        }

        private static double checked(double value, int position) throws CalcException {
            checkFinite(value, position);
            return value;
        }
    }
}
