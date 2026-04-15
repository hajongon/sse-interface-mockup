import { useEffect, useMemo, useRef, useState } from "react";
import { createInferenceEventSource, requestInference } from "./api";
import type {
  ConditionRow,
  InferenceFormData,
  InferenceRequestPayload,
  InferenceSseEvent,
  JobStatus,
} from "./types";

// Grid rows need a stable client-side id because the backend payload itself does not include one.
function createRow(risk: string, type: string, value: string): ConditionRow {
  return {
    id: `${risk}-${type}-${Math.random().toString(36).slice(2, 9)}`,
    risk,
    type,
    value,
  };
}

const initialForm: InferenceFormData = {
  coverages: ["P/O 일반시설", "PL"],
  risks: ["화재위험", "배상책임위험"],
  lolConditions: [
    createRow("화재위험", "BI", "100000000"),
    createRow("배상책임위험", "CSLAOO", "50000000"),
  ],
  dedConditions: [
    createRow("화재위험", "BI DED", "5000000"),
    createRow("배상책임위험", "PD DED", "3000000"),
  ],
};

type GridKey = "lolConditions" | "dedConditions";

// UI-only status model used to drive the dashboard panel and locking behavior.
interface StatusMeta {
  jobId: string | null;
  status: JobStatus;
  displayStatus: string;
  message: string;
  acceptedAt: string | null;
  finishedAt: string | null;
  elapsedSeconds: number;
}

const initialStatus: StatusMeta = {
  jobId: null,
  status: "IDLE",
  displayStatus: "대기",
  message: "추론 요청 전입니다. 입력 후 추론 버튼을 눌러주세요.",
  acceptedAt: null,
  finishedAt: null,
  elapsedSeconds: 0,
};

export default function App() {
  const [form, setForm] = useState<InferenceFormData>(initialForm);
  const [status, setStatus] = useState<StatusMeta>(initialStatus);
  const [submitting, setSubmitting] = useState(false);
  const [editingCell, setEditingCell] = useState<{
    grid: GridKey;
    rowId: string;
    field: "risk" | "type" | "value";
    value: string;
  } | null>(null);

  const eventSourceRef = useRef<EventSource | null>(null);

  // The form stays read-only from submission until a terminal SSE event arrives.
  const isLocked =
    submitting ||
    status.status === "접수완료" ||
    status.status === "추론진행중";

  useEffect(() => {
    // Always release the browser EventSource when the component unmounts.
    return () => {
      eventSourceRef.current?.close();
    };
  }, []);

  useEffect(() => {
    if (!isLocked) {
      return;
    }

    // Elapsed time is updated locally every second so the dashboard feels alive between SSE pushes.
    const timer = window.setInterval(() => {
      setStatus((prev) => ({
        ...prev,
        elapsedSeconds: prev.acceptedAt
          ? Math.max(
              0,
              Math.floor(
                (Date.now() - new Date(prev.acceptedAt).getTime()) / 1000,
              ),
            )
          : prev.elapsedSeconds,
      }));
    }, 1000);

    return () => window.clearInterval(timer);
  }, [isLocked]);

  const statusClassName = useMemo(() => {
    // The status card color doubles as a compact state machine for the user.
    switch (status.status) {
      case "추론진행중":
      case "접수완료":
        return "border-sky-400 bg-sky-50 shadow-glow";
      case "추론 완료":
        return "border-emerald-400 bg-emerald-50";
      case "Agent 에러":
        return "border-amber-400 bg-amber-50";
      case "기타 에러":
        return "border-rose-400 bg-rose-50";
      default:
        return "border-slate-200 bg-white";
    }
  }, [status.status]);

  async function handleInferenceRequest() {
    if (isLocked) {
      return;
    }

    setSubmitting(true);
    setEditingCell(null);

    try {
      // Remove UI-only ids before sending the business payload to the backend.
      const payload: InferenceRequestPayload = {
        coverages: form.coverages,
        risks: form.risks,
        lolConditions: form.lolConditions.map(({ risk, type, value }) => ({
          risk,
          type,
          value,
        })),
        dedConditions: form.dedConditions.map(({ risk, type, value }) => ({
          risk,
          type,
          value,
        })),
      };

      const response = await requestInference(payload);

      // The REST response only confirms job acceptance; all later progress comes over SSE.
      setStatus({
        jobId: response.jobId,
        status: response.status,
        displayStatus: response.status,
        message: response.message,
        acceptedAt: response.acceptedAt,
        finishedAt: null,
        elapsedSeconds: 0,
      });

      eventSourceRef.current?.close();
      const eventSource = createInferenceEventSource(response.jobId);
      eventSourceRef.current = eventSource;

      eventSource.addEventListener("status", (event) => {
        if (!(event instanceof MessageEvent)) {
          return;
        }
        // Regular progress snapshots from Spring polling.
        const payload = JSON.parse(event.data) as InferenceSseEvent;
        setStatus((prev) => ({
          ...prev,
          jobId: payload.jobId,
          status: payload.status,
          displayStatus: payload.displayStatus,
          message: payload.message,
          acceptedAt: payload.acceptedAt ?? prev.acceptedAt,
          finishedAt: payload.finishedAt ?? prev.finishedAt,
          elapsedSeconds: payload.elapsedSeconds ?? prev.elapsedSeconds,
        }));
      });

      eventSource.addEventListener("result", (event) => {
        if (!(event instanceof MessageEvent)) {
          return;
        }
        const payload = JSON.parse(event.data) as InferenceSseEvent;
        if (payload.result) {
          // Replace the editable form with the final inferred payload to show the business outcome directly.
          setForm({
            coverages: payload.result.coverages,
            risks: payload.result.risks,
            lolConditions: payload.result.lolConditions.map((row) =>
              createRow(row.risk, row.type, row.value),
            ),
            dedConditions: payload.result.dedConditions.map((row) =>
              createRow(row.risk, row.type, row.value),
            ),
          });
        }
        setStatus((prev) => ({
          ...prev,
          jobId: payload.jobId,
          status: payload.status,
          displayStatus: payload.displayStatus,
          message: payload.message,
          acceptedAt: payload.acceptedAt ?? prev.acceptedAt,
          finishedAt: payload.finishedAt ?? new Date().toISOString(),
          elapsedSeconds: payload.elapsedSeconds ?? prev.elapsedSeconds,
        }));
        eventSource.close();
      });

      eventSource.addEventListener("error", (event) => {
        if (!(event instanceof MessageEvent)) {
          return;
        }
        // Business-level error event from the server, not the native transport failure callback.
        const payload = JSON.parse(event.data) as InferenceSseEvent;
        setStatus((prev) => ({
          ...prev,
          jobId: payload.jobId,
          status: payload.status,
          displayStatus: payload.displayStatus,
          message: payload.message,
          acceptedAt: payload.acceptedAt ?? prev.acceptedAt,
          finishedAt: payload.finishedAt ?? new Date().toISOString(),
          elapsedSeconds: payload.elapsedSeconds ?? prev.elapsedSeconds,
        }));
        eventSource.close();
      });

      eventSource.onerror = () => {
        // If the server closed the stream on purpose, stop the browser from attempting extra work.
        if (eventSource.readyState === EventSource.CLOSED) {
          eventSource.close();
        }
      };
    } catch (error) {
      const message =
        error instanceof Error ? error.message : "추론 요청에 실패했습니다.";
      setStatus({
        jobId: null,
        status: "기타 에러",
        displayStatus: "기타 에러",
        message,
        acceptedAt: null,
        finishedAt: new Date().toISOString(),
        elapsedSeconds: 0,
      });
    } finally {
      setSubmitting(false);
    }
  }

  function updateTokenList(
    field: "coverages" | "risks",
    index: number,
    value: string,
  ) {
    // Coverage and risk blocks are fixed-size string lists, so index replacement is enough.
    setForm((prev) => ({
      ...prev,
      [field]: prev[field].map((item, itemIndex) =>
        itemIndex === index ? value : item,
      ),
    }));
  }

  function handleCellDoubleClick(
    grid: GridKey,
    rowId: string,
    field: "risk" | "type" | "value",
    value: string,
  ) {
    // Double-click turns one grid cell into an inline editor.
    if (isLocked) {
      return;
    }

    setEditingCell({ grid, rowId, field, value });
  }

  function saveEditingCell() {
    if (!editingCell) {
      return;
    }

    // Persist only the edited cell and then exit edit mode.
    setForm((prev) => ({
      ...prev,
      [editingCell.grid]: prev[editingCell.grid].map((row) =>
        row.id === editingCell.rowId
          ? { ...row, [editingCell.field]: editingCell.value }
          : row,
      ),
    }));
    setEditingCell(null);
  }

  function renderEditableGrid(title: string, grid: GridKey, typeLabel: string) {
    // LOL and DED tables share the same rendering and editing behavior.
    return (
      <section className="rounded-3xl border border-slate-200 bg-white p-5 shadow-sm">
        <div className="mb-4 flex items-center justify-between">
          <div>
            <h3 className="text-lg font-semibold text-slate-900">{title}</h3>
            <p className="text-sm text-slate-500">
              셀 더블클릭 후 Enter 또는 blur 로 저장합니다.
            </p>
          </div>
          <span className="rounded-full bg-slate-100 px-3 py-1 text-xs font-medium text-slate-600">
            {form[grid].length} rows
          </span>
        </div>
        <div className="overflow-hidden rounded-2xl border border-slate-200">
          <table className="min-w-full divide-y divide-slate-200 text-sm">
            <thead className="bg-slate-50 text-left text-slate-600">
              <tr>
                <th className="px-4 py-3 font-medium">위험명</th>
                <th className="px-4 py-3 font-medium">{typeLabel}</th>
                <th className="px-4 py-3 font-medium">값</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {form[grid].map((row) => (
                <tr key={row.id} className="bg-white">
                  {(["risk", "type", "value"] as const).map((field) => {
                    const isEditing =
                      editingCell?.grid === grid &&
                      editingCell.rowId === row.id &&
                      editingCell.field === field;

                    return (
                      <td
                        key={field}
                        className={`px-4 py-3 text-slate-700 ${
                          isLocked ? "cursor-not-allowed" : "cursor-text"
                        }`}
                        onDoubleClick={() =>
                          handleCellDoubleClick(grid, row.id, field, row[field])
                        }
                      >
                        {isEditing ? (
                          <input
                            autoFocus
                            value={editingCell.value}
                            disabled={isLocked}
                            onChange={(event) =>
                              setEditingCell((prev) =>
                                prev ? { ...prev, value: event.target.value } : prev,
                              )
                            }
                            onBlur={saveEditingCell}
                            onKeyDown={(event) => {
                              if (event.key === "Enter") {
                                saveEditingCell();
                              }
                            }}
                            className="w-full rounded-lg border border-sky-300 px-2 py-1 outline-none ring-2 ring-sky-100"
                          />
                        ) : (
                          <span>{row[field]}</span>
                        )}
                      </td>
                    );
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    );
  }

  return (
    <main className="min-h-screen bg-[radial-gradient(circle_at_top_left,_rgba(125,211,252,0.22),_transparent_30%),linear-gradient(180deg,_#f8fafc_0%,_#eef2ff_100%)] px-4 py-10 text-slate-900">
      <div className="mx-auto max-w-6xl space-y-6">
        <header className="space-y-2">
          <p className="text-sm font-semibold uppercase tracking-[0.28em] text-sky-700">
            React + Spring Boot + FastAPI
          </p>
          <h1 className="text-4xl font-bold tracking-tight">AI 추론 Mockup</h1>
          <p className="text-base text-slate-600">
            추론 요청 후 Spring Boot가 SSE로 결과를 전달합니다.
          </p>
        </header>

        <section
          className={`relative overflow-hidden rounded-3xl border p-6 transition-all duration-300 ${statusClassName}`}
        >
          {(status.status === "접수완료" || status.status === "추론진행중") && (
            <div className="pointer-events-none absolute inset-0 bg-[linear-gradient(110deg,transparent_20%,rgba(255,255,255,0.6)_50%,transparent_80%)] bg-[length:200%_100%] opacity-70 animate-shimmer" />
          )}
          <div className="relative z-10 grid gap-4 md:grid-cols-5">
            <StatusField label="상태" value={status.displayStatus} />
            <StatusField label="Job ID" value={status.jobId ?? "-"} />
            <StatusField label="접수 시각" value={formatDateTime(status.acceptedAt)} />
            <StatusField label="완료 시각" value={formatDateTime(status.finishedAt)} />
            <StatusField
              label="경과 시간"
              value={status.acceptedAt ? `${status.elapsedSeconds}초` : "-"}
            />
          </div>
          <p className="relative z-10 mt-4 text-sm text-slate-700">{status.message}</p>
        </section>

        <section className="grid gap-6 lg:grid-cols-2">
          <InputCard title="담보">
            <div className="grid gap-3">
              {form.coverages.map((coverage, index) => (
                <input
                  key={`coverage-${index}`}
                  value={coverage}
                  disabled={isLocked}
                  onChange={(event) =>
                    updateTokenList("coverages", index, event.target.value)
                  }
                  className="rounded-2xl border border-slate-200 bg-slate-50 px-4 py-3 text-sm outline-none transition focus:border-sky-400 focus:bg-white disabled:cursor-not-allowed disabled:bg-slate-100"
                />
              ))}
            </div>
          </InputCard>

          <InputCard title="위험">
            <div className="grid gap-3">
              {form.risks.map((risk, index) => (
                <input
                  key={`risk-${index}`}
                  value={risk}
                  disabled={isLocked}
                  onChange={(event) =>
                    updateTokenList("risks", index, event.target.value)
                  }
                  className="rounded-2xl border border-slate-200 bg-slate-50 px-4 py-3 text-sm outline-none transition focus:border-sky-400 focus:bg-white disabled:cursor-not-allowed disabled:bg-slate-100"
                />
              ))}
            </div>
          </InputCard>
        </section>

        <section className="grid gap-6 lg:grid-cols-2">
          {renderEditableGrid("LOL 조건 Grid", "lolConditions", "LOL 타입")}
          {renderEditableGrid("DED 조건 Grid", "dedConditions", "DED 타입")}
        </section>

        <div className="sticky bottom-4 flex justify-end">
          <button
            type="button"
            disabled={isLocked}
            onClick={handleInferenceRequest}
            className="rounded-2xl bg-slate-900 px-8 py-4 text-sm font-semibold text-white shadow-lg shadow-slate-900/20 transition hover:-translate-y-0.5 hover:bg-slate-800 disabled:cursor-not-allowed disabled:bg-slate-400"
          >
            {isLocked ? "추론 진행 중" : "추론"}
          </button>
        </div>
      </div>
    </main>
  );
}

function InputCard({
  title,
  children,
}: {
  title: string;
  children: React.ReactNode;
}) {
  // Shared shell for the simple coverage/risk input groups.
  return (
    <section className="rounded-3xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="mb-4">
        <h3 className="text-lg font-semibold text-slate-900">{title}</h3>
      </div>
      {children}
    </section>
  );
}

function StatusField({ label, value }: { label: string; value: string }) {
  // Reusable label/value block inside the status summary card.
  return (
    <div className="rounded-2xl bg-white/70 px-4 py-3 backdrop-blur-sm">
      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
        {label}
      </p>
      <p className="mt-1 break-all text-sm font-semibold text-slate-900">{value}</p>
    </div>
  );
}

function formatDateTime(value: string | null) {
  if (!value) {
    return "-";
  }

  // All timestamps are shown in a human-readable Korean locale format.
  return new Date(value).toLocaleString("ko-KR", {
    hour12: false,
  });
}
