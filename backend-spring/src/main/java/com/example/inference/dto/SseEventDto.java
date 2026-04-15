package com.example.inference.dto;

public record SseEventDto(
        // Mirrors the SSE event name to make payload inspection simpler in the client.
        String type,
        String jobId,
        String status,
        String displayStatus,
        String message,
        String acceptedAt,
        String finishedAt,
        // Computed by Spring so the UI can display elapsed time immediately.
        Long elapsedSeconds,
        // Only populated for the terminal success event.
        InferenceResultDto result
) {
}
