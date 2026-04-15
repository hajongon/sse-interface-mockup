package com.example.inference.sse;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@Component
public class EmitterRegistry {

    // Active SSE connections keyed by the inference job id.
    private final Map<String, SseEmitter> emitters = new ConcurrentHashMap<>();

    public SseEmitter register(String jobId) {
        // An infinite timeout is acceptable here because terminal events explicitly complete the stream.
        SseEmitter emitter = new SseEmitter(0L);
        emitters.put(jobId, emitter);
        emitter.onCompletion(() -> remove(jobId));
        emitter.onTimeout(() -> remove(jobId));
        emitter.onError(error -> remove(jobId));
        return emitter;
    }

    public void send(String jobId, String eventName, Object payload) {
        SseEmitter emitter = emitters.get(jobId);
        if (emitter == null) {
            // The browser may not be connected yet, or it may already have disconnected.
            return;
        }

        try {
            emitter.send(SseEmitter.event().name(eventName).data(payload));
        } catch (IOException ex) {
            log.warn("[SPRING][SSE] send failed jobId={} event={}", jobId, eventName, ex);
            remove(jobId);
        }
    }

    public void complete(String jobId) {
        // Completing the emitter is the server-side signal that no more updates are coming.
        SseEmitter emitter = emitters.remove(jobId);
        if (emitter != null) {
            emitter.complete();
        }
    }

    public void completeWithError(String jobId, Throwable throwable) {
        SseEmitter emitter = emitters.remove(jobId);
        if (emitter != null) {
            emitter.completeWithError(throwable);
        }
    }

    public void remove(String jobId) {
        emitters.remove(jobId);
    }
}
