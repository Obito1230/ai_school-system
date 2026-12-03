package com.jnu.campus.mutual.service;

import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 风险规则条件求值器：把旧版"Python 表达式"规则原样迁移到 Java。
 *
 * <p>旧版用 {@code eval(cond, {"__builtins__": {}}, env)} 执行管理员配置的条件。
 * 项目改为 Java 后不能直接执行 Python，同时又不能要求管理员重写已有规则，
 * 因此实现一个只支持白名单语法的极简解析器：</p>
 *
 * <pre>
 *   task_type=='代办跑腿'
 *   '维修' in task_type or '搬运' in task_type
 *   urgency=='特急' and scope=='校内'
 *   not (task_type=='其他')
 * </pre>
 *
 * <p>支持 == / != / in / and / or / not / 括号。<b>不做任何反射或脚本执行</b>，
 * 天然规避旧版 eval 的注入面。</p>
 */
@Service
public class ConditionEvaluator {

    public boolean evaluate(String expression, Map<String, String> env) {
        if (expression == null || expression.trim().isEmpty()) {
            return false;
        }
        Parser parser = new Parser(tokenize(expression), env);
        Object value = parser.parseExpression();
        parser.expectEnd();
        return truthy(value);
    }

    private static boolean truthy(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return value != null && !String.valueOf(value).isEmpty();
    }

    // ---------------- 词法 ----------------

    private static final class Token {
        final String type;   // IDENT / STRING / OP / LPAREN / RPAREN / EOF
        final String text;

        Token(String type, String text) {
            this.type = type;
            this.text = text;
        }
    }

    private static java.util.List<Token> tokenize(String s) {
        java.util.List<Token> tokens = new java.util.ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (c == '(') {
                tokens.add(new Token("LPAREN", "("));
                i++;
                continue;
            }
            if (c == ')') {
                tokens.add(new Token("RPAREN", ")"));
                i++;
                continue;
            }
            if (c == '\'' || c == '"') {
                char quote = c;
                int j = i + 1;
                StringBuilder sb = new StringBuilder();
                while (j < s.length() && s.charAt(j) != quote) {
                    if (s.charAt(j) == '\\' && j + 1 < s.length()) {
                        j++;
                    }
                    sb.append(s.charAt(j));
                    j++;
                }
                if (j >= s.length()) {
                    throw new IllegalArgumentException("字符串未闭合");
                }
                tokens.add(new Token("STRING", sb.toString()));
                i = j + 1;
                continue;
            }
            if (c == '=' && i + 1 < s.length() && s.charAt(i + 1) == '=') {
                tokens.add(new Token("OP", "=="));
                i += 2;
                continue;
            }
            if (c == '!' && i + 1 < s.length() && s.charAt(i + 1) == '=') {
                tokens.add(new Token("OP", "!="));
                i += 2;
                continue;
            }
            if (Character.isLetterOrDigit(c) || c == '_' || c > 127) {
                int j = i;
                while (j < s.length()) {
                    char ch = s.charAt(j);
                    if (Character.isLetterOrDigit(ch) || ch == '_' || ch == '.' || ch > 127 && !isOperatorChar(ch)) {
                        j++;
                    } else {
                        break;
                    }
                }
                String word = s.substring(i, j);
                if ("and".equalsIgnoreCase(word) || "or".equalsIgnoreCase(word) || "not".equalsIgnoreCase(word)
                        || "in".equalsIgnoreCase(word)) {
                    tokens.add(new Token("OP", word.toLowerCase()));
                } else {
                    tokens.add(new Token("IDENT", word));
                }
                i = j;
                continue;
            }
            throw new IllegalArgumentException("不支持的字符: " + c);
        }
        tokens.add(new Token("EOF", ""));
        return tokens;
    }

    private static boolean isOperatorChar(char c) {
        return c == '(' || c == ')' || c == '\'' || c == '"' || c == '=' || c == '!';
    }

    // ---------------- 语法 ----------------

    private static final class Parser {
        private final java.util.List<Token> tokens;
        private final Map<String, String> env;
        private int pos = 0;

        Parser(java.util.List<Token> tokens, Map<String, String> env) {
            this.tokens = tokens;
            this.env = env;
        }

        Object parseExpression() {
            return parseOr();
        }

        private Object parseOr() {
            Object left = parseAnd();
            while (matchOp("or")) {
                Object right = parseAnd();
                left = truthy(left) || truthy(right);
            }
            return left;
        }

        private Object parseAnd() {
            Object left = parseUnary();
            while (matchOp("and")) {
                Object right = parseUnary();
                left = truthy(left) && truthy(right);
            }
            return left;
        }

        private Object parseUnary() {
            if (matchOp("not")) {
                return !truthy(parseUnary());
            }
            return parseComparison();
        }

        private Object parseComparison() {
            Object left = parsePrimary();
            Token t = peek();
            if ("OP".equals(t.type) && ("==".equals(t.text) || "!=".equals(t.text))) {
                pos++;
                Object right = parsePrimary();
                boolean equal = String.valueOf(left).equals(String.valueOf(right));
                return "==".equals(t.text) ? equal : !equal;
            }
            if ("OP".equals(t.type) && "in".equals(t.text)) {
                pos++;
                Object right = parsePrimary();
                return String.valueOf(right).contains(String.valueOf(left));
            }
            return left;
        }

        private Object parsePrimary() {
            Token t = peek();
            if ("LPAREN".equals(t.type)) {
                pos++;
                Object v = parseExpression();
                expect("RPAREN");
                return v;
            }
            if ("STRING".equals(t.type)) {
                pos++;
                return t.text;
            }
            if ("IDENT".equals(t.type)) {
                pos++;
                return env.containsKey(t.text) ? env.get(t.text) : "";
            }
            throw new IllegalArgumentException("无法解析的表达式片段: " + t.text);
        }

        void expectEnd() {
            if (!"EOF".equals(peek().type)) {
                throw new IllegalArgumentException("表达式存在多余内容");
            }
        }

        private void expect(String type) {
            if (!type.equals(peek().type)) {
                throw new IllegalArgumentException("缺少 " + type);
            }
            pos++;
        }

        private boolean matchOp(String op) {
            Token t = peek();
            if ("OP".equals(t.type) && op.equals(t.text)) {
                pos++;
                return true;
            }
            return false;
        }

        private Token peek() {
            return tokens.get(Math.min(pos, tokens.size() - 1));
        }
    }
}
