package meet.agent.service.memory;

import java.util.List;
import java.util.Map;

public interface ShortTermMemory {

    void addMessage(String sessionId, String role, String content);

    List<Map<String, String>> getMessages(String sessionId, int limit);

    void clear(String sessionId);
}
