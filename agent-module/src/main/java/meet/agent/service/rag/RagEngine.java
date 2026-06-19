package meet.agent.service.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * RAG 引擎：负责文档检索和 Prompt 注入。
 * <p>
 * 核心流程：
 * 1. 接收用户查询
 * 2. 从 Milvus 检索最相关的文档块（Top-K）
 * 3. 按模板格式组装成参考资料文本
 * 4. 返回给上层（MemoryChatService）注入 system prompt
 * <p>
 * 注入模板格式：
 * <pre>
 * 以下是与用户问题相关的参考资料：
 * [1] ...
 * [2] ...
 * 请基于以上资料回答。如果资料不足以回答，请明确说明。
 * </pre>
 */
@Service
public class RagEngine {

    private static final Logger logger = LoggerFactory.getLogger(RagEngine.class);

    @Autowired
    private RagVectorStore ragVectorStore;

    /** 检索返回的最大文档块数量 */
    @Value("${agent.rag.top-k:3}")
    private int topK;

    /** RAG 注入的 prompt 模板 */
    @Value("${agent.rag.prompt-template:以下是与用户问题相关的参考资料：\n{ragContent}\n\n请基于以上资料回答。如果资料不足以回答，请明确说明。}")
    private String ragPromptTemplate;

    /**
     * 检索相关文档并组装成注入文本。
     *
     * @param query 用户查询
     * @return 组装好的参考资料文本，若无相关文档则返回 null
     */
    public String retrieve(String query) {
        if (!ragVectorStore.hasData()) {
            logger.debug("RAG vector store is empty, skip retrieval");
            return null;
        }

        List<String> chunks = ragVectorStore.search(query, topK);
        if (chunks == null || chunks.isEmpty()) {
            logger.debug("RAG retrieved no relevant chunks for query: {}", query);
            return null;
        }

        logger.debug("RAG retrieved {} chunks for query: {}", chunks.size(), query);

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            sb.append("[").append(i + 1).append("] ").append(chunks.get(i)).append("\n\n");
        }

        return ragPromptTemplate.replace("{ragContent}", sb.toString().trim());
    }

    /**
     * 获取检索到的原始 chunk 列表（用于调试）。
     */
    public List<String> retrieveRaw(String query) {
        if (!ragVectorStore.hasData()) {
            return Collections.emptyList();
        }
        return ragVectorStore.search(query, topK);
    }
}
