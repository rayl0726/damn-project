package meet.agent.workflow;

import meet.agent.service.chat.ChatProvider;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DAG 工作流上下文：存储对话链路各阶段的输入、中间结果和输出。
 * <p>
 * 设计为线程安全的 ConcurrentHashMap，支持多节点并行读写。
 */
public class ChatWorkflowContext {

    private final Map<String, Object> data = new ConcurrentHashMap<>();

    public void put(String key, Object value) {
        data.put(key, value);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        return (T) data.get(key);
    }

    @SuppressWarnings("unchecked")
    public <T> T getOrDefault(String key, T defaultValue) {
        return (T) data.getOrDefault(key, defaultValue);
    }

    // ---- 常用字段常量 ----

    public static final String SESSION_ID = "sessionId";
    public static final String MESSAGE = "message";
    public static final String PROVIDER_CODE = "providerCode";
    public static final String ROLE = "role";
    public static final String LONG_TERM_MEMORIES = "longTermMemories";
    public static final String SHORT_TERM_HISTORY = "shortTermHistory";
    public static final String RAG_CONTENT = "ragContent";
    public static final String MESSAGES = "messages";
    public static final String REPLY = "reply";
    public static final String ROLE_TOOLS = "roleTools";
    public static final String PROVIDER = "provider";
    public static final String START_TIME_MS = "startTimeMs";
}
