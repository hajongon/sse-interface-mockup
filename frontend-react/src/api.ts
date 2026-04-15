import type {
  InferenceRequestPayload,
  InferenceRequestResponse,
} from "./types";

// The browser only talks to Spring Boot; Spring is responsible for calling FastAPI and pushing SSE.
const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080";

export async function requestInference(
  payload: InferenceRequestPayload,
): Promise<InferenceRequestResponse> {
  // Kick off a new inference job through the orchestration layer.
  const response = await fetch(`${API_BASE_URL}/api/inference/request`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify(payload),
  });

  if (!response.ok) {
    // Preserve the raw response body so backend diagnostics stay visible in the UI.
    const text = await response.text();
    throw new Error(text || "추론 요청에 실패했습니다.");
  }

  return response.json();
}

export function createInferenceEventSource(jobId: string): EventSource {
  // A single SSE stream carries status, result, and business-error events.
  return new EventSource(`${API_BASE_URL}/api/inference/stream/${jobId}`);
}
