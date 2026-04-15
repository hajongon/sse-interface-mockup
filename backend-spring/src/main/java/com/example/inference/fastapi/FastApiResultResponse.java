package com.example.inference.fastapi;

import com.example.inference.dto.InferenceResultDto;

public record FastApiResultResponse(
        String jobId,
        InferenceResultDto result,
        String finishedAt
) {
}
