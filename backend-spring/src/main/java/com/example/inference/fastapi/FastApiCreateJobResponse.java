package com.example.inference.fastapi;

public record FastApiCreateJobResponse(
        String jobId,
        String status,
        String acceptedAt
) {
}
