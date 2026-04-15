import asyncio
import random
from datetime import datetime, timezone
from uuid import uuid4

from .models import AgentJob, InferencePayload

STATUS_IN_PROGRESS = "\uCD94\uB860\uC9C4\uD589\uC911"
STATUS_DONE = "\uCD94\uB860 \uC644\uB8CC"
STATUS_AGENT_ERROR = "Agent \uC5D0\uB7EC"
STATUS_OTHER_ERROR = "\uAE30\uD0C0 \uC5D0\uB7EC"
RISK_FIRE = "\uD654\uC7AC\uC704\uD5D8"
RISK_WATER = "\uB204\uC218\uC704\uD5D8"


class InMemoryJobStore:
    # In-memory job registry for the mock server.
    # It is sufficient for a demo where process restarts do not need recovery semantics.
    def __init__(self) -> None:
        self.jobs: dict[str, AgentJob] = {}
        self._lock = asyncio.Lock()

    async def create_job(self, payload: InferencePayload) -> AgentJob:
        # Locking keeps job creation and dictionary updates consistent under concurrent requests.
        async with self._lock:
            job = AgentJob(
                job_id=str(uuid4()),
                accepted_at=datetime.now(timezone.utc),
                status=STATUS_IN_PROGRESS,
            )
            self.jobs[job.job_id] = job

        # The API stays responsive by scheduling the fake inference work in the background.
        asyncio.create_task(self._run_job(job.job_id, payload))
        return job

    async def get_job(self, job_id: str) -> AgentJob | None:
        async with self._lock:
            return self.jobs.get(job_id)

    async def _run_job(self, job_id: str, payload: InferencePayload) -> None:
        # Random latency and random failure make the frontend/SSE flow exercise realistic waiting states.
        await asyncio.sleep(random.randint(20, 30))
        error_roll = random.random()

        async with self._lock:
            job = self.jobs[job_id]
            if error_roll < 0.2:
                job.status = random.choice([STATUS_AGENT_ERROR, STATUS_OTHER_ERROR])
                job.finished_at = datetime.now(timezone.utc)
                return

            job.status = STATUS_DONE
            job.finished_at = datetime.now(timezone.utc)
            job.result = self._build_result(payload)

    def _build_result(self, payload: InferencePayload) -> InferencePayload:
        # The mock result keeps part of the user's request so the UI visibly changes after completion.
        return InferencePayload(
            coverages=["PL", "EL"] if not payload.coverages else ["PL", "EL", *payload.coverages[:1]],
            risks=[RISK_FIRE, RISK_WATER],
            lolConditions=[
                {"risk": RISK_FIRE, "type": "BI", "value": "100000000"},
                {"risk": RISK_FIRE, "type": "PD", "value": "50000000"},
            ],
            dedConditions=[
                {"risk": RISK_WATER, "type": "BI DED", "value": "5000000"},
                {"risk": RISK_WATER, "type": "PD DED", "value": "3000000"},
            ],
        )
