from fastapi import FastAPI, HTTPException

from .job_store import InMemoryJobStore
from .models import CreateJobResponse, InferencePayload, JobResultResponse, JobStatusResponse

# Mock AI backend entrypoint.
# This service only models the asynchronous job contract that Spring Boot integrates with.
app = FastAPI(title="AI Mock Backend", version="0.1.0")
job_store = InMemoryJobStore()


@app.post("/agent-jobs", response_model=CreateJobResponse)
async def create_job(payload: InferencePayload) -> CreateJobResponse:
    # The request is accepted immediately and the long-running work is delegated to a background task.
    job = await job_store.create_job(payload)
    return CreateJobResponse(
        jobId=job.job_id,
        status="접수완료",
        acceptedAt=job.accepted_at,
    )


@app.get("/agent-jobs/{job_id}", response_model=JobStatusResponse)
async def get_job_status(job_id: str) -> JobStatusResponse:
    # Spring Boot polls this lightweight endpoint to decide whether to keep waiting,
    # fetch the final result, or terminate with an error.
    job = await job_store.get_job(job_id)
    if job is None:
        raise HTTPException(status_code=404, detail="job not found")
    return JobStatusResponse(jobId=job.job_id, status=job.status)


@app.get("/agent-jobs/{job_id}/result", response_model=JobResultResponse)
async def get_job_result(job_id: str) -> JobResultResponse:
    # The result endpoint is intentionally strict so callers only fetch the payload after completion.
    job = await job_store.get_job(job_id)
    if job is None:
        raise HTTPException(status_code=404, detail="job not found")
    if job.status != "추론 완료" or job.result is None or job.finished_at is None:
        raise HTTPException(status_code=400, detail="result not available")
    return JobResultResponse(jobId=job.job_id, result=job.result, finishedAt=job.finished_at)
