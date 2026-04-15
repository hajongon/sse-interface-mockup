package com.example.inference.fastapi;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
public class FastApiClient {

    private final RestClient restClient;

    public FastApiClient(RestClient fastApiRestClient) {
        this.restClient = fastApiRestClient;
    }

    public FastApiCreateJobResponse createJob(FastApiCreateJobRequest request) {
        // Job creation is the only synchronous step in the end-to-end flow.
        log.info("[SPRING][FASTAPI] create job request");
        return restClient.post()
                .uri("/agent-jobs")
                .body(request)
                .retrieve()
                .body(FastApiCreateJobResponse.class);
    }

    public FastApiStatusResponse getJobStatus(String jobId) {
        // Polling uses a dedicated status endpoint to avoid fetching heavy payloads repeatedly.
        return restClient.get()
                .uri("/agent-jobs/{jobId}", jobId)
                .retrieve()
                .body(FastApiStatusResponse.class);
    }

    public FastApiResultResponse getJobResult(String jobId) {
        // Result retrieval happens only after status indicates completion.
        return restClient.get()
                .uri("/agent-jobs/{jobId}/result", jobId)
                .retrieve()
                .body(FastApiResultResponse.class);
    }
}
