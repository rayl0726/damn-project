package meet.agent.service.memory;

import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.client.ConnectConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

@Configuration
public class MilvusClientConfig {

    private static final Logger logger = LoggerFactory.getLogger(MilvusClientConfig.class);

    @Value("${milvus.host:localhost}")
    private String host;

    @Value("${milvus.port:19530}")
    private int port;

    /**
     * Milvus 客户端，懒加载。
     * <p>
     * 使用 @Lazy 避免 Spring Boot 启动时立即连接 Milvus。
     * 若 Milvus 未就绪或连接失败，返回 null，上层做降级处理（记忆功能跳过）。
     */
    @Lazy
    @Bean
    public MilvusClientV2 milvusClient() {
        try {
            ConnectConfig connectConfig = ConnectConfig.builder()
                    .uri("http://" + host + ":" + port)
                    .build();
            MilvusClientV2 client = new MilvusClientV2(connectConfig);
            logger.info("Milvus client connected to {}:{}", host, port);
            return client;
        } catch (Exception e) {
            logger.warn("Milvus connection failed ({}:{}), memory features will be disabled. Error: {}", host, port, e.getMessage());
            return null;
        }
    }
}
