package com.example.inference.service;

import com.example.inference.dto.InferenceFormDto;
import com.example.inference.dto.InferenceRequestResponseDto;
import com.example.inference.fastapi.FastApiClient;
import com.example.inference.fastapi.FastApiCreateJobRequest;
import com.example.inference.fastapi.FastApiCreateJobResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class InferenceService {

    private final FastApiClient fastApiClient;
    private final InferencePollingService pollingService;
    private final InferenceJobStore jobStore;

    public InferenceService(
            FastApiClient fastApiClient,
            InferencePollingService pollingService,
            InferenceJobStore jobStore
    ) {
        this.fastApiClient = fastApiClient;
        this.pollingService = pollingService;
        this.jobStore = jobStore;
    }

    public InferenceRequestResponseDto requestInference(InferenceFormDto form) {
        // Convert the browser form into the FastAPI request contract and create a remote job first.
        FastApiCreateJobResponse response = fastApiClient.createJob(new FastApiCreateJobRequest(
                form.coverages(),
                form.risks(),
                form.lolConditions(),
                form.dedConditions()
        ));

        // Store a Spring-side session so polling and SSE can continue after the HTTP request returns.
        InferenceJobSession session = InferenceJobSession.builder()
                .jobId(response.jobId())
                .acceptedAt(response.acceptedAt())
                .status("추론진행중")
                .message("추론이 진행 중입니다.")
                .build();
        jobStore.save(session);
        // Polling starts immediately; the browser will subscribe to SSE right after the REST response.
        pollingService.startPolling(session);

        return new InferenceRequestResponseDto(
                response.jobId(),
                response.status(),
                response.acceptedAt(),
                "접수완료 후 SSE 연결을 기다립니다."
        );
    }
}
