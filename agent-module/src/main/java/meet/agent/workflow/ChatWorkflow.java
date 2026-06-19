package meet.agent.workflow;

import meet.agent.service.chat.ChatProvider;
import meet.agent.service.chat.ChatProviderFactory;
import meet.agent.service.memory.FeedbackService;
import meet.agent.service.memory.ShortTermMemory;
import meet.agent.service.memory.VectorMemoryStore;
import meet.agent.service.prompt.AgentRoleConfig;
import meet.agent.service.prompt.PromptTemplate;
import meet.agent.service.rag.RagEngine;
import meet.agent.tool.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * 对话主流程 DAG 编排。
 * <p>
 * 将原本串行的 I/O 操作（Milvus 记忆检索、Redis 短期记忆读取、RAG 文档检索）并行化，
 * 降低单次对话延迟。依赖 CompletableFuture + 虚拟线程调度。
 * <p>
 * DAG 结构：
 * <pre>
 *               ┌→ [检索长期记忆]  safeVectorSearch
 * [Start] ──────┼→ [读取短期记忆]  shortTermMemory.getMessages
 *               └→ [RAG 检索]     ragEngine.retrieve
 *                        │
 *                        ↓
 *               [Prompt 组装]      buildMessages
 *                        │
 *                        ↓
 *               [LLM 调用]         provider.chat / stream
 *                        │
 *                        ↓
 *               [保存记忆]          saveMemory
 * </pre>
 */
@Service
public class ChatWorkflow {

    private static final Logger logger = LoggerFactory.getLogger(ChatWorkflow.class);

    @Autowired
    private VectorMemoryStore vectorMemoryStore;

    @Autowired
    private ShortTermMemory shortTermMemory;

    @Autowired
    private ChatProviderFactory chatProviderFactory;

    @Autowired
    private AgentRoleConfig agentRoleConfig;

    @Autowired
    private ToolRegistry toolRegistry;

    @Autowired
    private RagEngine ragEngine;

    @Autowired
    private FeedbackService feedbackService;

    @Value("${agent.memory.max-tokens:8000}")
    private int maxTokens;

    @Value("${agent.prompt.memory-template:以下是与当前问题相关的历史记忆：\n{memories}}")
    private String memoryPromptTemplate;

    /**
     * 同步执行对话 DAG。
     *
     * @param ctx 工作流上下文，包含 sessionId、message、providerCode、role
     * @return 上下文中已写入 reply
     */
    public ChatWorkflowContext executeSync(ChatWorkflowContext ctx) {
        long start = System.currentTimeMillis();
        ctx.put(ChatWorkflowContext.START_TIME_MS, start);

        String sessionId = ctx.get(ChatWorkflowContext.SESSION_ID);
        String message = ctx.get(ChatWorkflowContext.MESSAGE);
        int providerCode = ctx.get(ChatWorkflowContext.PROVIDER_CODE);
        String role = ctx.get(ChatWorkflowContext.ROLE);

        // ---- Phase 1: 并行 I/O（长期记忆 + 短期记忆 + RAG）----
        CompletableFuture<List<String>> longTermFuture = CompletableFuture
                .supplyAsync(() -> safeVectorSearch(sessionId, message));

        CompletableFuture<List<Map<String, String>>> historyFuture = CompletableFuture
                .supplyAsync(() -> shortTermMemory.getMessages(sessionId, 20));

        CompletableFuture<String> ragFuture = CompletableFuture
                .supplyAsync(() -> safeRagRetrieve(message));

        CompletableFuture.allOf(longTermFuture, historyFuture, ragFuture).join();

        List<String> longTerm = longTermFuture.join();
        List<Map<String, String>> history = historyFuture.join();
        String ragContent = ragFuture.join();

        ctx.put(ChatWorkflowContext.LONG_TERM_MEMORIES, longTerm);
        ctx.put(ChatWorkflowContext.SHORT_TERM_HISTORY, history);
        ctx.put(ChatWorkflowContext.RAG_CONTENT, ragContent);

        // ---- Phase 2: Prompt 组装（纯计算，依赖 Phase 1）----
        List<Message> messages = buildMessages(sessionId, longTerm, history, message, role, ragContent);
        ctx.put(ChatWorkflowContext.MESSAGES, messages);

        // ---- Phase 3: LLM 调用 ----
        ChatProvider provider = chatProviderFactory.getProvider(providerCode);
        ctx.put(ChatWorkflowContext.PROVIDER, provider);

        List<String> roleToolNames = agentRoleConfig.getToolNames(role);
        List<ToolCallback> roleTools = toolRegistry.getToolsByNames(roleToolNames);
        ctx.put(ChatWorkflowContext.ROLE_TOOLS, roleTools);

        String reply = !roleTools.isEmpty()
                ? provider.chat(message, messages, roleTools)
                : provider.chat(message, messages);
        ctx.put(ChatWorkflowContext.REPLY, reply);

        // ---- Phase 4: 保存记忆（与返回结果并行概念上可行，但同步模式下顺序执行即可）----
        shortTermMemory.addMessage(sessionId, "user", message);
        shortTermMemory.addMessage(sessionId, "assistant", reply);
        safeVectorSave(sessionId, message);
        safeVectorSave(sessionId, reply);

        long elapsed = System.currentTimeMillis() - start;
        logger.debug("ChatWorkflow sync elapsed: {}ms", elapsed);
        return ctx;
    }

    /**
     * 流式执行对话 DAG。
     * <p>
     * Phase 1/2 与同步相同（并行检索 + 组装 Prompt），Phase 3 改为返回 Flux。
     * 记忆保存由调用方在流结束后处理。
     *
     * @param ctx 工作流上下文
     * @return Flux<String> LLM 流式输出
     */
    public Flux<String> executeStream(ChatWorkflowContext ctx) {
        long start = System.currentTimeMillis();
        ctx.put(ChatWorkflowContext.START_TIME_MS, start);

        String sessionId = ctx.get(ChatWorkflowContext.SESSION_ID);
        String message = ctx.get(ChatWorkflowContext.MESSAGE);
        int providerCode = ctx.get(ChatWorkflowContext.PROVIDER_CODE);
        String role = ctx.get(ChatWorkflowContext.ROLE);

        // Phase 1: 并行 I/O
        CompletableFuture<List<String>> longTermFuture = CompletableFuture
                .supplyAsync(() -> safeVectorSearch(sessionId, message));
        CompletableFuture<List<Map<String, String>>> historyFuture = CompletableFuture
                .supplyAsync(() -> shortTermMemory.getMessages(sessionId, 20));
        CompletableFuture<String> ragFuture = CompletableFuture
                .supplyAsync(() -> safeRagRetrieve(message));

        CompletableFuture.allOf(longTermFuture, historyFuture, ragFuture).join();

        List<String> longTerm = longTermFuture.join();
        List<Map<String, String>> history = historyFuture.join();
        String ragContent = ragFuture.join();

        ctx.put(ChatWorkflowContext.LONG_TERM_MEMORIES, longTerm);
        ctx.put(ChatWorkflowContext.SHORT_TERM_HISTORY, history);
        ctx.put(ChatWorkflowContext.RAG_CONTENT, ragContent);

        // Phase 2: Prompt 组装
        List<Message> messages = buildMessages(sessionId, longTerm, history, message, role, ragContent);
        ctx.put(ChatWorkflowContext.MESSAGES, messages);

        // Phase 3: 流式 LLM 调用
        ChatProvider provider = chatProviderFactory.getProvider(providerCode);
        List<String> roleToolNames = agentRoleConfig.getToolNames(role);
        List<ToolCallback> roleTools = toolRegistry.getToolsByNames(roleToolNames);
        ctx.put(ChatWorkflowContext.ROLE_TOOLS, roleTools);

        long elapsed = System.currentTimeMillis() - start;
        logger.debug("ChatWorkflow stream pre-llm elapsed: {}ms", elapsed);

        return !roleTools.isEmpty()
                ? provider.stream(message, messages, roleTools)
                : provider.stream(message, messages);
    }

    // ---- 以下工具方法从原 MemoryChatService 迁移 ----

    private List<String> safeVectorSearch(String sessionId, String query) {
        try {
            return vectorMemoryStore.search(sessionId, query, 3);
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private void safeVectorSave(String sessionId, String content) {
        try {
            vectorMemoryStore.save(sessionId, content);
        } catch (Exception e) {
            logger.warn("vector save failed: {}", e.getMessage());
        }
    }

    private String safeRagRetrieve(String query) {
        try {
            String result = ragEngine.retrieve(query);
            return result != null ? result : "";
        } catch (Exception e) {
            logger.warn("RAG retrieve failed: {}", e.getMessage());
            return "";
        }
    }

    private List<Message> buildMessages(String sessionId, List<String> longTerm,
                                         List<Map<String, String>> history,
                                         String currentMessage, String role,
                                         String ragContent) {
        List<Message> messages = new ArrayList<>();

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

        int currentTokens = estimateTokens(currentMessage);
        int longTermTokens = 0;
        String longTermContent = "";
        if (!filteredLongTerm.isEmpty()) {
            PromptTemplate template = new PromptTemplate(memoryPromptTemplate);
            longTermContent = template.render(Map.of("memories", String.join("\n", filteredLongTerm)));
            longTermTokens = estimateTokens(longTermContent);
        }

        int ragTokens = 0;
        if (ragContent != null && !ragContent.isEmpty()) {
            ragTokens = estimateTokens(ragContent);
        }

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

        return messages;
    }

    private List<Map<String, String>> trimHistoryByTokens(List<Map<String, String>> history, int maxTokens) {
        if (maxTokens <= 0 || history == null || history.isEmpty()) {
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

    private int estimateTokens(String text) {
        if (text == null || text.isEmpty()) return 0;
        return text.length() / 2 + 1;
    }
}
