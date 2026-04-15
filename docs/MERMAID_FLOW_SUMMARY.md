```mermaid
flowchart LR
    U[User] --> R[React UI]
    R -->|POST request| S[Spring Boot]
    S -->|Create job| F[FastAPI Mock]
    R -->|SSE subscribe| S
    S -->|Polling| F
    F -->|Status/Result| S
    S -->|status/result/error SSE| R
    R -->|Render final form| U
```
