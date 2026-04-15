# SSE 기반 추론 Mockup 프로젝트

## 프로젝트 개요
React, Spring Boot, FastAPI로 구성된 SSE 기반 추론 mockup이다.  
프론트는 Spring Boot만 호출하고, Spring Boot가 FastAPI를 3초 주기로 polling한 뒤 SSE로 결과를 push한다.

## 전체 아키텍처 설명
- `frontend-react`: 입력 폼, 편집형 grid, 추론 요청, SSE 수신
- `backend-spring`: 추론 요청 수신, FastAPI job 생성, 상태 polling, SSE push
- `backend-fastapi`: 메모리 기반 mock AI backend, 20초~30초 랜덤 작업, 20% 에러

흐름:
1. React가 `POST /api/inference/request` 호출
2. Spring Boot가 FastAPI `POST /agent-jobs` 호출
3. FastAPI가 즉시 `접수완료` 반환
4. React가 Spring Boot SSE `GET /api/inference/stream/{jobId}` 연결
5. Spring Boot가 백그라운드에서 FastAPI 상태를 3초마다 polling
6. 완료면 결과 조회 후 SSE `result` 이벤트 push
7. 에러면 SSE `error` 이벤트 push

## 실행 순서
1. FastAPI 실행
2. Spring Boot 실행
3. React 실행

또는 루트에서 한 번에 실행:
```powershell
.\start-all.ps1
```

## React 실행 방법
경로: `frontend-react`

```powershell
cd frontend-react
npm install
npm run dev
```

기본 포트: `5173`

## Spring Boot 실행 방법
경로: `backend-spring`

```powershell
cd backend-spring
.\gradlew.bat bootRun
```

기본 포트: `8080`

## FastAPI 실행 방법
경로: `backend-fastapi`

```powershell
cd backend-fastapi
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
python run.py
```

기본 포트: `8000`

## Python venv 생성/활성화 방법
```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
```

비활성화:
```powershell
deactivate
```

## SSE 흐름 설명
- 프론트는 polling하지 않는다.
- 프론트는 Spring Boot SSE만 수신한다.
- Spring Boot는 FastAPI 상태를 polling한다.
- 상태가 `추론 완료`가 되면 즉시 결과 API를 조회하고 `result` 이벤트를 보낸다.
- 상태가 `Agent 에러`, `기타 에러`면 `error` 이벤트를 보낸다.

## 왜 프론트 polling 이 아니라 Spring Boot polling + SSE push 인지 설명
- 브라우저는 단일 SSE 연결만 유지하면 된다.
- FastAPI polling 책임을 서버로 몰아 외부 AI backend 계약 변경을 프론트에서 숨길 수 있다.
- 요청 스레드를 오래 잡지 않고 비동기 scheduler로 처리하므로 Spring Boot가 중간 orchestration 계층 역할을 안정적으로 수행한다.

## 포트 정보
- React: `5173`
- Spring Boot: `8080`
- FastAPI: `8000`

## 테스트 시나리오
1. React 화면 진입 시 담보, 위험, LOL, DED 편집 영역이 바로 보인다.
2. 사용자가 필드를 수정할 수 있다.
3. `추론` 버튼 클릭 시 즉시 `접수완료` 상태와 jobId가 표시된다.
4. 입력 필드와 grid가 잠기고 SSE 연결이 열린다.
5. Spring Boot가 FastAPI를 3초마다 polling한다.
6. 약 20초~30초 뒤 완료 또는 에러가 발생한다.
7. 완료 시 화면 필드와 grid가 더미 결과 JSON으로 바뀐다.
8. 완료 또는 에러 후 다시 수동 편집 가능해진다.

## 20% 에러 발생 구조 설명
- FastAPI `background task`가 각 job마다 랜덤 작업 시간을 가진다.
- 완료 시점에 `random.random() < 0.2`면 에러로 종료한다.
- 에러 상태는 `Agent 에러` 또는 `기타 에러` 중 하나를 랜덤 선택한다.

## 추론 완료 후 결과 JSON 이 어떻게 React 입력 화면에 반영되는지 설명
- FastAPI `GET /agent-jobs/{jobId}/result`가 `coverages`, `risks`, `lolConditions`, `dedConditions`를 반환한다.
- Spring Boot가 이 값을 SSE `result` 이벤트 payload에 담아 보낸다.
- React `src/App.tsx`에서 `result` 이벤트를 받아 폼 state를 전체 갱신한다.
- 갱신된 값이 담보/위험 input과 LOL/DED table에 바로 반영된다.

## 핵심 파일 목록
- `frontend-react/src/App.tsx`
- `frontend-react/src/api.ts`
- `backend-spring/src/main/java/com/example/inference/controller/InferenceController.java`
- `backend-spring/src/main/java/com/example/inference/service/InferenceService.java`
- `backend-spring/src/main/java/com/example/inference/service/InferencePollingService.java`
- `backend-spring/src/main/java/com/example/inference/sse/EmitterRegistry.java`
- `backend-spring/src/main/java/com/example/inference/fastapi/FastApiClient.java`
- `backend-fastapi/app/main.py`
- `backend-fastapi/app/job_store.py`

## SSE 흐름이 이어지는 핵심 파일 설명
- React SSE 연결: `frontend-react/src/App.tsx`
- Spring SSE endpoint: `backend-spring/.../InferenceController.java`
- emitter 관리: `backend-spring/.../EmitterRegistry.java`
- FastAPI polling 및 완료/에러 push: `backend-spring/.../InferencePollingService.java`

## 추론 결과 JSON 이 React 화면 어디에 반영되는지 설명
- `frontend-react/src/App.tsx`
  - `coverages` -> 담보 입력 영역
  - `risks` -> 위험 입력 영역
  - `lolConditions` -> LOL 조건 Grid
  - `dedConditions` -> DED 조건 Grid

## 추후 WebSocket 으로 바꾸려면 어디를 바꾸면 되는지 간단 메모
- React의 `EventSource` 구간을 WebSocket client로 교체
- Spring Boot의 `SseEmitter` 및 `EmitterRegistry`를 WebSocket session 관리로 교체
- `InferencePollingService`는 그대로 유지 가능하며, push 채널만 SSE에서 WebSocket으로 변경하면 된다.
