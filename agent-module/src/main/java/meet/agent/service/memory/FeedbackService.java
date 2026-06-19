package meet.agent.service.memory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 用户反馈服务，用于标记低质量记忆。
 * <p>
 * 当前只实现 "thumbs down"（👎）标记：
 * 被标记的内容会存入 Redis Set，后续在组装 prompt 时被过滤掉，
 * 防止低质量记忆（如 AI 错误回答）污染后续多轮对话。
 * <p>
 * key 设计：agent:feedback:down:{sessionId}，value = 消息内容文本（Set 结构去重）
 * TTL：7 天，过期自动清理。
 */
@Service
public class FeedbackService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    private static final String DOWN_KEY_PREFIX = "agent:feedback:down:";
    private static final Duration TTL = Duration.ofDays(7);

    /**
     * 标记一条内容为低质量（thumbs down）。
     *
     * @param sessionId 会话 ID
     * @param content   被标记的消息内容
     */
    public void markDown(String sessionId, String content) {
        String key = DOWN_KEY_PREFIX + sessionId;
        redisTemplate.opsForSet().add(key, content);
        redisTemplate.expire(key, TTL);
    }

    /**
     * 取消 thumbs down 标记（如用户误点）。
     *
     * @param sessionId 会话 ID
     * @param content   被取消标记的消息内容
     */
    public void unmarkDown(String sessionId, String content) {
        String key = DOWN_KEY_PREFIX + sessionId;
        redisTemplate.opsForSet().remove(key, content);
    }

    /**
     * 检查指定 session 的内容是否被标记为 down。
     *
     * @param sessionId 会话 ID
     * @param content   待检查的内容
     * @return true = 已被标记为低质量
     */
    public boolean isDown(String sessionId, String content) {
        String key = DOWN_KEY_PREFIX + sessionId;
        return Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(key, content));
    }

    /**
     * 获取指定 session 所有被标记为 down 的内容。
     */
    public Set<String> getDownContents(String sessionId) {
        String key = DOWN_KEY_PREFIX + sessionId;
        Set<String> result = redisTemplate.opsForSet().members(key);
        return result == null ? Collections.emptySet() : result;
    }

    /**
     * 清空指定 session 的所有反馈标记。
     */
    public void clear(String sessionId) {
        String key = DOWN_KEY_PREFIX + sessionId;
        redisTemplate.delete(key);
    }
}
