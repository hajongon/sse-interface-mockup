package com.example.inference.service;

import com.example.inference.config.AppProperties;
import com.example.inference.dto.InferenceResultDto;
import com.example.inference.dto.SseEventDto;
import com.example.inference.fastapi.FastApiClient;
import com.example.inference.fastapi.FastApiResultResponse;
import com.example.inference.fastapi.FastApiStatusResponse;
import com.example.inference.sse.EmitterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class InferencePollingService {
    // Once a job enters a terminal state, polling can stop and the SSE stream can close.

    private static final Set<String> TERMINAL_STATUSES = Set.of("추론 완료", "Agent 에러", "기타 에러");

    private final FastApiClient fastApiClient;
    private final EmitterRegistry emitterRegistry;
    private final InferenceJobStore jobStore;
    private final ThreadPoolTaskScheduler taskScheduler;
    private final AppProperties appProperties;
    private final Set<String> runningJobs = ConcurrentHashMap.newKeySet();
    private final Map<String, ScheduledFuture<?>> scheduledTasks = new ConcurrentHashMap<>();

    public InferencePollingService(
            FastApiClient fastApiClient,
            EmitterRegistry emitterRegistry,
            InferenceJobStore jobStore,
            ThreadPoolTaskScheduler inferenceTaskScheduler,
            AppProperties appProperties
    ) {
        this.fastApiClient = fastApiClient;
        this.emitterRegistry = emitterRegistry;
        this.jobStore = jobStore;
        this.taskScheduler = inferenceTaskScheduler;
        this.appProperties = appProperties;
    }

    public void startPolling(InferenceJobSession session) {
        // Prevent duplicate schedulers for the same job id when reconnects happen.
        if (!runningJobs.add(session.getJobId())) {
            return;
        }

        ScheduledFuture<?> future = taskScheduler.scheduleAtFixedRate(
                () -> poll(session.getJobId()),
                Duration.ofMillis(appProperties.getPolling().getIntervalMillis())
        );
        scheduledTasks.put(session.getJobId(), future);
    }

    private void poll(String jobId) {
        // Runs on the scheduler thread pool and translates FastAPI status into frontend-facing SSE events.
        if (!runningJobs.contains(jobId)) {
            return;
        }

        InferenceJobSession session = jobStore.find(jobId).orElse(null);
        if (session == null) {
            cancel(jobId);
            return;
        }

        try {
            FastApiStatusResponse statusResponse = fastApiClient.getJobStatus(jobId);
            session.setStatus(statusResponse.status());
            session.setMessage(toMessage(statusResponse.status()));
            emitStatus(session);

            if ("추론 완료".equals(statusResponse.status())) {
                // Success is a two-step path: status says "done", then result payload is fetched once.
                FastApiResultResponse resultResponse = fastApiClient.getJobResult(jobId);
                log.info(">>>>>> 추론 완료 데이터: {}", resultResponse);
                session.setResult(resultResponse.result());
                session.setFinishedAt(resultResponse.finishedAt());
                emitResult(session, resultResponse.result());
                finish(jobId);
            } else if (isError(statusResponse.status())) {
                // Error states terminate immediately because there is no result payload to fetch.
                session.setFinishedAt(Instant.now().toString());
                emitError(session);
                finish(jobId);
            }
        } catch (Exception ex) {
            log.error("[SPRING][POLLING] polling failed jobId={}", jobId, ex);
            session.setStatus("기타 에러");
            session.setMessage("Spring Boot가 FastAPI와 통신하는 중 오류가 발생했습니다.");
            session.setFinishedAt(Instant.now().toString());
            emitError(session);
            finish(jobId);
        }
    }

    public void emitSnapshot(InferenceJobSession session) {
        // Late SSE subscribers should see the most recent state rather than waiting for the next poll tick.
        if (session == null) {
            return;
        }

        if ("추론 완료".equals(session.getStatus()) && session.getResult() != null) {
            emitResult(session, session.getResult());
            finish(session.getJobId());
            return;
        }

        if (isError(session.getStatus())) {
            emitError(session);
            finish(session.getJobId());
            return;
        }

        emitStatus(session);
    }

    private void emitStatus(InferenceJobSession session) {
        // Non-terminal progress update used by the status panel.
        emitterRegistry.send(session.getJobId(), "status", new SseEventDto(
                "status",
                session.getJobId(),
                session.getStatus(),
                toDisplayStatus(session.getStatus()),
                session.getMessage(),
                session.getAcceptedAt(),
                session.getFinishedAt(),
                elapsedSeconds(session.getAcceptedAt()),
                null
        ));
    }

    private void emitResult(InferenceJobSession session, InferenceResultDto result) {
        // Terminal success update carrying the rewritten form payload.
        emitterRegistry.send(session.getJobId(), "result", new SseEventDto(
                "result",
                session.getJobId(),
                session.getStatus(),
                toDisplayStatus(session.getStatus()),
                "추론이 완료되었습니다.",
                session.getAcceptedAt(),
                session.getFinishedAt(),
                elapsedSeconds(session.getAcceptedAt()),
                result
        ));
    }

    private void emitError(InferenceJobSession session) {
        // Terminal error update. The client unlocks the form again after receiving this.
        emitterRegistry.send(session.getJobId(), "error", new SseEventDto(
                "error",
                session.getJobId(),
                session.getStatus(),
                toDisplayStatus(session.getStatus()),
                session.getMessage(),
                session.getAcceptedAt(),
                session.getFinishedAt(),
                elapsedSeconds(session.getAcceptedAt()),
                null
        ));
    }

    private boolean isError(String status) {
        return "Agent 에러".equals(status) || "기타 에러".equals(status);
    }

    private void finish(String jobId) {
        // The stream is explicitly completed so the browser stops waiting and cleans up resources.
        cancel(jobId);
        emitterRegistry.complete(jobId);
    }

    private void cancel(String jobId) {
        runningJobs.remove(jobId);
        ScheduledFuture<?> future = scheduledTasks.remove(jobId);
        if (future != null) {
            future.cancel(true);
        }
    }

    private long elapsedSeconds(String acceptedAt) {
        if (acceptedAt == null) {
            return 0L;
        }
        return Duration.between(Instant.parse(acceptedAt), Instant.now()).getSeconds();
    }

    private String toDisplayStatus(String status) {
        // Internal status labels can be shortened for the dashboard without changing protocol values.
        return switch (status) {
            case "추론 완료" -> "완료";
            case "추론진행중" -> "추론중";
            default -> status;
        };
    }

    private String toMessage(String status) {
        // Central place for user-facing messages keeps controller and client logic simpler.
        return switch (status) {
            case "추론진행중" -> "추론이 진행 중입니다.";
            case "추론 완료" -> "추론이 완료되었습니다.";
            case "Agent 에러" -> "에이전트 처리 중 오류가 발생했습니다.";
            case "기타 에러" -> "처리 중 기타 오류가 발생했습니다.";
            default -> status;
        };
    }
}
