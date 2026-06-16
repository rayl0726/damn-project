package meet.agent.service.memory;

import java.util.List;

public interface VectorMemoryStore {

    void save(String sessionId, String content);

    List<String> search(String sessionId, String query, int topK);

    List<String> search(String sessionId, List<Float> queryVector, int topK);

    void clear(String sessionId);
}
