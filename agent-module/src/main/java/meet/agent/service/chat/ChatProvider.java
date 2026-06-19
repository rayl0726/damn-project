package meet.agent.service.chat;

import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.tool.ToolCallback;
import reactor.core.publisher.Flux;

import java.util.Collections;
import java.util.List;

/**
 * 多厂商模型统一接口。
 * <p>
 * 支持同步（chat）和流式（stream）两种调用模式，
 * 同时支持传入 {@link ToolCallback} 列表启用工具调用（Function Calling）。
 */
public interface ChatProvider {

    int getProviderCode();

    String getProviderName();

    default String chat(String userMessage) {
        return chat(userMessage, Collections.emptyList());
    }

    String chat(String userMessage, List<Message> history);

    /**
     * 同步对话，支持工具调用。
     *
     * @param userMessage 用户消息
     * @param history     历史消息
     * @param tools       可用工具列表，为空时不启用工具调用
     * @return AI 回复文本
     */
    default String chat(String userMessage, List<Message> history, List<ToolCallback> tools) {
        return chat(userMessage, history);
    }

    default Flux<String> stream(String userMessage) {
        return stream(userMessage, Collections.emptyList());
    }

    Flux<String> stream(String userMessage, List<Message> history);

    /**
     * 流式对话，支持工具调用。
     * <p>
     * 注意：流式输出时若 LLM 触发工具调用，Spring AI 会内部处理工具执行，
     * 最终只把 LLM 基于工具结果生成的文本流式返回给前端。
     *
     * @param userMessage 用户消息
     * @param history     历史消息
     * @param tools       可用工具列表
     * @return Flux<String> 逐字流
     */
    default Flux<String> stream(String userMessage, List<Message> history, List<ToolCallback> tools) {
        return stream(userMessage, history);
    }
}
