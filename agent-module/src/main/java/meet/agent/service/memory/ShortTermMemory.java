package meet.agent.service.memory;

import java.util.List;
import java.util.Map;

/**
 * 短期记忆接口。
 * <p>
 * 短期记忆存储最近的多轮对话内容，特点是：
 * - 读写速度快（毫秒级）
 * - 有容量上限（如 20 条），超限时丢弃旧消息
 * - 有过期时间，冷数据自动清理
 * <p>
 * 当前实现基于 Redis List，未来可切换为其他存储（如本地缓存、Caffeine）。
 */
public interface ShortTermMemory {

    /**
     * 添加一条消息。
     *
     * @param sessionId 会话 ID
     * @param role      角色："user" 或 "assistant"
     * @param content   消息内容
     */
    void addMessage(String sessionId, String role, String content);

    /**
     * 读取最近 N 条消息，按时间正序返回。
     *
     * @param sessionId 会话 ID
     * @param limit     最大条数
     * @return 消息列表，每条包含 role、content、timestamp
     */
    List<Map<String, String>> getMessages(String sessionId, int limit);

    /**
     * 获取当前 session 的消息总数。
     */
    long getMessageCount(String sessionId);

    /**
     * 移除最早的 N 条消息，并返回被移除的内容（用于摘要压缩）。
     *
     * @param sessionId 会话 ID
     * @param count     移除条数
     * @return 被移除的消息列表
     */
    List<Map<String, String>> removeOldestMessages(String sessionId, int count);

    /**
     * 清空该 session 的所有短期记忆。
     */
    void clear(String sessionId);
}
