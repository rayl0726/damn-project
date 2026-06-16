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

@Service
public class MilvusVectorStore implements VectorMemoryStore {

    @Autowired
    private MilvusClientV2 milvusClient;

    @Autowired
    private EmbeddingService embeddingService;

    @Value("${milvus.collection:agent_memory}")
    private String collectionName;

    @Value("${milvus.dimension:2048}")
    private int dimension;

    @Value("${milvus.similarity-threshold:0.7}")
    private float similarityThreshold;

    @PostConstruct
    public void init() {
        boolean exists = milvusClient.hasCollection(
                HasCollectionReq.builder().collectionName(collectionName).build()
        );
        if (!exists) {
            createCollection();
        }
        milvusClient.loadCollection(
                LoadCollectionReq.builder().collectionName(collectionName).build()
        );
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

    @Override
    public void save(String sessionId, String content) {
        List<Float> vector = embeddingService.embed(content);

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

    @Override
    public List<String> search(String sessionId, String query, int topK) {
        List<Float> queryVector = embeddingService.embed(query);
        return search(sessionId, queryVector, topK);
    }

    @Override
    public List<String> search(String sessionId, List<Float> queryVector, int topK) {
        SearchReq searchReq = SearchReq.builder()
                .collectionName(collectionName)
                .data(Collections.singletonList(new FloatVec(queryVector)))
                .topK(topK)
                .outputFields(Collections.singletonList("content"))
                .filter("session_id == '" + sessionId + "'")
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
        return results;
    }

    @Override
    public void clear(String sessionId) {
        milvusClient.delete(DeleteReq.builder()
                .collectionName(collectionName)
                .filter("session_id == '" + sessionId + "'")
                .build());
    }
}
