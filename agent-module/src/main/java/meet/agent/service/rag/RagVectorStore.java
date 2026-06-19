package meet.agent.service.rag;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.common.DataType;
import io.milvus.v2.common.IndexParam;
import io.milvus.v2.service.collection.request.CreateCollectionReq;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.collection.request.LoadCollectionReq;
import io.milvus.v2.service.index.request.CreateIndexReq;
import io.milvus.v2.service.vector.request.InsertReq;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.request.data.FloatVec;
import io.milvus.v2.service.vector.response.SearchResp;
import jakarta.annotation.PostConstruct;
import meet.agent.service.memory.EmbeddingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * RAG 专用向量存储，与长期记忆 collection 物理隔离。
 * <p>
 * 存储结构：id(auto) + content(文本块) + vector(Embedding)
 * 与 {@link meet.agent.service.memory.MilvusVectorStore} 的区别：
 * - collection 名不同（agent_rag vs agent_memory）
 * - 无 session_id 字段（RAG 文档全局共享，不按会话隔离）
 * - 检索时全局搜索，不按 session 过滤
 */
@Service
public class RagVectorStore {

    private static final Logger logger = LoggerFactory.getLogger(RagVectorStore.class);

    @Autowired(required = false)
    private MilvusClientV2 milvusClient;

    @Autowired
    private EmbeddingService embeddingService;

    @Value("${milvus.rag.collection:agent_rag}")
    private String collectionName;

    @Value("${milvus.dimension:2048}")
    private int dimension;

    /** 相似度阈值，低于此值的结果丢弃 */
    @Value("${milvus.rag.similarity-threshold:0.65}")
    private float similarityThreshold;

    private volatile boolean initialized = false;

    /**
     * 懒初始化：首次使用时检查并创建 RAG collection。
     * 避免 Spring Boot 启动时 Milvus 未就绪导致应用无法启动。
     */
    private synchronized void ensureInitialized() {
        if (initialized || milvusClient == null) return;
        try {
            boolean exists = milvusClient.hasCollection(
                    HasCollectionReq.builder().collectionName(collectionName).build()
            );
            if (!exists) {
                createCollection();
            }
            milvusClient.loadCollection(
                    LoadCollectionReq.builder().collectionName(collectionName).build()
            );
            initialized = true;
            logger.info("RAG vector store initialized, collection: {}", collectionName);
        } catch (Exception e) {
            logger.error("Failed to initialize RAG vector store", e);
            throw new RuntimeException("Milvus RAG 初始化失败", e);
        }
    }

    private void createCollection() {
        List<CreateCollectionReq.FieldSchema> fields = Arrays.asList(
                CreateCollectionReq.FieldSchema.builder()
                        .name("id")
                        .dataType(DataType.Int64)
                        .isPrimaryKey(true)
                        .autoID(true)
                        .build(),
                CreateCollectionReq.FieldSchema.builder()
                        .name("content")
                        .dataType(DataType.VarChar)
                        .maxLength(65535)
                        .build(),
                CreateCollectionReq.FieldSchema.builder()
                        .name("vector")
                        .dataType(DataType.FloatVector)
                        .dimension(dimension)
                        .build()
        );

        CreateCollectionReq.CollectionSchema schema = CreateCollectionReq.CollectionSchema.builder()
                .fieldSchemaList(fields)
                .build();

        milvusClient.createCollection(CreateCollectionReq.builder()
                .collectionName(collectionName)
                .collectionSchema(schema)
                .build());

        Map<String, Object> extraParams = new HashMap<>();
        extraParams.put("M", 16);
        extraParams.put("efConstruction", 200);

        IndexParam indexParam = IndexParam.builder()
                .fieldName("vector")
                .indexType(IndexParam.IndexType.HNSW)
                .metricType(IndexParam.MetricType.COSINE)
                .extraParams(extraParams)
                .build();

        milvusClient.createIndex(CreateIndexReq.builder()
                .collectionName(collectionName)
                .indexParams(Collections.singletonList(indexParam))
                .build());

        logger.info("Created RAG collection: {}", collectionName);
    }

    /**
     * 保存文档 chunk 到 RAG 向量库。
     *
     * @param content 文本块内容
     */
    public void save(String content) {
        if (milvusClient == null) return;
        ensureInitialized();
        try {
            List<Float> vector = embeddingService.embed(content);

            JsonObject row = new JsonObject();
            row.addProperty("content", content);

            JsonArray vectorArray = new JsonArray();
            for (Float f : vector) {
                vectorArray.add(f);
            }
            row.add("vector", vectorArray);

            milvusClient.insert(InsertReq.builder()
                    .collectionName(collectionName)
                    .data(Collections.singletonList(row))
                    .build());
        } catch (Exception e) {
            logger.error("Failed to save RAG chunk", e);
        }
    }

    /**
     * 根据查询文本检索最相关的文档块。
     *
     * @param query 用户查询
     * @param topK  返回条数
     * @return 相关文档块列表
     */
    public List<String> search(String query, int topK) {
        if (milvusClient == null) return Collections.emptyList();
        ensureInitialized();
        try {
            List<Float> queryVector = embeddingService.embed(query);
            return search(queryVector, topK);
        } catch (Exception e) {
            logger.error("Failed to search RAG", e);
            return Collections.emptyList();
        }
    }

    /**
     * 向量检索核心方法，全局搜索（不按 session 过滤）。
     */
    public List<String> search(List<Float> queryVector, int topK) {
        SearchReq searchReq = SearchReq.builder()
                .collectionName(collectionName)
                .data(Collections.singletonList(new FloatVec(queryVector)))
                .topK(topK * 2)
                .outputFields(Collections.singletonList("content"))
                .build();

        SearchResp resp = milvusClient.search(searchReq);
        List<String> results = new ArrayList<>();

        for (List<SearchResp.SearchResult> resultList : resp.getSearchResults()) {
            for (SearchResp.SearchResult result : resultList) {
                if (result.getScore() < similarityThreshold) {
                    continue;
                }
                Object content = result.getEntity().get("content");
                if (content != null) {
                    results.add(content.toString());
                }
            }
        }
        return results.size() > topK ? results.subList(0, topK) : results;
    }

    /**
     * 当前 RAG 库中是否有数据。
     */
    public boolean hasData() {
        if (milvusClient == null) return false;
        try {
            SearchReq searchReq = SearchReq.builder()
                    .collectionName(collectionName)
                    .data(Collections.singletonList(new FloatVec(new ArrayList<>(Collections.nCopies(dimension, 0.0f)))))
                    .topK(1)
                    .outputFields(Collections.singletonList("content"))
                    .build();
            SearchResp resp = milvusClient.search(searchReq);
            for (List<SearchResp.SearchResult> resultList : resp.getSearchResults()) {
                if (!resultList.isEmpty()) {
                    return true;
                }
            }
        } catch (Exception e) {
            logger.warn("Failed to check RAG data existence", e);
        }
        return false;
    }
}
