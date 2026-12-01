// HAVE 상태·퍼포먼스·스트레스·동시 승인 무결성 Test Driver (최종 발표 테스트 인수인계 5~6절)
//
// 사용법:
//   1) 테스트 서버 기동 (예: run-stub.bat 또는 run-jdbc.bat, 격리된 파일 저장소 권장)
//   2) cd have-project && node tools/perf-stress-driver.mjs --base http://localhost:8080 --profile stub --files .have-data/files-test
//
// 옵션:
//   --base     서버 주소 (기본: http://localhost:8080)
//   --profile  실행 프로필 라벨 (기본: stub)
//   --files    S6 파일 변조 확인용 파일 저장소 경로 (기본: ../.have-data/files)
//   --out      결과 JSON 저장 경로 (기본: .have-data/perf-stress-result.json)
import { randomUUID } from 'node:crypto';
import { mkdir, readdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { performance } from 'node:perf_hooks';
import { fileURLToPath } from 'node:url';
import {
  ANSWER, createClient, createFlow, createPdf, DISCLOSURE,
  getDate, getForm, getOption, getRequestBody, getSha256, IDS, RISK
} from './have-client.mjs';

const BASE = getOption('--base') || 'http://localhost:8080';
const PROFILE = getOption('--profile') || 'stub';
const FILES = getOption('--files') || path.join(path.dirname(fileURLToPath(import.meta.url)), '../.have-data/files');
const OUT = getOption('--out') || path.join(path.dirname(fileURLToPath(import.meta.url)), '../.have-data/perf-stress-result.json');

const client = createClient(BASE);
const { send, call } = client;
const flow = createFlow(client);

const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));

function percentile(sorted, p) {
  if (!sorted.length) return 0;
  const idx = Math.ceil((p / 100) * sorted.length) - 1;
  return sorted[Math.max(0, Math.min(sorted.length - 1, idx))];
}

function round(n, digits = 3) {
  return Number(n.toFixed(digits));
}

function maskToken(token) {
  if (!token || token.length < 8) return '***';
  return `${token.slice(0, 4)}...${token.slice(-4)} (len=${token.length})`;
}

async function getIssuedTimed(certificateId, pollIntervalMs = 200, maxWaitMs = 15000) {
  const start = performance.now();
  let polls = 0;
  while (performance.now() - start < maxWaitMs) {
    polls += 1;
    const cert = await call('author', 'GET', `/api/certificates/${certificateId}`);
    if (cert.signingState !== 'PENDING') {
      return { cert, elapsedMs: performance.now() - start, polls, pollIntervalMs };
    }
    await sleep(pollIntervalMs);
  }
  throw new Error(`증명서 발급 대기 시간 초과 (${maxWaitMs}ms)`);
}

// ── 1. 상태 테스트 상세 추적 (S1, S2, S3, S6, S10 금지 전이) ───────────────
async function runStateTrace() {
  const transitions = [];
  const log = row => transitions.push(row);

  // S1 정상 흐름
  const pdf1 = createPdf();
  const hash1 = getSha256(pdf1);
  const work = await call('author', 'POST', '/api/works', { body: { title: `상태추적 S1 ${randomUUID().slice(0, 6)}`, aiDisclosureDraft: DISCLOSURE } });
  const v1Res = await send('author', 'POST', `/api/works/${work.workId}/versions`, {
    form: getForm([['file', pdf1, 's1.pdf'], ['data', { fileHash: hash1, changeReason: null, aiDisclosure: DISCLOSURE }]])
  });
  const v1Id = v1Res.body.versionId;
  log({
    scenario: 'S1', object: `WorkVersion #${v1Id} (v1)`, before: 'NONE (DRAFT 경유)',
    callRole: 'POST /api/works/{id}/versions (작성자)', expected: 'SUBMITTED', actual: v1Res.body.status,
    http: v1Res.status, sideEffect: 'UPLOAD_VERSION 이력 기록'
  });

  await call('author', 'POST', `/api/versions/${v1Id}/contributions`, { body: { stage: 'DRAFT', actorType: 'AI', note: '초안 작성' } });
  await call('author', 'POST', `/api/versions/${v1Id}/risk-assessments`, { body: RISK });
  const reqRes = await send('author', 'POST', `/api/versions/${v1Id}/review-requests`, { body: getRequestBody() });
  const reqId = reqRes.body.requestId;
  const v1AfterReq = (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0];
  const revNotifs1 = await call('reviewer', 'GET', '/api/notifications');
  const hasReqNotif = revNotifs1.some(n => n.type === 'REVIEW_REQUESTED' && n.versionId === v1Id);
  log({
    scenario: 'S1', object: `WorkVersion #${v1Id} (v1)`, before: 'SUBMITTED',
    callRole: 'POST /api/versions/{id}/review-requests (작성자)', expected: 'CHALLENGE_PENDING', actual: v1AfterReq.status,
    http: reqRes.status, sideEffect: `REQUEST_REVIEW 이력, 검토자 REVIEW_REQUESTED 알림=${hasReqNotif}`
  });

  const challenges = await call('author', 'GET', `/api/review-requests/${reqId}/challenges`);
  const ansRes = await send('author', 'POST', `/api/review-requests/${reqId}/answers/submit`, {
    body: { answers: challenges.map(c => ({ challengeId: c.challengeId, answer: ANSWER, confidence: 'HIGH' })) }
  });
  const v1AfterAns = (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0];
  log({
    scenario: 'S1', object: `WorkVersion #${v1Id} (v1)`, before: 'CHALLENGE_PENDING',
    callRole: 'POST /api/review-requests/{id}/answers/submit (작성자)', expected: 'REVIEW_PENDING', actual: v1AfterAns.status,
    http: ansRes.status, sideEffect: 'SUBMIT_ANSWERS 이력, 검토자 ANSWERS_SUBMITTED 알림'
  });

  const startRes = await send('reviewer', 'POST', `/api/review-requests/${reqId}/review/start`);
  const v1AfterStart = (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0];
  log({
    scenario: 'S1', object: `WorkVersion #${v1Id} (v1)`, before: 'REVIEW_PENDING',
    callRole: 'POST /api/review-requests/{id}/review/start (검토자)', expected: 'IN_REVIEW', actual: v1AfterStart.status,
    http: startRes.status, sideEffect: `START_REVIEW 이력, Review state=${startRes.body.request.review.state}`
  });

  const passRes = await send('reviewer', 'POST', `/api/review-requests/${reqId}/review/submit`, {
    body: {
      evaluations: challenges.map(c => ({ challengeId: c.challengeId, score: 2, reason: '정확히 설명했어요.', critical: false })),
      checks: startRes.body.request.review.checks.map(c => ({ itemId: c.itemId, checked: true })),
      memo: '확인했어요.'
    }
  });
  const v1AfterPass = (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0];
  log({
    scenario: 'S1', object: `WorkVersion #${v1Id} (v1)`, before: 'IN_REVIEW',
    callRole: 'POST /api/review-requests/{id}/review/submit (검토자)', expected: 'APPROVAL_PENDING', actual: v1AfterPass.status,
    http: passRes.status, sideEffect: 'PASS_REVIEW 이력, 승인자 APPROVAL_REQUESTED 알림'
  });

  // S10 금지 전이: 잘못된 잠금 번호(revision - 1)로 승인 시도
  const ac = await call('approver', 'GET', `/api/versions/${v1Id}/approval-case`);
  const wrongKey = randomUUID();
  const badApprove = await send('approver', 'POST', `/api/approval-cases/${ac.caseId}/approve`, {
    body: { expectedRevision: ac.revision - 1 }, headers: { 'Idempotency-Key': wrongKey }
  });
  const v1AfterBad = (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0];
  const acAfterBad = await call('approver', 'GET', `/api/versions/${v1Id}/approval-case`);
  log({
    scenario: 'S10(금지전이)', object: `WorkVersion #${v1Id} / ApprovalCase #${ac.caseId}`,
    before: `APPROVAL_PENDING / PENDING (rev=${ac.revision})`,
    callRole: `POST /api/approval-cases/${ac.caseId}/approve (승인자, expectedRevision=${ac.revision - 1})`,
    expected: '거절(409) · 상태 유지(APPROVAL_PENDING / PENDING)',
    actual: `${v1AfterBad.status} / ${acAfterBad.state} (rev=${acAfterBad.revision})`,
    http: badApprove.status, sideEffect: `승인 미생성(approval=${acAfterBad.approval}), 오류="${badApprove.body?.message}"`
  });

  // 정상 승인 → 증명서 PENDING → READY
  const okKey = randomUUID();
  const okApprove = await send('approver', 'POST', `/api/approval-cases/${ac.caseId}/approve`, {
    body: { expectedRevision: ac.revision }, headers: { 'Idempotency-Key': okKey }
  });
  const certId = okApprove.body.certificateId;
  const v1AfterApprove = (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0];
  const certBefore = await call('author', 'GET', `/api/certificates/${certId}`);
  log({
    scenario: 'S1', object: `WorkVersion #${v1Id} / ApprovalCase #${ac.caseId}`, before: 'APPROVAL_PENDING / PENDING',
    callRole: 'POST /api/approval-cases/{id}/approve (승인자)', expected: 'APPROVED / APPROVED',
    actual: `${v1AfterApprove.status} / ${okApprove.body.state}`,
    http: okApprove.status, sideEffect: `APPROVE 이력, Certificate #${certId} 초기 signingState=${certBefore.signingState}`
  });

  const issued = await getIssuedTimed(certId, 200);
  const authorNotifs = await call('author', 'GET', '/api/notifications');
  const issuedNotif = authorNotifs.some(n => n.type === 'CERTIFICATE_ISSUED' && n.versionId === v1Id);
  log({
    scenario: 'S1', object: `Certificate #${certId}`, before: 'PENDING',
    callRole: 'CertificateIssuer 스케줄러 (비동기 서명)', expected: 'READY', actual: issued.cert.signingState,
    http: 200, sideEffect: `ISSUE_CERTIFICATE 이력, 작성자 CERTIFICATE_ISSUED 알림=${issuedNotif} (${round(issued.elapsedMs, 1)}ms)`
  });

  // S2 수정 요청 → 재제출(근거 그대로)
  const w2 = await flow.createVersion(`상태추적 S2 ${randomUUID().slice(0, 6)}`);
  const req2 = await flow.requestReview(w2.versionId);
  await flow.answer(req2);
  const fb2 = await flow.requestRevision(req2, [{ targetSection: '3장 2절', content: '출처 보완' }]);
  const w2v1 = (await call('author', 'GET', `/api/works/${w2.workId}`)).versions[0];
  log({
    scenario: 'S2', object: `WorkVersion #${w2.versionId} (v1)`, before: 'IN_REVIEW',
    callRole: 'POST /api/review-requests/{id}/review/revision-request (검토자)', expected: 'REVISION_REQUIRED', actual: w2v1.status,
    http: 200, sideEffect: `REQUEST_REVISION 이력, revisionRound=${w2v1.revisionRound.state}`
  });
  const resub2 = await send('author', 'POST', `/api/works/${w2.workId}/resubmissions`, {
    form: getForm([['file', createPdf(), 's2_v2.pdf'], ['data', {
      fileHash: null, changeNote: '출처 보완 완료', response: '',
      responses: [{ feedbackItemId: fb2[0].feedbackItemId, applied: true, response: '출처 추가' }], basis: null
    }]])
  });
  const w2After = await call('author', 'GET', `/api/works/${w2.workId}`);
  log({
    scenario: 'S2', object: `WorkVersion #${resub2.body.version.versionId} (v2, basisChanged=false)`,
    before: `v1 REVISION_REQUIRED`,
    callRole: 'POST /api/works/{id}/resubmissions (작성자, basis=null)', expected: 'v2 REVIEW_PENDING (v1 유지)',
    actual: `v2 ${resub2.body.version.status} (v1 ${w2After.versions[0].status})`,
    http: resub2.status, sideEffect: 'RESUBMIT 이력, 검토자 RESUBMITTED 알림, v1 revisionRound=SUBMITTED'
  });

  // S3 수정 요청 → 재제출(근거 변경)
  const w3 = await flow.createVersion(`상태추적 S3 ${randomUUID().slice(0, 6)}`);
  const req3 = await flow.requestReview(w3.versionId);
  await flow.answer(req3);
  const fb3 = await flow.requestRevision(req3, [{ targetSection: '4장', content: '근거 추가' }]);
  const resub3 = await send('author', 'POST', `/api/works/${w3.workId}/resubmissions`, {
    form: getForm([['file', createPdf(), 's3_v2.pdf'], ['data', {
      fileHash: null, changeNote: '새 웹 근거 추가', response: '',
      responses: [{ feedbackItemId: fb3[0].feedbackItemId, applied: true, response: '근거 추가함' }],
      basis: { aiDisclosure: DISCLOSURE, evidences: [{ type: 'WEB_SOURCE', title: '새 근거', uri: 'https://example.com/new-basis' }] }
    }]])
  });
  const w3After = await call('author', 'GET', `/api/works/${w3.workId}`);
  log({
    scenario: 'S3', object: `WorkVersion #${resub3.body.version.versionId} (v2, basisChanged=true)`,
    before: 'v1 REVISION_REQUIRED',
    callRole: 'POST /api/works/{id}/resubmissions (작성자, 새 WEB_SOURCE 추가)', expected: 'v2 CHALLENGE_PENDING (v1 유지)',
    actual: `v2 ${resub3.body.version.status} (v1 ${w3After.versions[0].status})`,
    http: resub3.status, sideEffect: 'RESUBMIT 이력("근거 변경 → 이해 확인 다시"), 답변 제출 전 검토자 미알림'
  });

  // S6 저장된 PDF 변조 시 검토 중지
  const w6 = await flow.createVersion(`상태추적 S6 ${randomUUID().slice(0, 6)}`);
  const req6 = await flow.requestReview(w6.versionId);
  await flow.answer(req6);
  const folder6 = path.join(FILES, `w${w6.workId}`, 'v1');
  let targetFile = null;
  try {
    for (const f of await readdir(folder6, { withFileTypes: true })) {
      if (f.isFile() && getSha256(await readFile(path.join(folder6, f.name))) === getSha256(w6.pdf)) {
        targetFile = f.name;
      }
    }
  } catch {}
  if (targetFile) {
    const fullPath = path.join(folder6, targetFile);
    await writeFile(fullPath, Buffer.concat([w6.pdf, Buffer.from('TAMPER')]));
    try {
      const haltRes = await send('reviewer', 'POST', `/api/review-requests/${req6}/review/start`);
      const w6Status = (await call('author', 'GET', `/api/works/${w6.workId}`)).versions[0].status;
      const w6Hist = await call('reviewer', 'GET', `/api/works/${w6.workId}/history`);
      log({
        scenario: 'S6(해시불일치)', object: `WorkVersion #${w6.versionId} / Review #${haltRes.body.request.review.reviewId}`,
        before: 'REVIEW_PENDING / NONE',
        callRole: 'POST /api/review-requests/{id}/review/start (검토자, 저장 파일 변조)',
        expected: '버전 REVIEW_PENDING 유지 / 검토 HALTED',
        actual: `버전 ${w6Status} / 검토 ${haltRes.body.request.review.state} (halted=${haltRes.body.halted})`,
        http: haltRes.status, sideEffect: `최신 이력=${w6Hist[0].action}, 메시지="${haltRes.body.message}"`
      });
    } finally {
      await writeFile(fullPath, w6.pdf);
    }
  } else {
    log({
      scenario: 'S6(해시불일치)', object: `WorkVersion #${w6.versionId}`,
      before: 'REVIEW_PENDING', callRole: '파일 변조 시도', expected: 'HALTED',
      actual: `파일 폴더 미발견: ${folder6}`, http: 0, sideEffect: '확인 불가'
    });
  }

  return transitions;
}

// ── 2. S1 전체 흐름 소요 시간 측정 ─────────────────────────────────────────
async function measureS1Flow() {
  const steps = [];
  const t0 = performance.now();
  const mark = async (name, fn) => {
    const s = performance.now();
    const res = await fn();
    steps.push({ step: name, durationMs: round(performance.now() - s, 2) });
    return res;
  };

  const pdf = createPdf();
  const hash = getSha256(pdf);
  const work = await mark('POST /api/works', () => call('author', 'POST', '/api/works', { body: { title: `성능측정 S1 ${randomUUID().slice(0, 6)}`, aiDisclosureDraft: DISCLOSURE } }));
  const version = await mark('POST /api/works/{id}/versions', () => call('author', 'POST', `/api/works/${work.workId}/versions`, {
    form: getForm([['file', pdf, 'perf_s1.pdf'], ['data', { fileHash: hash, changeReason: null, aiDisclosure: DISCLOSURE }]])
  }));
  await mark('POST contributions + evidences', async () => {
    await call('author', 'POST', `/api/versions/${version.versionId}/contributions`, { body: { stage: 'DRAFT', actorType: 'AI', note: '초안' } });
    await call('author', 'POST', `/api/versions/${version.versionId}/evidences`, {
      form: getForm([['data', { type: 'WEB_SOURCE', title: '근거', uri: 'https://example.com/perf' }]])
    });
  });
  const reqId = await mark('POST risk-assessments + review-requests', async () => {
    await call('author', 'POST', `/api/versions/${version.versionId}/risk-assessments`, { body: RISK });
    return (await call('author', 'POST', `/api/versions/${version.versionId}/review-requests`, { body: getRequestBody() })).requestId;
  });
  await mark('GET challenges + POST answers/submit', () => flow.answer(reqId));
  await mark('POST review/start + review/submit', () => flow.passReview(reqId));
  const approved = await mark('GET approval-case + POST approve', () => flow.approve(version.versionId));
  const issued = await mark('Poll certificate PENDING -> READY (interval=200ms)', () => getIssuedTimed(approved.certificateId, 200));
  const link = await mark('POST share-links', () => flow.share(approved.certificateId, null));
  const verified = await mark('POST /api/public/verifications', () => send(null, 'POST', '/api/public/verifications', { body: { token: link.token, fileHash: hash } }));
  const totalMs = performance.now() - t0;

  return {
    startPoint: 'POST /api/works (작업 생성 시작)',
    endPoint: 'POST /api/public/verifications (공개 검증 응답 수신 완료)',
    pollIntervalMs: issued.pollIntervalMs,
    issueReadyMs: round(issued.elapsedMs, 2),
    issueReadyPolls: issued.polls,
    totalMs: round(totalMs, 2),
    totalSec: round(totalMs / 1000, 3),
    verifyOk: verified.status === 200 && verified.body?.signature === 'PASS' && verified.body?.effect === 'VALID' && verified.body?.file === 'MATCH',
    workId: work.workId,
    certificateId: approved.certificateId,
    tokenMasked: maskToken(link.token),
    steps,
    _raw: { workId: work.workId, token: link.token, fileHash: hash }
  };
}

// ── 3. 일정 요청률(Constant RPS) 부하 실행기 ──────────────────────────────
async function runLoadStage({ stageId, targetRps, durationSec, timeoutMs, token, fileHash }) {
  const url = `${BASE}/api/public/verifications`;
  const payload = JSON.stringify({ token, fileHash });
  const totalScheduled = Math.round(targetRps * durationSec);
  const intervalMs = 1000 / targetRps;

  const latenciesMs = [];
  let sent = 0;
  let unsent = 0;
  let completed = 0;
  let success = 0;
  const failures = { httpError: 0, httpStatusCounts: {}, verdictMismatch: 0, timeout: 0, networkError: 0 };

  const inFlight = [];
  const startWall = performance.now();
  const endScheduledWall = startWall + durationSec * 1000;

  for (let i = 0; i < totalScheduled; i++) {
    const targetTime = startWall + i * intervalMs;
    const now = performance.now();
    if (now > endScheduledWall + 1000) {
      unsent = totalScheduled - i;
      break;
    }
    if (targetTime > now) {
      await sleep(targetTime - now);
    }
    sent += 1;
    const reqStart = performance.now();
    const p = (async () => {
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), timeoutMs);
      try {
        const res = await fetch(url, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: payload,
          signal: controller.signal
        });
        const text = await res.text();
        const elapsed = performance.now() - reqStart;
        completed += 1;
        latenciesMs.push(elapsed);
        if (res.status !== 200) {
          failures.httpError += 1;
          failures.httpStatusCounts[res.status] = (failures.httpStatusCounts[res.status] || 0) + 1;
        } else {
          let body;
          try { body = JSON.parse(text); } catch { body = null; }
          if (body && body.signature === 'PASS' && body.effect === 'VALID' && body.file === 'MATCH') {
            success += 1;
          } else {
            failures.verdictMismatch += 1;
          }
        }
      } catch (err) {
        const elapsed = performance.now() - reqStart;
        completed += 1;
        latenciesMs.push(elapsed);
        if (err.name === 'AbortError') {
          failures.timeout += 1;
        } else {
          failures.networkError += 1;
        }
      } finally {
        clearTimeout(timer);
      }
    })();
    inFlight.push(p);
  }

  await Promise.all(inFlight);
  const actualDurationSec = (performance.now() - startWall) / 1000;
  const failed = sent - success;
  latenciesMs.sort((a, b) => a - b);

  const p50Ms = percentile(latenciesMs, 50);
  const p95Ms = percentile(latenciesMs, 95);
  const maxMs = latenciesMs.length ? latenciesMs[latenciesMs.length - 1] : 0;
  const meanMs = latenciesMs.length ? latenciesMs.reduce((a, b) => a + b, 0) / latenciesMs.length : 0;

  return {
    stageId,
    targetRps,
    plannedCount: totalScheduled,
    sent,
    unsent,
    completed,
    success,
    failed,
    durationSec: round(actualDurationSec, 3),
    actualRps: round(sent / actualDurationSec, 2),
    successThroughput: round(success / actualDurationSec, 2),
    errorRatePct: round(sent ? (failed / sent) * 100 : 0, 2),
    sampleCount: latenciesMs.length,
    p50Ms: round(p50Ms, 2),
    p95Ms: round(p95Ms, 2),
    meanMs: round(meanMs, 2),
    maxMs: round(maxMs, 2),
    p50Sec: round(p50Ms / 1000, 4),
    p95Sec: round(p95Ms / 1000, 4),
    failures
  };
}

// ── 4. 동시 승인 무결성 보조 검사 ──────────────────────────────────────────
async function runConcurrentApprovalCheck(concurrency = 10) {
  const work = await flow.createVersion(`동시승인검사 ${randomUUID().slice(0, 6)}`);
  const reqId = await flow.requestReview(work.versionId);
  await flow.answer(reqId);
  await flow.passReview(reqId);
  const ac = await call('approver', 'GET', `/api/versions/${work.versionId}/approval-case`);
  const idemKey = randomUUID();

  // 미리 승인자 토큰 확보
  await call('approver', 'GET', '/api/auth/me');

  const t0 = performance.now();
  const responses = await Promise.all(Array.from({ length: concurrency }, () =>
    send('approver', 'POST', `/api/approval-cases/${ac.caseId}/approve`, {
      body: { expectedRevision: ac.revision },
      headers: { 'Idempotency-Key': idemKey }
    })
  ));
  const elapsedMs = performance.now() - t0;

  const statusCounts = {};
  const approvalIds = new Set();
  const certificateIds = new Set();
  const errorMessages = [];
  for (const r of responses) {
    statusCounts[r.status] = (statusCounts[r.status] || 0) + 1;
    if (r.status === 200) {
      if (r.body?.approval?.approvalId) approvalIds.add(r.body.approval.approvalId);
      if (r.body?.certificateId) certificateIds.add(r.body.certificateId);
    } else {
      errorMessages.push({ status: r.status, message: r.body?.message || String(r.body) });
    }
  }

  let issuedState = null;
  const certId = [...certificateIds][0];
  if (certId) {
    const issued = await getIssuedTimed(certId, 200);
    issuedState = issued.cert.signingState;
  }

  const history = await call('author', 'GET', `/api/works/${work.workId}/history?type=approval`);
  const approveEvents = history.filter(e => e.action === 'APPROVE');
  const issueEvents = history.filter(e => e.action === 'ISSUE_CERTIFICATE');
  const finalCase = await call('approver', 'GET', `/api/versions/${work.versionId}/approval-case`);

  return {
    workId: work.workId,
    caseId: ac.caseId,
    expectedRevision: ac.revision,
    concurrency,
    elapsedMs: round(elapsedMs, 2),
    statusCounts,
    uniqueApprovalIds: [...approvalIds],
    uniqueCertificateIds: [...certificateIds],
    finalCaseState: finalCase.state,
    certificateSigningState: issuedState,
    approveAuditCount: approveEvents.length,
    issueAuditCount: issueEvents.length,
    errorSample: errorMessages.slice(0, 5)
  };
}

// ── 메인 실행 ──────────────────────────────────────────────────────────────
await client.requireServer();
const health = await (await fetch(`${BASE}/api/health`)).json();
const startedAt = new Date().toISOString();
console.log(`[시작] ${startedAt} | base=${BASE} | health=${JSON.stringify(health)}`);

console.log('\n[1/4] 상태 전이 상세 추적 실행...');
const stateTrace = await runStateTrace();
console.log(`  완료: ${stateTrace.length}건 기록`);

console.log('\n[2/4] S1 전체 흐름 소요 시간 측정...');
const s1Perf = await measureS1Flow();
const { workId: loadWorkId, token: loadToken, fileHash: loadHash } = s1Perf._raw;
delete s1Perf._raw;
console.log(`  완료: 총 ${s1Perf.totalSec}초 (${s1Perf.totalMs}ms), 발급 READY=${s1Perf.issueReadyMs}ms (poll=${s1Perf.pollIntervalMs}ms)`);

const getVerifyAuditCount = async () => (await call('author', 'GET', `/api/works/${loadWorkId}/history`)).filter(e => e.action === 'VERIFY').length;
const verifyBeforeWarmup = await getVerifyAuditCount();

console.log('\n[3/4] 퍼포먼스 및 스트레스 테스트 (POST /api/public/verifications)...');
const warmup = await runLoadStage({ stageId: 'WARMUP', targetRps: 20, durationSec: 5, timeoutMs: 5000, token: loadToken, fileHash: loadHash });
console.log(`  WARMUP: sent=${warmup.sent}, ok=${warmup.success}, p95=${warmup.p95Ms}ms`);

const verifyBeforePerf = await getVerifyAuditCount();
const perfRun1 = await runLoadStage({ stageId: 'PERF-RUN1', targetRps: 50, durationSec: 15, timeoutMs: 5000, token: loadToken, fileHash: loadHash });
console.log(`  PERF-RUN1: target=50rps, actual=${perfRun1.actualRps}rps, throughput=${perfRun1.successThroughput}/s, p50=${perfRun1.p50Ms}ms, p95=${perfRun1.p95Ms}ms, err=${perfRun1.errorRatePct}%`);
const perfRun2 = await runLoadStage({ stageId: 'PERF-RUN2', targetRps: 50, durationSec: 15, timeoutMs: 5000, token: loadToken, fileHash: loadHash });
console.log(`  PERF-RUN2: target=50rps, actual=${perfRun2.actualRps}rps, throughput=${perfRun2.successThroughput}/s, p50=${perfRun2.p50Ms}ms, p95=${perfRun2.p95Ms}ms, err=${perfRun2.errorRatePct}%`);
const verifyAfterPerf = await getVerifyAuditCount();

const stressConfig = [
  { stageId: 'STRESS-1 (50 rps)', targetRps: 50, durationSec: 10 },
  { stageId: 'STRESS-2 (100 rps)', targetRps: 100, durationSec: 10 },
  { stageId: 'STRESS-3 (200 rps)', targetRps: 200, durationSec: 10 },
  { stageId: 'STRESS-4 (400 rps)', targetRps: 400, durationSec: 10 },
  { stageId: 'STRESS-5 (600 rps)', targetRps: 600, durationSec: 10 },
  { stageId: 'STRESS-6 (800 rps)', targetRps: 800, durationSec: 10 },
  { stageId: 'RECOVERY (50 rps)', targetRps: 50, durationSec: 10 }
];
const stressStages = [];
for (const cfg of stressConfig) {
  const res = await runLoadStage({ ...cfg, timeoutMs: 5000, token: loadToken, fileHash: loadHash });
  stressStages.push(res);
  console.log(`  ${cfg.stageId}: actual=${res.actualRps}rps, ok=${res.success}/${res.sent}, unsent=${res.unsent}, throughput=${res.successThroughput}/s, p50=${res.p50Ms}ms, p95=${res.p95Ms}ms, err=${res.errorRatePct}%`);
}
const verifyAfterStress = await getVerifyAuditCount();

console.log('\n[4/4] 동시 승인 무결성 보조 검사 (동시 10요청)...');
const concurrentApproval = await runConcurrentApprovalCheck(10);
console.log(`  완료: status=${JSON.stringify(concurrentApproval.statusCounts)}, uniqueApprovals=${concurrentApproval.uniqueApprovalIds.length}, APPROVE이력=${concurrentApproval.approveAuditCount}`);

const report = {
  meta: {
    startedAt,
    finishedAt: new Date().toISOString(),
    base: BASE,
    profile: health.profile || PROFILE,
    loadTarget: { endpoint: 'POST /api/public/verifications', workCount: 1, tokenCount: 1, workId: loadWorkId, tokenMasked: maskToken(loadToken) },
    verifyAuditCounts: {
      beforeWarmup: verifyBeforeWarmup,
      beforePerf: verifyBeforePerf,
      afterPerf: verifyAfterPerf,
      afterStress: verifyAfterStress
    },
    generatorMode: 'Constant target request rate (RPS), no retry, timeout=5000ms, same-PC server+client'
  },
  stateTrace,
  s1Perf,
  warmup,
  perfRuns: [perfRun1, perfRun2],
  stressStages,
  concurrentApproval
};

await mkdir(path.dirname(OUT), { recursive: true });
await writeFile(OUT, JSON.stringify(report, null, 2), 'utf8');
console.log(`\n[저장 완료] ${OUT}`);
