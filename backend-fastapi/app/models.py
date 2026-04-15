from datetime import datetime
from typing import Literal

from pydantic import BaseModel, Field


JobStatus = Literal["추론진행중", "추론 완료", "Agent 에러", "기타 에러"]


class Condition(BaseModel):
    risk: str
    type: str
    value: str


class InferencePayload(BaseModel):
    coverages: list[str] = Field(default_factory=list)
    risks: list[str] = Field(default_factory=list)
    lolConditions: list[Condition] = Field(default_factory=list)
    dedConditions: list[Condition] = Field(default_factory=list)


class CreateJobResponse(BaseModel):
    jobId: str
    status: Literal["접수완료"]
    acceptedAt: datetime


class JobStatusResponse(BaseModel):
    jobId: str
    status: JobStatus


class JobResultResponse(BaseModel):
    jobId: str
    result: InferencePayload
    finishedAt: datetime


class AgentJob(BaseModel):
    job_id: str
    accepted_at: datetime
    status: JobStatus
    result: InferencePayload | None = None
    finished_at: datetime | None = None
