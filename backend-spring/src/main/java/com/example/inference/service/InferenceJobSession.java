package com.example.inference.service;

import com.example.inference.dto.InferenceResultDto;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class InferenceJobSession {

    // Spring-side session state that bridges FastAPI polling data and browser-facing SSE events.
    private String jobId;
    private String acceptedAt;
    private String status;
    private String message;
    private String finishedAt;
    private InferenceResultDto result;
}
