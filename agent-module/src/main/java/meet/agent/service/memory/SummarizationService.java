package meet.agent.service.memory;

import meet.agent.service.chat.ChatProvider;
import meet.agent.service.chat.ChatProviderFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 记忆摘要/压缩服务。
 * <p>
 * 当某个 session 的短期记忆（Redis）积累到一定数量时，取出最早的若干条消息，
 * 调用 LLM 生成摘要，并将摘要作为全局长期记忆存入 Milvus。
 * 这样即使旧消息从 Redis 中被删除，关键信息仍能通过向量检索找回，且跨 session 生效。
 */
@Service
public class SummarizationService {

    private static final Logger logger = LoggerFactory.getLogger(SummarizationService.class);

    @Autowired
    private ShortTermMemory shortTermMemory;

    @Autowired
    private VectorMemoryStore vectorMemoryStore;

    @Autowired
    private ChatProviderFactory chatProviderFactory;

    /** 触发压缩的阈值：Redis 中消息数达到此值时开始压缩 */
    @Value("${agent.memory.compress-threshold:15}")
    private int compressThreshold;

    /** 每次压缩的消息条数：从最早的消息中取出多少条进行摘要 */
    @Value("${agent.memory.compress-batch:5}")
    private int compressBatch;

    /** 生成摘要时使用的模型提供商代码（默认 1 = 智谱） */
    @Value("${agent.memory.default-provider:1}")
    private int defaultProvider;

    /**
     * 摘要 Prompt 模板。
     * %s 会被替换为实际对话内容。
     */
    private static final String SUMMARY_PROMPT = """
        请用一段话总结以下对话的关键信息，要求：
        1. 包含用户的身份信息（姓名、职业等）
        2. 包含用户表达的重要偏好或需求
        3. 包含对话中的重要事实或结论
        4. 用中文，不超过100字
        5. 不要出现"总结"、"对话"等元描述，直接陈述事实

        对话内容：
        %s
        """;

    /**
     * 检查并执行记忆压缩。
     * <p>
     * 异步方法（@Async），在对话开始时由 MemoryChatService 触发，不会阻塞用户响应。
     * 如果 Redis 中消息数未达阈值，直接返回不做任何操作。
     *
     * @param sessionId 当前会话 ID
     */
    @Async
    public void compressIfNeeded(String sessionId) {
        try {
            long count = shortTermMemory.getMessageCount(sessionId);
            if (count < compressThreshold) {
                return;
            }

            // 取出最早的 compressBatch 条消息（Redis List 尾部是最早的）
            List<Map<String, String>> oldestMessages = shortTermMemory.removeOldestMessages(sessionId, compressBatch);
            if (oldestMessages == null || oldestMessages.isEmpty()) {
                return;
            }

            String summary = generateSummary(oldestMessages);
            if (summary != null && !summary.isEmpty()) {
                // 存为全局记忆（session_id='global'），跨 session 可检索
                vectorMemoryStore.saveGlobal(summary);
                logger.info("session {} compressed {} messages into global summary, saved to Milvus", sessionId, oldestMessages.size());
            }
        } catch (Exception e) {
            logger.warn("compression failed for session {}: {}", sessionId, e.getMessage());
        }
    }

    /**
     * 调用 LLM 生成对话摘要。
     *
     * @param messages 待摘要的消息列表（user + assistant）
     * @return 摘要文本，生成失败返回 null
     */
    private String generateSummary(List<Map<String, String>> messages) {
        StringBuilder sb = new StringBuilder();
        for (Map<String, String> msg : messages) {
            String role = msg.get("role");
            String content = msg.get("content");
            if ("user".equals(role)) {
                sb.append("用户：").append(content).append("\n");
            } else {
                sb.append("助手：").append(content).append("\n");
            }
        }

        String prompt = String.format(SUMMARY_PROMPT, sb.toString());
        List<Message> chatMessages = new ArrayList<>();
        chatMessages.add(new SystemMessage("你是一个专业的对话摘要助手。"));
        chatMessages.add(new UserMessage(prompt));

        try {
            ChatProvider provider = chatProviderFactory.getProvider(defaultProvider);
            return provider.chat("", chatMessages).trim();
        } catch (Exception e) {
            logger.warn("summary generation failed: {}", e.getMessage());
            return null;
        }
    }
}
