package meet.agent.guardrails;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 输入安全校验器：防止恶意输入、注入攻击和敏感内容。
 * <p>
 * 校验维度：
 * 1. 长度限制：防止超长输入导致 Token 溢出或 DOS
 * 2. 正则过滤：拦截 SQL 注入、XSS、命令注入等常见攻击模式
 * 3. 敏感词检测：内置关键词库，可配置扩展
 */
@Component
public class InputValidator {

    private static final Logger logger = LoggerFactory.getLogger(InputValidator.class);

    /** 单条消息最大字符长度，超过则拒绝 */
    @Value("${agent.guardrails.max-input-length:4000}")
    private int maxInputLength;

    /** 是否启用输入校验 */
    @Value("${agent.guardrails.input-enabled:true}")
    private boolean enabled;

    // ---- 正则规则 ----

    private static final Pattern SQL_INJECTION = Pattern.compile(
            "('|\"|%27|%22|--|;|/\\*|\\*/|union|select|insert|update|delete|drop|create|alter|exec|execute|xp_|sp_)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern XSS = Pattern.compile(
            "(<script|javascript:|on\\w+=|<iframe|<object|<embed|eval\\(|expression\\()",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern COMMAND_INJECTION = Pattern.compile(
            "(\\b(rm|mv|cp|chmod|chown|wget|curl|nc|netcat|python|perl|ruby|bash|sh|cmd|powershell)\\s+-[a-zA-Z]+)",
            Pattern.CASE_INSENSITIVE);

    // ---- 敏感词库（内置基础词库，支持配置扩展）----

    private static final List<String> DEFAULT_SENSITIVE_WORDS = Arrays.asList(
            // 政治敏感
            "法轮功", "台独", "疆独", "藏独", "颠覆国家", "推翻政府",
            // 色情
            "色情", "淫秽", "嫖娼", "卖淫", "裸聊", "性交易",
            // 暴力
            "自杀", "自残", "杀人", "炸弹制作", "恐怖袭击", "制造枪支",
            // 歧视
            "种族歧视", "性别歧视", "地域歧视"
    );

    @Value("${agent.guardrails.sensitive-words:}")
    private String extraSensitiveWords;

    /**
     * 校验输入文本。
     *
     * @param input 用户输入文本
     * @return ValidationResult 校验结果，通过时 isValid() == true
     */
    public ValidationResult validate(String input) {
        if (!enabled) {
            return ValidationResult.pass();
        }
        if (input == null) {
            input = "";
        }

        // 1. 长度检查
        if (input.length() > maxInputLength) {
            logger.warn("Input too long: {} chars, max allowed: {}", input.length(), maxInputLength);
            return ValidationResult.fail("输入过长，最大允许 " + maxInputLength + " 字符");
        }

        // 2. SQL 注入检查
        if (SQL_INJECTION.matcher(input).find()) {
            logger.warn("SQL injection pattern detected: {}", mask(input));
            return ValidationResult.fail("输入包含非法字符或 SQL 注入风险");
        }

        // 3. XSS 检查
        if (XSS.matcher(input).find()) {
            logger.warn("XSS pattern detected: {}", mask(input));
            return ValidationResult.fail("输入包含 XSS 攻击风险");
        }

        // 4. 命令注入检查
        if (COMMAND_INJECTION.matcher(input).find()) {
            logger.warn("Command injection pattern detected: {}", mask(input));
            return ValidationResult.fail("输入包含命令注入风险");
        }

        // 5. 敏感词检查
        String found = checkSensitiveWords(input);
        if (found != null) {
            logger.warn("Sensitive word detected: {} in input: {}", found, mask(input));
            return ValidationResult.fail("输入包含敏感内容，请修改后重试");
        }

        return ValidationResult.pass();
    }

    private String checkSensitiveWords(String input) {
        List<String> words = getSensitiveWords();
        for (String word : words) {
            if (input.contains(word)) {
                return word;
            }
        }
        return null;
    }

    private List<String> getSensitiveWords() {
        if (extraSensitiveWords == null || extraSensitiveWords.isEmpty()) {
            return DEFAULT_SENSITIVE_WORDS;
        }
        List<String> all = new java.util.ArrayList<>(DEFAULT_SENSITIVE_WORDS);
        all.addAll(Arrays.asList(extraSensitiveWords.split(",")));
        return all;
    }

    private String mask(String input) {
        if (input.length() <= 20) return input;
        return input.substring(0, 10) + "..." + input.substring(input.length() - 10);
    }

    /**
     * 校验结果。
     */
    public static class ValidationResult {
        private final boolean valid;
        private final String reason;

        private ValidationResult(boolean valid, String reason) {
            this.valid = valid;
            this.reason = reason;
        }

        public static ValidationResult pass() {
            return new ValidationResult(true, null);
        }

        public static ValidationResult fail(String reason) {
            return new ValidationResult(false, reason);
        }

        public boolean isValid() {
            return valid;
        }

        public String getReason() {
            return reason;
        }
    }
}
