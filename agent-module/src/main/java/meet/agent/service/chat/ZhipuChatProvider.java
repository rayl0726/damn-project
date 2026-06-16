package meet.agent.service.chat;

import jakarta.annotation.PostConstruct;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.List;

@Service
public class ZhipuChatProvider implements ChatProvider {

    @Value("${zhipu.api-key:}")
    private String apiKey;

    @Value("${zhipu.base-url:https://open.bigmodel.cn/api/paas/v4}")
    private String baseUrl;

    @Value("${zhipu.model:glm-4-flash}")
    private String model;

    private ChatClient chatClient;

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
        return chatClient.prompt()
                .user(userMessage)
                .call()
                .content();
    }

    @Override
    public String chat(String userMessage, List<Message> history) {
        if (apiKey == null || apiKey.isEmpty() || chatClient == null) {
            return "错误：未配置 " + getProviderName() + " 的 api-key，请在 application.yml 中设置";
        }
        return chatClient.prompt()
                .messages(history)
                .user(userMessage)
                .call()
                .content();
    }

    @Override
    public Flux<String> stream(String userMessage) {
        if (apiKey == null || apiKey.isEmpty() || chatClient == null) {
            return Flux.just("错误：未配置 " + getProviderName() + " 的 api-key，请在 application.yml 中设置");
        }
        return chatClient.prompt()
                .user(userMessage)
                .stream()
                .content();
    }

    @Override
    public Flux<String> stream(String userMessage, List<Message> history) {
        if (apiKey == null || apiKey.isEmpty() || chatClient == null) {
            return Flux.just("错误：未配置 " + getProviderName() + " 的 api-key，请在 application.yml 中设置");
        }
        return chatClient.prompt()
                .messages(history)
                .user(userMessage)
                .stream()
                .content();
    }
}
