package meet.agent.service.prompt;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prompt 模板引擎，支持简单的 `{变量}` 占位符替换。
 * <p>
 * 用法：
 * <pre>
 * PromptTemplate template = new PromptTemplate("你好 {name}，今天是 {date}");
 * String result = template.render(Map.of("name", "张三", "date", "2024-01-01"));
 * // 结果："你好 张三，今天是 2024-01-01"
 * </pre>
 * <p>
 * 占位符格式：\{变量名\}，变量名不能包含 '}'。
 * 如果变量在 render 时未提供，保留原始占位符（便于排查）。
 */
public class PromptTemplate {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^}]+)\\}");
    private final String template;

    public PromptTemplate(String template) {
        this.template = template;
    }

    /**
     * 渲染模板，将占位符替换为变量值。
     *
     * @param variables 变量名 → 值的映射
     * @return 替换后的文本
     */
    public String render(Map<String, Object> variables) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        if (variables == null || variables.isEmpty()) {
            return template;
        }

        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1).trim();
            Object value = variables.get(key);
            if (value != null) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(value.toString()));
            }
            // 变量不存在时保留原始占位符，便于排查
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    public String getTemplate() {
        return template;
    }
}
