package meet.agent.controller;

import meet.agent.guardrails.InputValidator;
import meet.agent.guardrails.OutputFilter;
import meet.agent.monitor.MonitorMetrics;
import meet.agent.planner.ReActPlanner;
import meet.agent.planner.ReActResult;
import meet.agent.service.memory.FeedbackService;
import meet.agent.service.memory.MemoryChatService;
import meet.agent.service.prompt.AgentRoleConfig;
import meet.agent.service.rag.DocumentService;
import meet.agent.service.structured.StructuredOutputService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Agent 对外 HTTP 接口。
 */
@RestController
@RequestMapping("/agent")
public class AgentController {

    @Autowired
    private MemoryChatService memoryChatService;

    @Autowired
    private FeedbackService feedbackService;

    @Autowired
    private DocumentService documentService;

    @Autowired
    private StructuredOutputService structuredOutputService;

    @Autowired
    private ReActPlanner reActPlanner;

    @Autowired
    private AgentRoleConfig agentRoleConfig;

    @Autowired
    private InputValidator inputValidator;

    @Autowired
    private OutputFilter outputFilter;

    @Autowired
    private MonitorMetrics monitorMetrics;

    @PostMapping("/chat")
    public Map<String, Object> chat(@RequestBody Map<String, Object> request) {
        long start = System.currentTimeMillis();
        String message = String.valueOf(request.getOrDefault("message", ""));
        int providerCode = 1;
        try {
            providerCode = Integer.parseInt(String.valueOf(request.getOrDefault("provider", 1)));
        } catch (NumberFormatException ignored) {
        }

        // Guardrails: 输入校验
        long guardrailsInputStart = System.currentTimeMillis();
        InputValidator.ValidationResult validation = inputValidator.validate(message);
        monitorMetrics.recordStage("guardrails_input", System.currentTimeMillis() - guardrailsInputStart, validation.isValid());
        if (!validation.isValid()) {
            Map<String, Object> response = new HashMap<>();
            response.put("sessionId", request.getOrDefault("sessionId", ""));
            response.put("provider", providerCode);
            response.put("role", request.getOrDefault("role", "default"));
            response.put("reply", "");
            response.put("error", validation.getReason());
            response.put("blocked", true);
            recordMetrics("chat", providerCode, start, false, true);
            return response;
        }

        String sessionId = String.valueOf(request.getOrDefault("sessionId", ""));
        if (sessionId.isEmpty() || "null".equals(sessionId)) {
            sessionId = UUID.randomUUID().toString();
        }
        String role = String.valueOf(request.getOrDefault("role", "default"));

        String reply;
        boolean success = true;
        try {
            reply = memoryChatService.chat(sessionId, message, providerCode, role);
        } catch (Exception e) {
            success = false;
            reply = "";
        }

        // Guardrails: 输出过滤
        long guardrailsOutputStart = System.currentTimeMillis();
        reply = outputFilter.filter(reply);
        monitorMetrics.recordStage("guardrails_output", System.currentTimeMillis() - guardrailsOutputStart, true);
        if (reply.contains("***")) {
            monitorMetrics.recordOutputFiltered();
        }

        recordMetrics("chat", providerCode, start, success, false);

        Map<String, Object> response = new HashMap<>();
        response.put("sessionId", sessionId);
        response.put("provider", providerCode);
        response.put("role", role);
        response.put("reply", reply);
        if (!success) {
            response.put("error", "服务内部错误");
        }
        return response;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        Map<String, String> response = new HashMap<>();
        response.put("status", "UP");
        return response;
    }

    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @RequestParam("message") String message,
            @RequestParam(name = "sessionId", defaultValue = "") String sessionId,
            @RequestParam(name = "provider", defaultValue = "1") int provider,
            @RequestParam(name = "role", defaultValue = "default") String role) {
        long start = System.currentTimeMillis();

        // Guardrails: 输入校验
        InputValidator.ValidationResult validation = inputValidator.validate(message);
        if (!validation.isValid()) {
            recordMetrics("stream", provider, start, false, true);
            SseEmitter emitter = new SseEmitter();
            try {
                emitter.send(SseEmitter.event().data("[blocked] " + validation.getReason()));
                emitter.complete();
            } catch (IOException e) {
                emitter.completeWithError(e);
            }
            return emitter;
        }

        if (sessionId.isEmpty()) {
            sessionId = UUID.randomUUID().toString();
        }
        SseEmitter emitter = new SseEmitter();

        Flux<String> flux = memoryChatService.stream(sessionId, message, provider, role)
                .map(outputFilter::filter)
                .doFinally(signalType -> {
                    boolean success = signalType != reactor.core.publisher.SignalType.ON_ERROR;
                    recordMetrics("stream", provider, start, success, false);
                });
        flux.subscribe(
                content -> {
                    try {
                        emitter.send(SseEmitter.event().data(content));
                    } catch (IOException e) {
                        emitter.completeWithError(e);
                    }
                },
                emitter::completeWithError,
                emitter::complete
        );

        return emitter;
    }

    /**
     * 用户反馈接口：标记某条 AI 回复的质量。
     *
     * @param request body 包含 sessionId、content（消息内容）、type（"up" 或 "down"）
     * @return 操作结果
     */
    @PostMapping("/feedback")
    public Map<String, Object> feedback(@RequestBody Map<String, Object> request) {
        String sessionId = String.valueOf(request.getOrDefault("sessionId", ""));
        String content = String.valueOf(request.getOrDefault("content", ""));
        String type = String.valueOf(request.getOrDefault("type", ""));

        Map<String, Object> response = new HashMap<>();
        if (sessionId.isEmpty() || content.isEmpty() || type.isEmpty()) {
            response.put("success", false);
            response.put("error", "参数不完整");
            return response;
        }

        if ("down".equals(type)) {
            feedbackService.markDown(sessionId, content);
            response.put("success", true);
            response.put("message", "已标记为低质量记忆，后续将不再注入 prompt");
        } else if ("up".equals(type)) {
            feedbackService.unmarkDown(sessionId, content);
            response.put("success", true);
            response.put("message", "已取消标记");
        } else {
            response.put("success", false);
            response.put("error", "type 只能是 up 或 down");
        }
        return response;
    }

    /**
     * 文档上传接口：接收文本内容，切分后存入 RAG 向量库。
     *
     * @param request body 包含 name（文档名称）和 content（文档文本内容）
     * @return 切分后的 chunk 数量
     */
    @PostMapping("/rag/upload")
    public Map<String, Object> uploadDocument(@RequestBody Map<String, Object> request) {
        String name = String.valueOf(request.getOrDefault("name", "unnamed"));
        String content = String.valueOf(request.getOrDefault("content", ""));

        Map<String, Object> response = new HashMap<>();
        if (content == null || content.trim().isEmpty()) {
            response.put("success", false);
            response.put("error", "文档内容不能为空");
            return response;
        }

        int chunks = documentService.processDocument(name, content);
        response.put("success", true);
        response.put("name", name);
        response.put("chunks", chunks);
        response.put("message", "文档上传成功，切分为 " + chunks + " 个 chunk");
        return response;
    }

    /**
     * 文档文件上传接口：接收 PDF/Word/TXT 等文件，解析文本后切分存入 RAG 向量库。
     *
     * @param file 上传的文件
     * @return 切分后的 chunk 数量
     */
    @PostMapping(value = "/rag/upload/file", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadDocumentFile(@RequestParam("file") org.springframework.web.multipart.MultipartFile file) {
        Map<String, Object> response = new HashMap<>();
        if (file == null || file.isEmpty()) {
            response.put("success", false);
            response.put("error", "上传文件不能为空");
            return response;
        }

        try {
            int chunks = documentService.parseAndProcess(file);
            response.put("success", true);
            response.put("name", file.getOriginalFilename());
            response.put("chunks", chunks);
            response.put("message", "文件上传成功，切分为 " + chunks + " 个 chunk");
        } catch (Exception e) {
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        return response;
    }

    /**
     * M7 结构化输出示例：电影推荐。
     * <p>
     * 用户输入自然语言查询，LLM 返回严格格式的 JSON 电影列表。
     * 用于展示结构化输出（Structured Output）能力。
     *
     * @param request { "query": "推荐3部时间旅行的科幻电影", "provider": 1 }
     * @return { "movies": [{"title":"...","year":2014,"director":"...","reason":"..."}] }
     */
    @PostMapping("/structured/movies")
    public Map<String, Object> recommendMovies(@RequestBody Map<String, Object> request) {
        String query = String.valueOf(request.getOrDefault("query", ""));
        int provider = 1;
        try {
            provider = Integer.parseInt(String.valueOf(request.getOrDefault("provider", 1)));
        } catch (Exception ignored) {
        }
        var movies = structuredOutputService.recommendMovies(query, provider);
        Map<String, Object> response = new HashMap<>();
        response.put("movies", movies);
        return response;
    }

    /**
     * M8 ReAct 规划与推理：多步工具调用循环。
     * <p>
     * 用户输入一个需要多步推理的问题，LLM 自主规划步骤、调用工具、迭代验证。
     * 返回完整的推理链（Thought/Action/Observation）和最终答案。
     * <p>
     * 示例场景："查北京和上海天气，告诉我哪个城市更适合跑步"
     *
     * @param request { "question": "...", "provider": 1, "role": "default" }
     * @return { "success": true, "finalAnswer": "...", "steps": [...] }
     */
    @PostMapping("/react")
    public Map<String, Object> react(@RequestBody Map<String, Object> request) {
        long start = System.currentTimeMillis();
        String question = String.valueOf(request.getOrDefault("question", ""));
        int provider = 1;
        try {
            provider = Integer.parseInt(String.valueOf(request.getOrDefault("provider", 1)));
        } catch (Exception ignored) {
        }

        // Guardrails: 输入校验
        long guardrailsInputStart = System.currentTimeMillis();
        InputValidator.ValidationResult validation = inputValidator.validate(question);
        monitorMetrics.recordStage("guardrails_input", System.currentTimeMillis() - guardrailsInputStart, validation.isValid());
        if (!validation.isValid()) {
            recordMetrics("react", provider, start, false, true);
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("finalAnswer", "");
            response.put("steps", List.of());
            response.put("errorMessage", validation.getReason());
            response.put("blocked", true);
            return response;
        }

        String role = String.valueOf(request.getOrDefault("role", "default"));

        List<String> toolNames = agentRoleConfig.getToolNames(role);
        ReActResult result;
        boolean success = true;
        try {
            result = reActPlanner.execute(question, provider, toolNames);
        } catch (Exception e) {
            success = false;
            result = new ReActResult("推理异常: " + e.getMessage(), List.of(), false);
        }

        // Guardrails: 输出过滤
        long guardrailsOutputStart = System.currentTimeMillis();
        String filteredAnswer = outputFilter.filter(result.getFinalAnswer());
        monitorMetrics.recordStage("guardrails_output", System.currentTimeMillis() - guardrailsOutputStart, true);
        if (filteredAnswer.contains("***")) {
            monitorMetrics.recordOutputFiltered();
        }

        monitorMetrics.recordReactSteps(result.getSteps().size());
        recordMetrics("react", provider, start, success, false);

        Map<String, Object> response = new HashMap<>();
        response.put("success", result.isSuccess() && success);
        response.put("finalAnswer", filteredAnswer);
        response.put("steps", result.getSteps());
        if (!result.isSuccess() || !success) {
            response.put("errorMessage", result.getErrorMessage());
        }
        return response;
    }

    private void recordMetrics(String endpoint, int providerCode, long startMs, boolean success, boolean blocked) {
        long latency = System.currentTimeMillis() - startMs;
        String provider = providerCode == 1 ? "zhipu" : (providerCode == 2 ? "qwen" : "other");
        monitorMetrics.record(endpoint, provider, latency, success, blocked);
    }
}
