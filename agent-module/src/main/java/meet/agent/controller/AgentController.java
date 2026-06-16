package meet.agent.controller;

import meet.agent.service.memory.MemoryChatService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/agent")
public class AgentController {

    @Autowired
    private MemoryChatService memoryChatService;

    @PostMapping("/chat")
    public Map<String, Object> chat(@RequestBody Map<String, Object> request) {
        String message = String.valueOf(request.getOrDefault("message", ""));
        String sessionId = String.valueOf(request.getOrDefault("sessionId", ""));
        if (sessionId.isEmpty() || "null".equals(sessionId)) {
            sessionId = UUID.randomUUID().toString();
        }
        int provider = 1;
        try {
            provider = Integer.parseInt(String.valueOf(request.getOrDefault("provider", 1)));
        } catch (NumberFormatException ignored) {
        }

        String reply = memoryChatService.chat(sessionId, message, provider);

        Map<String, Object> response = new HashMap<>();
        response.put("sessionId", sessionId);
        response.put("provider", provider);
        response.put("reply", reply);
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
            @RequestParam(name = "provider", defaultValue = "1") int provider) {
        if (sessionId.isEmpty()) {
            sessionId = UUID.randomUUID().toString();
        }
        SseEmitter emitter = new SseEmitter();

        Flux<String> flux = memoryChatService.stream(sessionId, message, provider);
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
}
