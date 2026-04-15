# SSE Inference Mockup Business Flow

## 1. 목적
이 프로젝트는 실제 AI 추론 엔진을 붙이기 전에, 다음 업무 흐름을 빠르게 검증하기 위한 mockup이다.

- 사용자가 추론 요청 폼을 입력한다.
- 프론트는 단건 요청만 보낸다.
- Spring Boot가 외부 AI 백엔드 역할의 FastAPI에 job을 생성한다.
- Spring Boot가 FastAPI 상태를 주기적으로 polling 한다.
- 브라우저는 Spring Boot SSE 스트림만 구독한다.
- 완료/오류 시점에만 최종 상태를 push 받는다.

핵심은 "브라우저는 polling 하지 않고, Spring Boot가 백엔드 polling 책임을 가진다"는 점이다.

## 2. 구성 요소 역할

### React
- 사용자의 입력값을 수집한다.
- `POST /api/inference/request`로 추론 job 생성을 요청한다.
- 응답으로 받은 `jobId`를 기준으로 `EventSource`를 열어 SSE를 구독한다.
- `status`, `result`, `error` 이벤트에 따라 상태 패널과 폼 값을 갱신한다.

### Spring Boot
- 프론트의 단일 진입점이다.
- FastAPI에 job을 생성한다.
- job별 세션 상태를 메모리에 보관한다.
- 스케줄러로 FastAPI 상태를 3초마다 polling 한다.
- polling 결과를 SSE 이벤트로 브라우저에 push 한다.

### FastAPI
- 실제 AI 엔진 대신 동작하는 mock backend다.
- job 생성 직후 바로 `jobId`를 반환한다.
- background task에서 20~30초 대기 후 완료 또는 오류를 결정한다.
- 완료 시 결과 payload를 만든다.

## 3. 전체 처리 순서

### 3-1. 요청 접수
1. 사용자가 React 화면에서 coverage, risk, LOL, DED 값을 수정한다.
2. 사용자가 추론 버튼을 누른다.
3. React는 현재 폼 상태를 `InferenceRequestPayload`로 직렬화한다.
4. React는 Spring Boot `POST /api/inference/request`를 호출한다.
5. Spring Boot `InferenceService`는 동일한 payload를 FastAPI `POST /agent-jobs`로 전달한다.
6. FastAPI는 메모리 저장소에 job을 만들고 background task를 시작한다.
7. FastAPI는 즉시 `jobId`, `acceptedAt`, `status`를 반환한다.
8. Spring Boot는 같은 `jobId`로 `InferenceJobSession`을 저장하고 polling 스케줄을 시작한다.
9. Spring Boot는 프론트에 job 접수 응답을 반환한다.

### 3-2. SSE 연결
1. React는 REST 응답을 받은 직후 기존 EventSource를 닫는다.
2. React는 `GET /api/inference/stream/{jobId}`로 새 SSE 연결을 연다.
3. Spring Boot `InferenceController`는 `EmitterRegistry`에 emitter를 등록한다.
4. Spring Boot는 즉시 연결 확인용 `connected/status` 성격의 이벤트를 보낸다.
5. Spring Boot는 이미 알고 있는 최신 세션 상태가 있으면 `emitSnapshot`으로 즉시 재전송한다.

### 3-3. 상태 polling
1. Spring Boot `InferencePollingService`는 3초 간격으로 FastAPI `GET /agent-jobs/{jobId}`를 호출한다.
2. FastAPI는 현재 상태만 반환한다.
3. Spring Boot는 세션의 `status`, `message`를 갱신한다.
4. Spring Boot는 `status` SSE 이벤트를 브라우저에 전송한다.
5. React는 상태 카드, 경과 시간, 잠금 상태를 갱신한다.

### 3-4. 완료 처리
1. FastAPI 상태가 완료로 바뀌면 Spring Boot는 `GET /agent-jobs/{jobId}/result`를 추가 호출한다.
2. FastAPI는 최종 결과 payload를 반환한다.
3. Spring Boot는 세션에 `result`, `finishedAt`을 저장한다.
4. Spring Boot는 `result` SSE 이벤트를 브라우저에 전송한다.
5. React는 기존 폼 입력을 결과 payload로 전체 교체한다.
6. Spring Boot는 polling 작업을 중단하고 emitter를 완료한다.

### 3-5. 오류 처리
1. FastAPI가 `Agent 오류` 또는 `기타 오류` 상태를 반환하면 Spring Boot는 결과 조회를 하지 않는다.
2. Spring Boot는 `finishedAt`과 오류 메시지를 세션에 기록한다.
3. Spring Boot는 `error` SSE 이벤트를 브라우저에 전송한다.
4. React는 상태 패널을 오류 상태로 바꾸고 입력 잠금을 해제한다.
5. Spring Boot는 polling 작업과 emitter를 정리한다.

## 4. 상태 전이 관점

### 프론트 상태
- `IDLE`: 아직 요청하지 않은 상태
- `접수완료`: REST 응답을 받았고 SSE 연결 대기 또는 연결 직후 상태
- `추론진행중`: Spring polling이 진행 중이며 입력 잠금 유지
- `추론 완료`: 결과 수신 후 폼이 서버 결과로 치환됨
- `Agent 오류` / `기타 오류`: 실패 종료, 재입력 가능

### FastAPI 상태
- 진행중
- 완료
- Agent 오류
- 기타 오류

### Spring Boot 역할
Spring Boot는 FastAPI 원본 상태를 그대로 전달하면서도, 프론트에서 바로 그릴 수 있는 메시지와 경과 시간, 표시용 상태명을 함께 보강한다.

## 5. 데이터 흐름

### 입력 데이터
- `coverages`
- `risks`
- `lolConditions`
- `dedConditions`

### 결과 데이터
FastAPI mock은 요청값 일부를 섞어 최종 결과를 만든다.

- coverage는 기본값에 사용자 입력 일부가 추가될 수 있다.
- risk는 mock 기준 고정 위험 값으로 재구성된다.
- LOL/DED 조건은 mock 결과용 행 목록으로 다시 채워진다.

이 구조 덕분에 사용자는 "입력 -> 비동기 처리 -> 결과로 화면 재작성" 흐름을 명확히 볼 수 있다.

## 6. 왜 Spring Boot polling + SSE 구조인가

- 브라우저 구현이 단순하다.
- 외부 AI 백엔드가 polling 기반 API만 제공해도 프론트는 영향이 적다.
- 추후 FastAPI가 다른 실제 AI 서버로 바뀌어도 브라우저 계약은 유지된다.
- SSE는 서버 -> 브라우저 단방향 상태 전달에 충분하다.
- orchestration 책임을 Spring Boot 한 곳에 모을 수 있다.

## 7. 주요 코드 포인트

### React
- `frontend-react/src/App.tsx`
- `frontend-react/src/api.ts`
- `frontend-react/src/types.ts`

### Spring Boot
- `backend-spring/src/main/java/com/example/inference/controller/InferenceController.java`
- `backend-spring/src/main/java/com/example/inference/service/InferenceService.java`
- `backend-spring/src/main/java/com/example/inference/service/InferencePollingService.java`
- `backend-spring/src/main/java/com/example/inference/sse/EmitterRegistry.java`
- `backend-spring/src/main/java/com/example/inference/fastapi/FastApiClient.java`

### FastAPI
- `backend-fastapi/app/main.py`
- `backend-fastapi/app/job_store.py`
- `backend-fastapi/app/models.py`

## 8. 운영/확장 시 고려사항

- 현재 job/session 저장소는 모두 메모리 기반이라 재시작 시 유실된다.
- 현재 SSE 연결은 단일 emitter 기준이라 다중 구독 시 정책이 필요하다.
- 현재 polling 주기와 timeout은 데모 기준이다.
- 현재 상태 문자열은 한글 literal이라 인코딩과 계약 관리가 중요하다.
- 실제 서비스로 갈 경우 persistent store, retry, trace id, auth, cancellation을 추가해야 한다.
