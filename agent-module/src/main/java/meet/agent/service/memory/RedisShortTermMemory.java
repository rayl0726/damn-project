package meet.agent.service.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Redis 短期记忆实现，带本地降级缓存。
 * <p>
 * 使用 Redis List 存储每个 session 的最近消息，天然支持 FIFO 和容量限制。
 * 当 Redis 不可用时，自动降级到内存中的 ConcurrentHashMap，保证对话不中断。
 * <p>
 * 数据结构：
 * - Redis：key = "agent:session:{sessionId}"，value = JSON 字符串列表
 * - 本地缓存：ConcurrentHashMap&lt;sessionId, List&lt;message&gt;&gt;
 * 最大保留 20 条，过期时间 24 小时（仅 Redis 生效）。
 */
@Service
public class RedisShortTermMemory implements ShortTermMemory {

    private static final Logger logger = LoggerFactory.getLogger(RedisShortTermMemory.class);

    @Autowired
    private StringRedisTemplate redisTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /** Redis key 前缀，便于统一管理和排查 */
    private static final String KEY_PREFIX = "agent:session:";

    /** 单 session 最大消息条数，超过时自动丢弃旧消息 */
    private static final int MAX_MESSAGES = 20;

    /** 每条 session 数据的过期时间（仅 Redis 生效） */
    private static final Duration TTL = Duration.ofHours(24);

    /** 本地降级缓存：Redis 故障时临时接管 */
    private final ConcurrentHashMap<String, List<Map<String, String>>> localCache = new ConcurrentHashMap<>();

    /** Redis 可用状态标记，异常后置为 false，后续请求直接走本地缓存 */
    private volatile boolean redisAvailable = true;

    /**
     * 添加一条消息。
     * <p>
     * 优先写入 Redis，Redis 异常时降级到本地缓存，保证对话不中断。
     */
    @Override
    public void addMessage(String sessionId, String role, String content) {
        Map<String, String> message = new LinkedHashMap<>();
        message.put("role", role);
        message.put("content", content);
        message.put("timestamp", String.valueOf(System.currentTimeMillis()));

        if (redisAvailable) {
            try {
                String key = KEY_PREFIX + sessionId;
                String json = objectMapper.writeValueAsString(message);
                redisTemplate.opsForList().leftPush(key, json);
                redisTemplate.opsForList().trim(key, 0, MAX_MESSAGES - 1);
                redisTemplate.expire(key, TTL);

                // 同步备份到本地缓存，保持双写一致
                localCache.computeIfAbsent(sessionId, k -> new ArrayList<>());
                List<Map<String, String>> list = localCache.get(sessionId);
                list.add(message);
                if (list.size() > MAX_MESSAGES) {
                    list.remove(0);
                }
                return;
            } catch (Exception e) {
                redisAvailable = false;
                logger.warn("Redis unavailable, falling back to local cache: {}", e.getMessage());
            }
        }

        // 降级到本地缓存
        localCache.computeIfAbsent(sessionId, k -> new ArrayList<>());
        List<Map<String, String>> list = localCache.get(sessionId);
        list.add(message);
        if (list.size() > MAX_MESSAGES) {
            list.remove(0);
        }
    }

    /**
     * 读取最近 N 条消息，按时间正序返回（旧 → 新）。
     * <p>
     * Redis 正常时从 Redis 读，异常时从本地缓存读。
     */
    @Override
    public List<Map<String, String>> getMessages(String sessionId, int limit) {
        if (redisAvailable) {
            try {
                String key = KEY_PREFIX + sessionId;
                List<String> jsonList = redisTemplate.opsForList().range(key, 0, limit - 1);
                if (jsonList != null && !jsonList.isEmpty()) {
                    Collections.reverse(jsonList);
                    List<Map<String, String>> messages = new ArrayList<>();
                    for (String json : jsonList) {
                        try {
                            Map<String, String> msg = objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
                            messages.add(msg);
                        } catch (Exception e) {
                            // skip invalid entries
                        }
                    }
                    return messages;
                }
            } catch (Exception e) {
                redisAvailable = false;
                logger.warn("Redis read failed, using local cache: {}", e.getMessage());
            }
        }

        // 降级到本地缓存
        List<Map<String, String>> list = localCache.getOrDefault(sessionId, Collections.emptyList());
        if (list.size() <= limit) {
            return new ArrayList<>(list);
        }
        return new ArrayList<>(list.subList(list.size() - limit, list.size()));
    }

    /**
     * 获取当前 session 的消息总数。
     */
    @Override
    public long getMessageCount(String sessionId) {
        if (redisAvailable) {
            try {
                String key = KEY_PREFIX + sessionId;
                Long size = redisTemplate.opsForList().size(key);
                return size == null ? 0 : size;
            } catch (Exception e) {
                redisAvailable = false;
                logger.warn("Redis count failed, using local cache: {}", e.getMessage());
            }
        }
        return localCache.getOrDefault(sessionId, Collections.emptyList()).size();
    }

    /**
     * 移除最早的 N 条消息（用于摘要压缩）。
     * <p>
     * Redis 正常时从 Redis 尾部取最早消息，异常时从本地缓存头部取。
     */
    @Override
    public List<Map<String, String>> removeOldestMessages(String sessionId, int count) {
        if (redisAvailable) {
            try {
                String key = KEY_PREFIX + sessionId;
                List<String> jsonList = redisTemplate.opsForList().range(key, -count, -1);
                if (jsonList != null && !jsonList.isEmpty()) {
                    List<Map<String, String>> messages = new ArrayList<>();
                    for (String json : jsonList) {
                        try {
                            Map<String, String> msg = objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
                            messages.add(msg);
                        } catch (Exception e) {
                            // skip invalid entries
                        }
                    }
                    for (int i = 0; i < jsonList.size(); i++) {
                        redisTemplate.opsForList().remove(key, 1, jsonList.get(i));
                    }
                    redisTemplate.expire(key, TTL);
                    return messages;
                }
            } catch (Exception e) {
                redisAvailable = false;
                logger.warn("Redis remove failed, using local cache: {}", e.getMessage());
            }
        }

        // 降级到本地缓存：本地缓存按时间正序存储，头部是最早的
        List<Map<String, String>> list = localCache.get(sessionId);
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        int removeCount = Math.min(count, list.size());
        List<Map<String, String>> removed = new ArrayList<>(list.subList(0, removeCount));
        for (int i = 0; i < removeCount; i++) {
            list.remove(0);
        }
        return removed;
    }

    /**
     * 清空指定 session 的所有短期记忆（Redis + 本地缓存）。
     */
    @Override
    public void clear(String sessionId) {
        String key = KEY_PREFIX + sessionId;
        try {
            redisTemplate.delete(key);
        } catch (Exception e) {
            logger.warn("Redis clear failed: {}", e.getMessage());
        }
        localCache.remove(sessionId);
    }
}
