package meet.agent.service.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;

@Service
public class RedisShortTermMemory implements ShortTermMemory {

    @Autowired
    private StringRedisTemplate redisTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final String KEY_PREFIX = "agent:session:";
    private static final int MAX_MESSAGES = 20;
    private static final Duration TTL = Duration.ofHours(24);

    @Override
    public void addMessage(String sessionId, String role, String content) {
        String key = KEY_PREFIX + sessionId;
        try {
            Map<String, String> message = new LinkedHashMap<>();
            message.put("role", role);
            message.put("content", content);
            message.put("timestamp", String.valueOf(System.currentTimeMillis()));
            String json = objectMapper.writeValueAsString(message);

            redisTemplate.opsForList().leftPush(key, json);
            redisTemplate.opsForList().trim(key, 0, MAX_MESSAGES - 1);
            redisTemplate.expire(key, TTL);
        } catch (Exception e) {
            throw new RuntimeException("Failed to add message to Redis", e);
        }
    }

    @Override
    public List<Map<String, String>> getMessages(String sessionId, int limit) {
        String key = KEY_PREFIX + sessionId;
        List<String> jsonList = redisTemplate.opsForList().range(key, 0, limit - 1);
        if (jsonList == null || jsonList.isEmpty()) {
            return Collections.emptyList();
        }

        Collections.reverse(jsonList);

        List<Map<String, String>> messages = new ArrayList<>();
        for (String json : jsonList) {
            try {
                Map<String, String> message = objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
                messages.add(message);
            } catch (Exception e) {
                // skip invalid entries
            }
        }
        return messages;
    }

    @Override
    public void clear(String sessionId) {
        String key = KEY_PREFIX + sessionId;
        redisTemplate.delete(key);
    }
}
