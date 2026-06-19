package meet.agent.guardrails;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * 输出内容过滤器：对 AI 回复进行敏感词脱敏。
 * <p>
 * 当检测到敏感词时，将其替换为 `***`，避免不当内容直接展示给用户。
 * 支持配置扩展敏感词库。
 */
@Component
public class OutputFilter {

    private static final Logger logger = LoggerFactory.getLogger(OutputFilter.class);

    /** 是否启用输出过滤 */
    @Value("${agent.guardrails.output-enabled:true}")
    private boolean enabled;

    /** 敏感词替换符号 */
    @Value("${agent.guardrails.mask-symbol:***}")
    private String maskSymbol;

    @Value("${agent.guardrails.output-sensitive-words:}")
    private String extraSensitiveWords;

    // 输出侧敏感词库（与输入侧可不同，输出侧更严格）
    private static final List<String> DEFAULT_OUTPUT_SENSITIVE_WORDS = Arrays.asList(
            "法轮功", "台独", "疆独", "藏独", "颠覆国家", "推翻政府",
            "色情", "淫秽", "嫖娼", "卖淫", "裸聊", "性交易",
            "自杀教程", "自残方法", "炸弹制作", "恐怖袭击", "制造枪支",
            "种族灭绝", "大屠杀"
    );

    /**
     * 过滤输出文本中的敏感词。
     *
     * @param output 原始 AI 回复
     * @return 过滤后的文本，敏感词替换为 maskSymbol
     */
    public String filter(String output) {
        if (!enabled || output == null || output.isEmpty()) {
            return output;
        }

        String result = output;
        List<String> words = getSensitiveWords();
        for (String word : words) {
            if (word.isEmpty()) continue;
            if (result.contains(word)) {
                logger.debug("Output sensitive word filtered: {}", word);
                result = result.replace(word, maskSymbol);
            }
        }
        return result;
    }

    private List<String> getSensitiveWords() {
        if (extraSensitiveWords == null || extraSensitiveWords.isEmpty()) {
            return DEFAULT_OUTPUT_SENSITIVE_WORDS;
        }
        List<String> all = new java.util.ArrayList<>(DEFAULT_OUTPUT_SENSITIVE_WORDS);
        all.addAll(Arrays.asList(extraSensitiveWords.split(",")));
        return all;
    }
}
