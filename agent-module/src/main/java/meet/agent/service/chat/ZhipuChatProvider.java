package meet.agent.service.chat;

import jakarta.annotation.PostConstruct;
import meet.agent.monitor.MonitorMetrics;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * 智谱 GLM-4 模型提供商。
 * <p>
 * 基于 Spring AI OpenAI 兼容接口接入，支持同步、流式及工具调用（Function Calling）。
 */
@Service
public class ZhipuChatProvider implements ChatProvider {

    @Value("${zhipu.api-key:}")
    private String apiKey;

    @Value("${zhipu.base-url:https://open.bigmodel.cn/api/paas/v4}")
    private String baseUrl;

    @Value("${zhipu.model:glm-4-flash}")
    private String model;

    private ChatClient chatClient;

    @Autowired
    private MonitorMetrics monitorMetrics;

    @PostConstruct
    public void init() {
        if (apiKey == null || apiKey.isEmpty()) {
            return;
        }
        OpenAiApi api = OpenAiApi.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .completionsPath("/chat/completions")
                .build();

        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(model)
                .temperature(0.7)
                .build();

        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(options)
                .build();

        this.chatClient = ChatClient.create(chatModel);
    }

    @Override
    public int getProviderCode() {
        return 1;
    }

    @Override
    public String getProviderName() {
        return "智谱";
    }

    @Override
    public String chat(String userMessage) {
        if (apiKey == null || apiKey.isEmpty()) {
            return "错误：未配置 " + getProviderName() + " 的 api-key，请在 application.yml 中设置";
        }
        long t0 = System.currentTimeMillis();
        boolean success = true;
        try {
            return chatClient.prompt()
                    .user(userMessage)
                    .call()
                    .content();
        } catch (Exception e) {
            success = false;
            throw e;
        } finally {
            monitorMetrics.recordLlmCall("zhipu", "chat", System.currentTimeMillis() - t0, success);
        }
    }

    @Override
    public String chat(String userMessage, List<Message> history) {
        if (apiKey == null || apiKey.isEmpty() || chatClient == null) {
            return "错误：未配置 " + getProviderName() + " 的 api-key，请在 application.yml 中设置";
        }
        long t0 = System.currentTimeMillis();
        boolean success = true;
        try {
            var prompt = chatClient.prompt().messages(history);
            if (userMessage != null && !userMessage.isBlank()) {
                prompt.user(userMessage);
            }
            return prompt.call().content();
        } catch (Exception e) {
            success = false;
            throw e;
        } finally {
            monitorMetrics.recordLlmCall("zhipu", "chat", System.currentTimeMillis() - t0, success);
        }
    }

    @Override
    public String chat(String userMessage, List<Message> history, List<ToolCallback> tools) {
        if (apiKey == null || apiKey.isEmpty() || chatClient == null) {
            return "错误：未配置 " + getProviderName() + " 的 api-key，请在 application.yml 中设置";
        }
        long t0 = System.currentTimeMillis();
        boolean success = true;
        try {
            var prompt = chatClient.prompt().messages(history);
            if (userMessage != null && !userMessage.isBlank()) {
                prompt.user(userMessage);
            }
            if (tools != null && !tools.isEmpty()) {
                prompt.toolCallbacks(tools.toArray(new ToolCallback[0]));
            }
            return prompt.call().content();
        } catch (Exception e) {
            success = false;
            throw e;
        } finally {
            monitorMetrics.recordLlmCall("zhipu", "chat", System.currentTimeMillis() - t0, success);
        }
    }

    @Override
    public Flux<String> stream(String userMessage) {
        if (apiKey == null || apiKey.isEmpty() || chatClient == null) {
            return Flux.just("错误：未配置 " + getProviderName() + " 的 api-key，请在 application.yml 中设置");
        }
        long t0 = System.currentTimeMillis();
        return chatClient.prompt()
                .user(userMessage)
                .stream()
                .content()
                .doFinally(s -> monitorMetrics.recordLlmCall("zhipu", "stream", System.currentTimeMillis() - t0, s != reactor.core.publisher.SignalType.ON_ERROR));
    }

    @Override
    public Flux<String> stream(String userMessage, List<Message> history) {
        if (apiKey == null || apiKey.isEmpty() || chatClient == null) {
            return Flux.just("错误：未配置 " + getProviderName() + " 的 api-key，请在 application.yml 中设置");
        }
        long t0 = System.currentTimeMillis();
        return chatClient.prompt()
                .messages(history)
                .user(userMessage)
                .stream()
                .content()
                .doFinally(s -> monitorMetrics.recordLlmCall("zhipu", "stream", System.currentTimeMillis() - t0, s != reactor.core.publisher.SignalType.ON_ERROR));
    }

    @Override
    public Flux<String> stream(String userMessage, List<Message> history, List<ToolCallback> tools) {
        if (apiKey == null || apiKey.isEmpty() || chatClient == null) {
            return Flux.just("错误：未配置 " + getProviderName() + " 的 api-key，请在 application.yml 中设置");
        }
        long t0 = System.currentTimeMillis();
        var prompt = chatClient.prompt()
                .messages(history)
                .user(userMessage);
        if (tools != null && !tools.isEmpty()) {
            prompt.toolCallbacks(tools.toArray(new ToolCallback[0]));
        }
        return prompt.stream().content()
                .doFinally(s -> monitorMetrics.recordLlmCall("zhipu", "stream", System.currentTimeMillis() - t0, s != reactor.core.publisher.SignalType.ON_ERROR));
    }
}
