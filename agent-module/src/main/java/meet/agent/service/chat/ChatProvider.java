package meet.agent.service.chat;

import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Flux;

import java.util.Collections;
import java.util.List;

public interface ChatProvider {

    int getProviderCode();

    String getProviderName();

    default String chat(String userMessage) {
        return chat(userMessage, Collections.emptyList());
    }

    String chat(String userMessage, List<Message> history);

    default Flux<String> stream(String userMessage) {
        return stream(userMessage, Collections.emptyList());
    }

    Flux<String> stream(String userMessage, List<Message> history);
}
