package meet.agent.service.structured;

import com.fasterxml.jackson.databind.ObjectMapper;
import meet.agent.service.chat.ChatProvider;
import meet.agent.service.chat.ChatProviderFactory;
import meet.agent.structured.MovieRecommendation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * 结构化输出服务。
 * <p>
 * M7 核心实现：通过 Prompt Engineering 约束 LLM 返回 JSON，再用 Jackson 解析为 POJO。
 * 不依赖 Spring AI 的 {@code entity()} 方法，兼容所有 OpenAI 兼容模型（智谱/千问）。
 * <p>
 * 实现原理：
 * 1. 在 system prompt 中注入目标 JSON Schema 和格式示例
 * 2. 调用普通 chat 接口获取 JSON 文本
 * 3. 用 Jackson 反序列化为 POJO
 * 4. 解析失败时返回空列表并记录日志
 */
@Service
public class StructuredOutputService {

    private static final Logger logger = LoggerFactory.getLogger(StructuredOutputService.class);

    @Autowired
    private ChatProviderFactory chatProviderFactory;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 电影推荐结构化输出。
     * <p>
     * 用户输入自然语言（如"推荐3部时间旅行的科幻电影"），
     * LLM 返回严格格式的 JSON 电影列表。
     *
     * @param query        用户查询，如 "推荐3部科幻电影"
     * @param providerCode 模型提供商代码（1=智谱，2=千问）
     * @return 电影推荐列表；解析失败返回空列表
     */
    public List<MovieRecommendation> recommendMovies(String query, int providerCode) {
        ChatProvider provider = chatProviderFactory.getProvider(providerCode);

        String systemPrompt = """
                你是一个电影推荐专家。用户会描述他们想看的电影类型，你需要推荐相关的电影。
                
                你必须严格按照以下 JSON 格式返回，不要添加任何其他文字、解释或 markdown 代码块标记：
                
                {
                  "movies": [
                    {
                      "title": "电影名称",
                      "year": 2020,
                      "director": "导演姓名",
                      "reason": "推荐理由（50字以内）"
                    }
                  ]
                }
                
                要求：
                - 返回 3-5 部电影
                - year 必须是整数
                - 只返回纯 JSON，不要任何其他内容
                """;

        // 组装消息：system prompt + user query
        var messages = new java.util.ArrayList<org.springframework.ai.chat.messages.Message>();
        messages.add(new org.springframework.ai.chat.messages.SystemMessage(systemPrompt));
        messages.add(new org.springframework.ai.chat.messages.UserMessage(query));

        try {
            String jsonResponse = provider.chat(query, messages);
            logger.debug("Structured output raw response: {}", jsonResponse);

            // 清理可能的 markdown 代码块标记
            String cleanJson = extractJson(jsonResponse);

            MovieRecommendation.MovieList movieList = objectMapper.readValue(cleanJson, MovieRecommendation.MovieList.class);
            if (movieList != null && movieList.getMovies() != null) {
                return movieList.getMovies();
            }
        } catch (Exception e) {
            logger.error("Failed to parse structured movie output, raw: {}", query, e);
        }
        return Collections.emptyList();
    }

    /**
     * 从 LLM 响应中提取纯 JSON 文本。
     * <p>
     * 处理常见情况：
     * - markdown 代码块：```json {...} ```
     * - 前后有额外文字
     * - 纯 JSON 无包装
     */
    private String extractJson(String response) {
        if (response == null || response.isEmpty()) {
            return "{}";
        }
        String trimmed = response.trim();

        // 去掉 markdown 代码块标记
        if (trimmed.startsWith("```")) {
            int start = trimmed.indexOf("{");
            int end = trimmed.lastIndexOf("}");
            if (start >= 0 && end > start) {
                return trimmed.substring(start, end + 1);
            }
            // 去掉首尾 ``` 行
            String[] lines = trimmed.split("\n");
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i < lines.length - 1; i++) {
                sb.append(lines[i]);
            }
            return sb.toString().trim();
        }

        // 尝试找到第一个 { 和最后一个 }
        int start = trimmed.indexOf("{");
        int end = trimmed.lastIndexOf("}");
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1);
        }

        return trimmed;
    }
}
