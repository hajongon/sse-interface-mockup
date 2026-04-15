package com.example.inference.fastapi;

public record FastApiStatusResponse(
        String jobId,
        String status
) {
}
