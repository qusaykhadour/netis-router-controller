# Netis Modern UI and Phases 3–5 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (or subagent-driven-development) to implement this plan task-by-task.

**Goal:** Complete the local implementation of phases 3–5 with a modern Netis-inspired Material 3 UI, while keeping live-router writes disabled until the user performs the documented manual verification.

**Architecture:** Preserve the existing verified read-only CGI/repository stack. Add a typed `RouterOperationGateway` whose default implementation rejects live writes unless an explicit verification gate is enabled; use fake gateways in unit tests. Add app-side WorkManager scheduling and diagnostic/reboot command builders without invoking them against the live router. Refresh Compose around sky-blue semantic tokens, a daily dashboard, and organized read/write-capable settings cards.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Hilt, Room, WorkManager, OkHttp, JUnit, Android instrumentation, Windows `git.exe`, Android CLI/Device Hub.

**Spec:** `docs/design.md`, `docs/router-api.md`, `docs/IMPLEMENTATION_PLAN.md`, and `docs/WORK_STATUS.md`.

> **Status:** This is a working plan, not an acceptance report. The initial operation model has no live transport or enable switch and is not connected to the app's screens. Before wiring a write, add endpoint-specific acknowledgement, bounded status polling, authenticated read-back, confirmation, and redacted history. See `docs/WORK_STATUS.md` for verified outcomes.

## Global Constraints

- No router write, reboot, Wi-Fi change, MAC block, QoS change, or diagnostic start is sent to `192.168.1.1` in this run.
- Every production write goes through a single-flight gateway and a verification gate; disabled is the default.
- No secrets are logged, cached, exported, or rendered; Wi-Fi passwords remain masked and are entered only for explicit future tests.
- Only endpoints and fields documented in `docs/router-api.md` are represented.
- TDD: each new production behavior has a failing unit test before implementation, then the full unit suite is rerun.
- Each phase is committed and pushed with `git.exe`; `docs/WORK_STATUS.md` records what is implemented versus live-unverified.

## Review Focus

- Disabled live-write gate must reject before HTTP and never mutate router state.
- MAC block must reject the managing/unknown device and require blacklist mode.
- Wi-Fi write form must echo all current fields and keep passwords masked.
- WorkManager restore must be idempotent and remain safe after process death.
- Arabic/English layout must preserve RTL for prose while keeping IP/MAC values LTR.

### Task 1: Phase 3 typed operation gateway

**Files:** Create `data/operations/RouterOperationGateway.kt`, `OperationModels.kt`, `OperationExecutor.kt`, `data/operations/NetisOperationGateway.kt`; modify `RouterApi` only if a read-back contract is needed; test under `app/src/test/.../data/operations`.

**Interfaces:** `RouterOperationGateway.execute(OperationRequest): ApiResult<OperationReceipt>`; `OperationExecutor.run(request)` serializes operations; command builders produce documented `skk_set.cgi` field maps but the default gate returns `NotEnabled` before transport.

- [ ] Write failing tests for single-flight, disabled gate, MAC validation, QoS Mbps fields, Wi-Fi full-form echo, and diagnostic field shape.
- [ ] Run focused tests and observe the expected failures.
- [ ] Implement the minimal typed models, validators, executor, and disabled gateway.
- [ ] Run focused and full unit tests.
- [ ] Commit `feat: add gated router operations`.

### Task 2: Phase 3 app flows and temporary unblock

**Files:** Create `domain/blocking/BlockPolicy.kt`, `domain/blocking/TemporaryUnblockWorker.kt`, operation history helpers; modify device detail/settings view models and Hilt modules; tests and WorkManager tests.

- [ ] Add failing tests for target eligibility, confirmation state, idempotent restore, and no router call when the gate is disabled.
- [ ] Implement the local policy, history, scheduled restore, and UI state wiring.
- [ ] Run tests and commit `feat: add safe block and restore flows`.

### Task 3: Phase 4 monitoring and diagnostics surface

**Files:** Create a periodic worker, diagnostic/reboot view models and command builders; add settings routes/cards; add tests.

- [ ] Add failing tests for 15-minute scheduling, diagnostic Ping/Tracert values, reboot command shape, and explicit confirmation state.
- [ ] Implement read-only/background monitoring and gated command surfaces.
- [ ] Run tests and commit `feat: add gated monitoring and diagnostics`.

### Task 4: Netis Signature Modern UI

**Files:** Modify theme, strings, login/dashboard/devices/detail/Wi-Fi/usage/settings screens and shared components; add UI tests where practical.

- [ ] Add failing UI/content tests for semantic sky-blue tokens, daily dashboard cards, bilingual labels, and hidden unsupported features.
- [ ] Implement light/dark Material 3 scheme, dashboard hierarchy, quick actions, organized settings, and Arabic/English resources.
- [ ] Run unit and instrumentation/content tests; commit `feat: ship Netis Signature Modern UI`.

### Task 5: Phase 5 hardening and delivery

**Files:** Update docs, manifest/backup/R8 configuration if required, tests, and `docs/TEST_REPORT.md`.

- [ ] Add/adjust tests for lifecycle, security redaction, RTL, and export boundaries.
- [ ] Run full unit, Android instrumentation, lint/build/preflight checks available locally.
- [ ] Install on the connected device, inspect layout and screenshots in Arabic and English via Android CLI/Device Hub, without touching router settings.
- [ ] Update `WORK_STATUS.md`, final deferred live-write checklist, commit `chore: harden and document phases 3 to 5`, and push with native Git for Windows.
