package com.example.inference.dto;

public record InferenceRequestResponseDto(
        // Correlation key for the subsequent SSE subscription.
        String jobId,
        String status,
        String acceptedAt,
        // Human-readable status text rendered directly in the frontend.
        String message
) {
}
