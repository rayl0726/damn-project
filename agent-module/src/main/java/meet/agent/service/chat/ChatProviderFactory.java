package meet.agent.service.chat;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class ChatProviderFactory {

    @Autowired
    private List<ChatProvider> providers;

    private Map<Integer, ChatProvider> providerMap;

    @PostConstruct
    public void init() {
        providerMap = providers.stream()
                .collect(Collectors.toMap(ChatProvider::getProviderCode, p -> p));
    }

    public ChatProvider getProvider(int providerCode) {
        ChatProvider provider = providerMap.get(providerCode);
        if (provider == null) {
            throw new IllegalArgumentException(
                    "不支持的 provider: " + providerCode + "，当前仅支持 " + providerMap.keySet());
        }
        return provider;
    }
}
