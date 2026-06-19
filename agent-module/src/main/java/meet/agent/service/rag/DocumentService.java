package meet.agent.service.rag;

import org.apache.tika.Tika;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.sax.BodyContentHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 文档服务：负责接收原始文本、切分 chunk、存入 RAG 向量库。
 * <p>
 * 切分策略：重叠滑动窗口。chunkSize=512 字符，overlap=100 字符。
 * 与 LLM 上下文对齐（按字符近似 token），通过重叠减少边界信息丢失。
 * <p>
 * 生产环境中 chunkSize 应按 token 计算（需引入 tokenizer 库），
 * 当前 demo 按字符估算：1 个中文字 ≈ 1 token，1 个英文单词 ≈ 1.3 token。
 */
@Service
public class DocumentService {

    private static final Logger logger = LoggerFactory.getLogger(DocumentService.class);

    @Autowired
    private RagVectorStore ragVectorStore;

    /** 单个 chunk 的最大字符数 */
    private static final int CHUNK_SIZE = 512;

    /** 相邻 chunk 之间的重叠字符数 */
    private static final int OVERLAP = 100;

    /**
     * 处理文档：切分 + 向量化 + 存储。
     *
     * @param docName 文档名称（用于日志和追溯）
     * @param content 文档原始文本内容
     * @return 切分后的 chunk 数量
     */
    public int processDocument(String docName, String content) {
        if (content == null || content.trim().isEmpty()) {
            logger.warn("文档 [{}] 内容为空，跳过处理", docName);
            return 0;
        }

        List<String> chunks = splitText(content);
        logger.info("文档 [{}] 切分为 {} 个 chunk", docName, chunks.size());

        for (int i = 0; i < chunks.size(); i++) {
            String chunk = chunks.get(i);
            // 存储时带上文档名和序号，方便追溯
            String metadata = "[" + docName + " #" + (i + 1) + "/" + chunks.size() + "] ";
            ragVectorStore.save(metadata + chunk);
        }

        return chunks.size();
    }

    /**
     * 重叠滑动窗口切分。
     * <p>
     * 1. 先按段落（\n\n）粗分，保持语义边界
     * 2. 段落过长则按句子（。！？.!?）切分
     * 3. 句子仍过长则按固定长度切分，保证不超过 CHUNK_SIZE
     * 4. 相邻 chunk 保留 OVERLAP 重叠，减少边界信息丢失
     */
    List<String> splitText(String text) {
        List<String> chunks = new ArrayList<>();

        // 第一步：按段落粗分
        String[] paragraphs = text.split("\n\n+");

        StringBuilder buffer = new StringBuilder();
        for (String paragraph : paragraphs) {
            paragraph = paragraph.trim();
            if (paragraph.isEmpty()) {
                continue;
            }

            // 如果单个段落就超过 chunkSize，先把它切成句子
            if (paragraph.length() > CHUNK_SIZE) {
                // 先把 buffer 中的内容刷出去
                flushBuffer(buffer, chunks);
                splitParagraph(paragraph, chunks);
            } else {
                // 尝试追加到 buffer
                if (buffer.length() + paragraph.length() + 2 > CHUNK_SIZE) {
                    flushBuffer(buffer, chunks);
                }
                if (buffer.length() > 0) {
                    buffer.append("\n\n");
                }
                buffer.append(paragraph);
            }
        }
        // 最后刷一次 buffer
        flushBuffer(buffer, chunks);

        return chunks;
    }

    /**
     * 把 buffer 中的内容作为一个 chunk 输出，保留重叠区给下一个 chunk。
     */
    private void flushBuffer(StringBuilder buffer, List<String> chunks) {
        if (buffer.length() == 0) {
            return;
        }
        String chunk = buffer.toString().trim();
        if (!chunk.isEmpty()) {
            chunks.add(chunk);
        }

        // 保留尾部 overlap 字符到下一个 buffer
        if (buffer.length() > OVERLAP) {
            String overlap = buffer.substring(buffer.length() - OVERLAP);
            buffer.setLength(0);
            buffer.append(overlap);
        } else {
            buffer.setLength(0);
        }
    }

    /**
     * 切分超长段落：先按句子，再按固定长度。
     */
    private void splitParagraph(String paragraph, List<String> chunks) {
        // 按句子切分（中英文标点）
        String[] sentences = paragraph.split("(?<=[。！？.!?])");
        StringBuilder buffer = new StringBuilder();

        for (String sentence : sentences) {
            sentence = sentence.trim();
            if (sentence.isEmpty()) {
                continue;
            }

            if (sentence.length() > CHUNK_SIZE) {
                // 句子还超长，按固定长度硬切
                flushBuffer(buffer, chunks);
                for (int i = 0; i < sentence.length(); i += CHUNK_SIZE - OVERLAP) {
                    int end = Math.min(i + CHUNK_SIZE, sentence.length());
                    String sub = sentence.substring(i, end).trim();
                    if (!sub.isEmpty()) {
                        chunks.add(sub);
                    }
                }
            } else {
                if (buffer.length() + sentence.length() + 1 > CHUNK_SIZE) {
                    flushBuffer(buffer, chunks);
                }
                if (buffer.length() > 0) {
                    buffer.append(" ");
                }
                buffer.append(sentence);
            }
        }
        flushBuffer(buffer, chunks);
    }

    /**
     * 解析上传文件（PDF/Word/TXT 等），提取文本后切分存入 RAG 向量库。
     *
     * @param file 上传的文件
     * @return 切分后的 chunk 数量
     */
    public int parseAndProcess(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            logger.warn("上传文件为空，跳过处理");
            return 0;
        }

        String originalName = file.getOriginalFilename();
        String docName = originalName != null ? originalName : "unnamed";

        try (InputStream inputStream = file.getInputStream()) {
            String content = extractText(inputStream);
            if (content == null || content.trim().isEmpty()) {
                logger.warn("文件 [{}] 未提取到文本内容", docName);
                return 0;
            }
            return processDocument(docName, content);
        } catch (Exception e) {
            logger.error("文件 [{}] 解析失败", docName, e);
            throw new RuntimeException("文档解析失败: " + e.getMessage());
        }
    }

    /**
     * 使用 Apache Tika 从输入流中提取纯文本。
     * 支持 PDF、Word、Excel、PPT、TXT、HTML 等常见格式。
     */
    private String extractText(InputStream inputStream) throws Exception {
        AutoDetectParser parser = new AutoDetectParser();
        BodyContentHandler handler = new BodyContentHandler(-1);
        Metadata metadata = new Metadata();
        ParseContext context = new ParseContext();
        parser.parse(inputStream, handler, metadata, context);
        return handler.toString();
    }
}
