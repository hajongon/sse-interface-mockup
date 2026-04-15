```mermaid
sequenceDiagram
    autonumber
    participant U as User
    participant R as React
    participant S as Spring Boot
    participant J as JobStore(Session)
    participant E as SSE EmitterRegistry
    participant F as FastAPI

    U->>R: Edit coverages / risks / LOL / DED
    U->>R: Click inference
    R->>S: POST /api/inference/request
    S->>F: POST /agent-jobs
    F->>F: Create in-memory job
    F->>F: Start background task(20~30s)
    F-->>S: jobId + acceptedAt + accepted status
    S->>J: Save InferenceJobSession
    S->>S: Start scheduler polling
    S-->>R: Request response(jobId, acceptedAt, message)

    R->>S: GET /api/inference/stream/{jobId}
    S->>E: Register emitter
    S-->>R: SSE status(connected snapshot)
    S->>J: Read latest session
    S-->>R: SSE status(snapshot if exists)

    loop Every 3 seconds
        S->>F: GET /agent-jobs/{jobId}
        F-->>S: Current status
        S->>J: Update session status/message
        S-->>R: SSE status
    end

    alt Job completed
        S->>F: GET /agent-jobs/{jobId}/result
        F-->>S: Final result payload
        S->>J: Save result + finishedAt
        S-->>R: SSE result
        R->>R: Replace form with final payload
        S->>E: Complete emitter
        S->>S: Cancel polling
    else Job failed
        S->>J: Save finishedAt + error message
        S-->>R: SSE error
        R->>R: Unlock form and show error
        S->>E: Complete emitter
        S->>S: Cancel polling
    end
```
