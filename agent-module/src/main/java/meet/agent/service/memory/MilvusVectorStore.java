package meet.agent.service.memory;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.common.DataType;
import io.milvus.v2.common.IndexParam;
import io.milvus.v2.service.collection.request.CreateCollectionReq;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.collection.request.LoadCollectionReq;
import io.milvus.v2.service.index.request.CreateIndexReq;
import io.milvus.v2.service.vector.request.DeleteReq;
import io.milvus.v2.service.vector.request.InsertReq;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.request.data.FloatVec;
import io.milvus.v2.service.vector.response.SearchResp;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Milvus 向量数据库实现，负责长期记忆的存储与检索。
 * <p>
 * 每条记忆包含：session_id（归属会话）、content（文本内容）、vector（Embedding 向量）。
 * 支持两种存储模式：
 * - session 级：save()，只在本会话内检索
 * - global 级：saveGlobal()，跨 session 共享（如用户身份摘要）
 */
@Service
public class MilvusVectorStore implements VectorMemoryStore {

    @Autowired(required = false)
    private MilvusClientV2 milvusClient;

    @Autowired
    private EmbeddingService embeddingService;

    @Value("${milvus.collection:agent_memory}")
    private String collectionName;

    @Value("${milvus.dimension:2048}")
    private int dimension;

    /** 相似度阈值，低于此值的检索结果会被过滤，避免低质量记忆污染回答 */
    @Value("${milvus.similarity-threshold:0.7}")
    private float similarityThreshold;

    /** 去重阈值，高于此值视为重复内容，跳过插入 */
    @Value("${milvus.duplicate-threshold:0.95}")
    private float duplicateThreshold;

    private volatile boolean initialized = false;

    /**
     * 懒初始化：首次使用时检查并创建 collection。
     * 避免 Spring Boot 启动时 Milvus 未就绪导致应用无法启动。
     * 若 milvusClient 为 null（连接失败），直接跳过，所有操作降级为空。
     */
    private synchronized void ensureInitialized() {
        if (initialized || milvusClient == null) return;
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
                        .name("session_id")
                        .dataType(DataType.VarChar)
                        .maxLength(64)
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
    }

    /**
     * 保存 session 级记忆。
     * 自动对 content 做 Embedding，然后写入 Milvus。
     * 插入前检查同一 session 内是否已存在高度相似的内容（>0.95），存在则跳过。
     */
    @Override
    public void save(String sessionId, String content) {
        if (milvusClient == null) return;
        ensureInitialized();
        List<Float> vector = embeddingService.embed(content);

        // 去重检查：同一 session 中是否已有几乎相同的内容
        if (isDuplicate(sessionId, vector)) {
            return;
        }

        JsonObject row = new JsonObject();
        row.addProperty("session_id", sessionId);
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
    }

    /**
     * 保存全局记忆（跨 session 共享）。
     * session_id 固定为 "global"，检索时会连同当前 session 一起查。
     * 插入前检查 global 中是否已存在高度相似的内容（>0.95），存在则跳过。
     */
    @Override
    public void saveGlobal(String content) {
        if (milvusClient == null) return;
        ensureInitialized();
        List<Float> vector = embeddingService.embed(content);

        // 去重检查：global 中是否已有几乎相同的内容
        if (isDuplicate("global", vector)) {
            return;
        }

        JsonObject row = new JsonObject();
        row.addProperty("session_id", "global");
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
    }

    /**
     * 检查指定 session 内是否已存在高度相似的向量。
     * 取 Top-1 结果，若相似度超过 duplicateThreshold 则视为重复。
     */
    private boolean isDuplicate(String sessionId, List<Float> vector) {
        try {
            String filter = "session_id == '" + sessionId + "'";
            SearchReq searchReq = SearchReq.builder()
                    .collectionName(collectionName)
                    .data(Collections.singletonList(new FloatVec(vector)))
                    .topK(1)
                    .outputFields(Collections.singletonList("content"))
                    .filter(filter)
                    .build();

            SearchResp resp = milvusClient.search(searchReq);
            for (List<SearchResp.SearchResult> resultList : resp.getSearchResults()) {
                for (SearchResp.SearchResult result : resultList) {
                    if (result.getScore() >= duplicateThreshold) {
                        return true;
                    }
                }
            }
        } catch (Exception e) {
            // 去重检查失败不影响主流程，允许插入
        }
        return false;
    }

    /**
     * 先对 query 做 Embedding，再执行向量检索。
     */
    @Override
    public List<String> search(String sessionId, String query, int topK) {
        if (milvusClient == null) return Collections.emptyList();
        ensureInitialized();
        List<Float> queryVector = embeddingService.embed(query);
        return search(sessionId, queryVector, topK);
    }

    /**
     * 向量检索核心方法。
     * <p>
     * 检索条件同时包含当前 session 和 global，因此用户的跨会话偏好（如身份摘要）也能被召回。
     * 内部 Top-K 先扩大一倍（topK * 2），经相似度阈值过滤后再截断到目标数量，
     * 保证过滤后仍有足够结果。
     *
     * @param sessionId   当前会话 ID
     * @param queryVector 查询向量（已由 EmbeddingService 生成）
     * @param topK        期望返回的最大条数
     * @return 符合相似度阈值的记忆文本列表
     */
    @Override
    public List<String> search(String sessionId, List<Float> queryVector, int topK) {
        // 同时检索当前 session + 全局 global 记忆
        String filter = "session_id == '" + sessionId + "' || session_id == 'global'";

        SearchReq searchReq = SearchReq.builder()
                .collectionName(collectionName)
                .data(Collections.singletonList(new FloatVec(queryVector)))
                .topK(topK * 2)
                .outputFields(Collections.singletonList("content"))
                .filter(filter)
                .build();

        SearchResp resp = milvusClient.search(searchReq);
        List<String> results = new ArrayList<>();

        for (List<SearchResp.SearchResult> resultList : resp.getSearchResults()) {
            for (SearchResp.SearchResult result : resultList) {
                // 过滤低相似度结果，避免无关记忆污染回答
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
     * 按 sessionId 删除该会话的所有向量记录。
     */
    @Override
    public void clear(String sessionId) {
        if (milvusClient == null) return;
        milvusClient.delete(DeleteReq.builder()
                .collectionName(collectionName)
                .filter("session_id == '" + sessionId + "'")
                .build());
    }
}
