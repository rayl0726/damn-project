package meet.agent.service.memory;

import meet.agent.service.chat.ChatProvider;
import meet.agent.service.chat.ChatProviderFactory;
import meet.agent.service.prompt.AgentRoleConfig;
import meet.agent.service.prompt.PromptTemplate;
import meet.agent.service.rag.RagEngine;
import meet.agent.tool.ToolRegistry;
import meet.agent.workflow.ChatWorkflow;
import meet.agent.workflow.ChatWorkflowContext;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.SignalType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 带记忆的对话服务。
 * <p>
 * 核心职责：在每次对话前组装 prompt，把长期记忆（Milvus）和短期记忆（Redis）注入进去，
 * 同时控制 token 总量不超过上限。支持同步（chat）和流式（stream）两种模式。
 * <p>
 * 记忆注入顺序：长期记忆摘要（SystemMessage）→ 短期历史消息（UserMessage/AssistantMessage）→ 当前消息（UserMessage）
 */
@Service
public class MemoryChatService {

    private static final Logger logger = LoggerFactory.getLogger(MemoryChatService.class);

    @Autowired
    private ShortTermMemory shortTermMemory;

    @Autowired
    private VectorMemoryStore vectorMemoryStore;

    @Autowired
    private ChatProviderFactory chatProviderFactory;

    @Autowired
    private SummarizationService summarizationService;

    @Autowired
    private FeedbackService feedbackService;

    @Autowired
    private AgentRoleConfig agentRoleConfig;

    @Autowired
    private ToolRegistry toolRegistry;

    @Autowired
    private RagEngine ragEngine;

    @Autowired
    private ChatWorkflow chatWorkflow;

    /** 注入消息的最大 token 上限，超过则滑动丢弃旧消息 */
    @Value("${agent.memory.max-tokens:8000}")
    private int maxTokens;

    /**
     * 长期记忆注入的 prompt 模板。
     * 默认："以下是与当前问题相关的历史记忆：\n{memories}"
     * 可通过 application.yml 自定义，如加入角色设定、格式要求等。
     */
    @Value("${agent.prompt.memory-template:以下是与当前问题相关的历史记忆：\n{memories}}")
    private String memoryPromptTemplate;

    /**
     * 同步对话：一次性返回完整回复。
     *
     * @param sessionId   会话 ID，为空时自动生成 UUID
     * @param message     用户当前消息
     * @param providerCode 模型提供商代码（1=智谱，2=千问）
     * @param role        角色标识（如 default、coder、translator），为空时使用 default
     * @return AI 回复文本
     */
    public String chat(String sessionId, String message, int providerCode, String role) {
        if (sessionId == null || sessionId.isEmpty()) {
            sessionId = UUID.randomUUID().toString();
        }

        // 对话前先检查是否需要压缩旧记忆（异步，不阻塞）
        summarizationService.compressIfNeeded(sessionId);

        ChatWorkflowContext ctx = new ChatWorkflowContext();
        ctx.put(ChatWorkflowContext.SESSION_ID, sessionId);
        ctx.put(ChatWorkflowContext.MESSAGE, message);
        ctx.put(ChatWorkflowContext.PROVIDER_CODE, providerCode);
        ctx.put(ChatWorkflowContext.ROLE, role);

        chatWorkflow.executeSync(ctx);
        return ctx.get(ChatWorkflowContext.REPLY);
    }

    /**
     * 流式对话：通过 SSE 实时推送 token。
     * <p>
     * 与 chat() 的区别：
     * - 用户消息在流开始前就保存（避免流异常丢失）
     * - AI 回复在流结束后（ON_COMPLETE）才保存，通过 StringBuilder 收集完整内容
     *
     * @param sessionId   会话 ID
     * @param message     用户当前消息
     * @param providerCode 模型提供商代码
     * @param role        角色标识（如 default、coder、translator），为空时使用 default
     * @return Flux<String> 逐字流
     */
    public Flux<String> stream(String sessionId, String message, int providerCode, String role) {
        final String finalSessionId = (sessionId == null || sessionId.isEmpty())
                ? UUID.randomUUID().toString() : sessionId;

        summarizationService.compressIfNeeded(finalSessionId);

        ChatWorkflowContext ctx = new ChatWorkflowContext();
        ctx.put(ChatWorkflowContext.SESSION_ID, finalSessionId);
        ctx.put(ChatWorkflowContext.MESSAGE, message);
        ctx.put(ChatWorkflowContext.PROVIDER_CODE, providerCode);
        ctx.put(ChatWorkflowContext.ROLE, role);

        // 流前先保存用户消息，防止流中途异常导致记忆丢失
        shortTermMemory.addMessage(finalSessionId, "user", message);
        safeVectorSave(finalSessionId, message);

        Flux<String> flux = chatWorkflow.executeStream(ctx);

        StringBuilder replyBuilder = new StringBuilder();
        return flux
                .doOnNext(token -> {
                    replyBuilder.append(token);
                    logger.debug("stream token: {}", token);
                })
                .doFinally(signalType -> {
                    // 流正常结束时保存 AI 完整回复
                    if (signalType == SignalType.ON_COMPLETE) {
                        String reply = replyBuilder.toString();
                        if (!reply.isEmpty()) {
                            shortTermMemory.addMessage(finalSessionId, "assistant", reply);
                            safeVectorSave(finalSessionId, reply);
                        }
                    }
                });
    }

    /**
     * 安全的向量检索：Milvus 异常时返回空列表，不影响主流程。
     */
    private List<String> safeVectorSearch(String sessionId, String query, int topK) {
        try {
            return vectorMemoryStore.search(sessionId, query, topK);
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /**
     * 安全的向量保存：Milvus 异常只打日志，不中断对话。
     */
    private void safeVectorSave(String sessionId, String content) {
        try {
            vectorMemoryStore.save(sessionId, content);
        } catch (Exception e) {
            logger.warn("vector save failed: {}", e.getMessage());
        }
    }

    /**
     * 构建注入 LLM 的消息列表。
     * <p>
     * 计算逻辑：
     * 1. 先根据 role 注入角色 system prompt
     * 2. 估算当前消息 + 长期记忆的 token
     * 3. 剩余额度分配给短期历史消息
     * 4. 从历史最新的一条往前保留，超限时丢弃旧消息
     *
     * @param longTerm      长期记忆文本列表（Milvus 检索结果）
     * @param history       短期历史消息（Redis 读取）
     * @param currentMessage 用户当前消息
     * @param role          角色标识（如 default、coder）
     * @return 组装好的 Spring AI Message 列表
     */
    private List<Message> buildMessages(String sessionId, List<String> longTerm, List<Map<String, String>> history, String currentMessage, String role) {
        List<Message> messages = new ArrayList<>();

        // 1. 注入角色 system prompt（如 "你是一个资深程序员..."）
        String rolePrompt = agentRoleConfig.getSystemPrompt(role);
        if (!rolePrompt.isEmpty()) {
            messages.add(new SystemMessage(rolePrompt));
        }

        // 过滤掉被用户标记为 thumbs down 的低质量记忆
        List<String> filteredLongTerm = new ArrayList<>();
        for (String memory : longTerm) {
            if (!feedbackService.isDown(sessionId, memory)) {
                filteredLongTerm.add(memory);
            }
        }

        // 2. RAG 检索：从文档库查找相关资料，作为 system message 注入
        String ragContent = ragEngine.retrieve(currentMessage);
        int ragTokens = 0;
        if (ragContent != null && !ragContent.isEmpty()) {
            ragTokens = estimateTokens(ragContent);
        }

        int currentTokens = estimateTokens(currentMessage);
        int longTermTokens = 0;
        String longTermContent = "";
        if (!filteredLongTerm.isEmpty()) {
            PromptTemplate template = new PromptTemplate(memoryPromptTemplate);
            longTermContent = template.render(Map.of("memories", String.join("\n", filteredLongTerm)));
            longTermTokens = estimateTokens(longTermContent);
        }

        // 剩余 token 额度 = 总上限 - 当前消息 - 长期记忆 - RAG资料
        int remainingTokens = maxTokens - currentTokens - longTermTokens - ragTokens;
        List<Map<String, String>> trimmedHistory = trimHistoryByTokens(history, remainingTokens);

        if (ragContent != null && !ragContent.isEmpty()) {
            messages.add(new SystemMessage(ragContent));
        }
        if (!longTermContent.isEmpty()) {
            messages.add(new SystemMessage(longTermContent));
        }
        for (Map<String, String> h : trimmedHistory) {
            String msgRole = h.get("role");
            String content = h.get("content");
            if ("user".equals(msgRole)) {
                messages.add(new UserMessage(content));
            } else {
                messages.add(new AssistantMessage(content));
            }
        }
        messages.add(new UserMessage(currentMessage));

        // Prompt 调试日志：记录最终组装结果，便于排查 AI 回答异常
        if (logger.isDebugEnabled()) {
            int sysMsgCount = (rolePrompt.isEmpty() ? 0 : 1) + (longTermContent.isEmpty() ? 0 : 1);
            logger.debug("buildMessages: role={}, systemMessages={}, historyMessages={}, currentMessageTokens={}, totalMessages={}",
                    role, sysMsgCount, trimmedHistory.size(), currentTokens, messages.size());
        }

        return messages;
    }

    /**
     * 按 token 上限截断历史消息。
     * <p>
     * 从最新消息（列表尾部）往前遍历，累加 token 数，
     * 一旦超过 maxTokens 且已保留至少一条就停止，保证保留的是最近的上下文。
     *
     * @param history  原始历史消息列表（时间正序）
     * @param maxTokens 允许的最大 token 数
     * @return 截断后的消息列表
     */
    private List<Map<String, String>> trimHistoryByTokens(List<Map<String, String>> history, int maxTokens) {
        if (maxTokens <= 0 || history.isEmpty()) {
            return Collections.emptyList();
        }
        List<Map<String, String>> result = new ArrayList<>();
        int total = 0;
        for (int i = history.size() - 1; i >= 0; i--) {
            Map<String, String> msg = history.get(i);
            int tokens = estimateTokens(msg.getOrDefault("content", ""));
            if (total + tokens > maxTokens && !result.isEmpty()) {
                break;
            }
            total += tokens;
            result.add(0, msg);
        }
        return result;
    }

    /**
     * 简易 token 估算：中文字符按每 2 个字符 ≈ 1 token 计算。
     * 生产环境应使用专门的 tokenizer（如 jieba、GPT tokenizer），这里做近似即可。
     */
    private int estimateTokens(String text) {
        if (text == null || text.isEmpty()) return 0;
        return text.length() / 2 + 1;
    }
}
