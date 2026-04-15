export type JobStatus =
  | "IDLE"
  | "접수완료"
  | "추론진행중"
  | "추론 완료"
  | "Agent 에러"
  | "기타 에러";

export interface ConditionRow {
  // Client-only row key for React rendering/editing.
  id: string;
  risk: string;
  type: string;
  value: string;
}

export interface InferenceFormData {
  // Full local form state used by the screen.
  coverages: string[];
  risks: string[];
  lolConditions: ConditionRow[];
  dedConditions: ConditionRow[];
}

export interface InferenceRequestPayload {
  coverages: string[];
  risks: string[];
  lolConditions: Array<{ risk: string; type: string; value: string }>;
  dedConditions: Array<{ risk: string; type: string; value: string }>;
}

export interface InferenceRequestResponse {
  jobId: string;
  status: "접수완료";
  acceptedAt: string;
  message: string;
}

export interface InferenceResultPayload {
  coverages: string[];
  risks: string[];
  lolConditions: Array<{ risk: string; type: string; value: string }>;
  dedConditions: Array<{ risk: string; type: string; value: string }>;
}

export interface InferenceSseEvent {
  // Redundant with the SSE event name but useful when logging parsed payloads.
  type: "connected" | "status" | "result" | "error";
  jobId: string;
  status: JobStatus;
  displayStatus: string;
  message: string;
  acceptedAt?: string;
  startedAt?: string;
  finishedAt?: string;
  elapsedSeconds?: number;
  result?: InferenceResultPayload;
}
