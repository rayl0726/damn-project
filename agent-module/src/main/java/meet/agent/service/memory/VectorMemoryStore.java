package meet.agent.service.memory;

import java.util.List;

/**
 * 向量长期记忆接口。
 * <p>
 * 长期记忆基于向量数据库（Milvus），通过语义相似度检索，特点：
 * - 容量大，无固定条数上限
 * - 检索基于语义相似度而非时间顺序
 * - 支持跨 session 共享（global 记忆）
 * <p>
 * 所有文本在存入前都会经过 Embedding 服务转成向量。
 */
public interface VectorMemoryStore {

    /**
     * 保存 session 级记忆。检索时只在同 session 内查找（外加 global）。
     *
     * @param sessionId 会话 ID
     * @param content   文本内容
     */
    void save(String sessionId, String content);

    /**
     * 保存全局记忆。检索时所有 session 都能召回，用于存储用户身份、偏好等跨会话信息。
     *
     * @param content 文本内容
     */
    void saveGlobal(String content);

    /**
     * 语义检索：先对 query 做 Embedding，再查向量库。
     *
     * @param sessionId 当前会话 ID（用于过滤 session + global）
     * @param query     用户查询文本
     * @param topK      返回最大条数
     * @return 符合相似度阈值的记忆文本列表
     */
    List<String> search(String sessionId, String query, int topK);

    /**
     * 语义检索（直接传入向量，供内部复用）。
     *
     * @param sessionId   当前会话 ID
     * @param queryVector 查询向量
     * @param topK        返回最大条数
     * @return 符合相似度阈值的记忆文本列表
     */
    List<String> search(String sessionId, List<Float> queryVector, int topK);

    /**
     * 删除指定 session 的所有向量记录。
     */
    void clear(String sessionId);
}
