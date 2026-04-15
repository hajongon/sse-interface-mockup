package com.example.inference.controller;

import com.example.inference.dto.InferenceFormDto;
import com.example.inference.dto.InferenceRequestResponseDto;
import com.example.inference.dto.SseEventDto;
import com.example.inference.service.InferenceJobStore;
import com.example.inference.service.InferencePollingService;
import com.example.inference.service.InferenceService;
import com.example.inference.sse.EmitterRegistry;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/inference")
public class InferenceController {

    private final InferenceService inferenceService;
    private final EmitterRegistry emitterRegistry;
    private final InferenceJobStore jobStore;
    private final InferencePollingService pollingService;

    public InferenceController(
            InferenceService inferenceService,
            EmitterRegistry emitterRegistry,
            InferenceJobStore jobStore,
            InferencePollingService pollingService
    ) {
        this.inferenceService = inferenceService;
        this.emitterRegistry = emitterRegistry;
        this.jobStore = jobStore;
        this.pollingService = pollingService;
    }

    @PostMapping("/request")
    public InferenceRequestResponseDto request(@Valid @RequestBody InferenceFormDto form) {
        // Single REST entrypoint the frontend uses to create a new asynchronous inference job.
        return inferenceService.requestInference(form);
    }

    @GetMapping(path = "/stream/{jobId}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable String jobId) {
        // SSE is how the browser receives live state transitions without polling Spring directly.
        SseEmitter emitter = emitterRegistry.register(jobId);
        emitterRegistry.send(jobId, "status", new SseEventDto(
                "connected",
                jobId,
                "접수완료",
                "접수완료",
                "SSE 연결이 완료되었습니다.",
                jobStore.find(jobId).map(session -> session.getAcceptedAt()).orElse(null),
                null,
                0L,
                null
        ));
        // If polling has already advanced, replay the latest known state immediately after connection.
        jobStore.find(jobId).ifPresent(pollingService::emitSnapshot);
        return emitter;
    }
}
