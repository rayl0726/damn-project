package meet.agent.service.memory;

import meet.agent.service.chat.ChatProvider;
import meet.agent.service.chat.ChatProviderFactory;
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

@Service
public class MemoryChatService {

    private static final Logger logger = LoggerFactory.getLogger(MemoryChatService.class);

    @Autowired
    private ShortTermMemory shortTermMemory;

    @Autowired
    private VectorMemoryStore vectorMemoryStore;

    @Autowired
    private ChatProviderFactory chatProviderFactory;

    @Value("${agent.memory.max-tokens:8000}")
    private int maxTokens;

    public String chat(String sessionId, String message, int providerCode) {
        if (sessionId == null || sessionId.isEmpty()) {
            sessionId = UUID.randomUUID().toString();
        }

        List<String> longTerm = safeVectorSearch(sessionId, message, 3);
        List<Map<String, String>> history = shortTermMemory.getMessages(sessionId, 20);

        List<Message> messages = buildMessages(longTerm, history, message);

        ChatProvider provider = chatProviderFactory.getProvider(providerCode);
        String reply = provider.chat(message, messages);

        shortTermMemory.addMessage(sessionId, "user", message);
        shortTermMemory.addMessage(sessionId, "assistant", reply);
        safeVectorSave(sessionId, message);
        safeVectorSave(sessionId, reply);

        return reply;
    }

    public Flux<String> stream(String sessionId, String message, int providerCode) {
        final String finalSessionId = (sessionId == null || sessionId.isEmpty())
                ? UUID.randomUUID().toString() : sessionId;

        List<String> longTerm = safeVectorSearch(finalSessionId, message, 3);
        List<Map<String, String>> history = shortTermMemory.getMessages(finalSessionId, 20);

        List<Message> messages = buildMessages(longTerm, history, message);

        ChatProvider provider = chatProviderFactory.getProvider(providerCode);

        shortTermMemory.addMessage(finalSessionId, "user", message);
        safeVectorSave(finalSessionId, message);

        StringBuilder replyBuilder = new StringBuilder();
        Flux<String> flux = provider.stream(message, messages);
        return flux
                .doOnNext(token -> {
                    replyBuilder.append(token);
                    logger.debug("stream token: {}", token);
                })
                .doFinally(signalType -> {
                    if (signalType == SignalType.ON_COMPLETE) {
                        String reply = replyBuilder.toString();
                        if (!reply.isEmpty()) {
                            shortTermMemory.addMessage(finalSessionId, "assistant", reply);
                            safeVectorSave(finalSessionId, reply);
                        }
                    }
                });
    }

    private List<String> safeVectorSearch(String sessionId, String query, int topK) {
        try {
            return vectorMemoryStore.search(sessionId, query, topK);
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

    private List<Message> buildMessages(List<String> longTerm, List<Map<String, String>> history, String currentMessage) {
        List<Message> messages = new ArrayList<>();

        int currentTokens = estimateTokens(currentMessage);
        int longTermTokens = 0;
        String longTermContent = "";
        if (!longTerm.isEmpty()) {
            longTermContent = "以下是与当前问题相关的历史记忆：\n" + String.join("\n", longTerm);
            longTermTokens = estimateTokens(longTermContent);
        }

        int remainingTokens = maxTokens - currentTokens - longTermTokens;
        List<Map<String, String>> trimmedHistory = trimHistoryByTokens(history, remainingTokens);

        if (!longTerm.isEmpty()) {
            messages.add(new SystemMessage(longTermContent));
        }
        for (Map<String, String> h : trimmedHistory) {
            String role = h.get("role");
            String content = h.get("content");
            if ("user".equals(role)) {
                messages.add(new UserMessage(content));
            } else {
                messages.add(new AssistantMessage(content));
            }
        }
        messages.add(new UserMessage(currentMessage));
        return messages;
    }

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

    private int estimateTokens(String text) {
        if (text == null || text.isEmpty()) return 0;
        return text.length() / 2 + 1;
    }
}
