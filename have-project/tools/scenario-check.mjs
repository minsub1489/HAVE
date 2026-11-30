// HAVE 통합 시나리오 점검 — 서버의 REST를 시나리오(S1 ~ S13, 1단계 문서 9절)대로 불러 보고 통과 수를 출력한다. 2단계 묶음 1부터 묶음마다 더한다.
//
//   1) 서버를 띄운다:  cd have-server && gradlew.bat bootRun
//   2) 다른 창에서:    cd have-project && node tools/scenario-check.mjs   (Node 20 이상)
//
// 옵션:  --base http://localhost:8080   서버 주소
//        --files ../.have-data/files    서버의 파일 폴더(S6에서 저장된 파일을 바꿔 봄). 기본은 이 저장소의 .have-data/files
//        --only S11                     한 시나리오만
// 점검용 작업이 서버에 남는다(제목이 "점검 …"). stub 프로필은 서버를 껐다 켜면 사라진다.
import { createHash, randomUUID } from 'node:crypto';
import { readdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const args = process.argv.slice(2);
const getOption = name => args.includes(name) ? args[args.indexOf(name) + 1] : null;
const BASE = getOption('--base') || 'http://localhost:8080';
const ONLY = getOption('--only');
const FILES = getOption('--files') || path.join(path.dirname(fileURLToPath(import.meta.url)), '../.have-data/files');
const PASSWORD = 'have-demo-1128';
const USERS = { author: 'haneul@have.test', reviewer: 'jieun@have.test', approver: 'seoyeon@have.test', outsider: 'dohyun@have.test' };
const IDS = { author: 1, reviewer: 2, approver: 4 };

// ── 점검 도구 ─────────────────────────────────────────────────
const results = [];
let current = '';
function check(name, ok, detail = '') {
  results.push({ scenario: current, name, ok });
  console.log(`  ${ok ? '통과' : '실패'}  ${name}${ok || !detail ? '' : `\n        ${detail}`}`);
}
const checkEqual = (name, actual, expected) => check(name, JSON.stringify(actual) === JSON.stringify(expected), `기대 ${JSON.stringify(expected)} · 실제 ${JSON.stringify(actual)}`);
/** 거절되는 요청: 상태 코드와 오류 문장(앞부분)을 함께 본다 */
const checkRejected = (name, response, status, message) => check(name, response.status === status && (response.body?.message || '').includes(message),
  `기대 ${status} "${message}" · 실제 ${response.status} "${response.body?.message || ''}"`);

// ── REST ─────────────────────────────────────────────────────
const tokens = {};
/** → { status, body }. 실패도 던지지 않는다 */
async function send(role, method, path, { body, form, headers = {} } = {}) {
  const all = { ...headers };
  if (role) all.Authorization = `Bearer ${await getToken(role)}`;
  let payload = form;
  if (!form && body !== undefined) { all['Content-Type'] = 'application/json'; payload = JSON.stringify(body); }
  const response = await fetch(BASE + path, { method, headers: all, body: payload });
  const bytes = Buffer.from(await response.arrayBuffer());
  const isJson = (response.headers.get('content-type') || '').includes('json');
  return { status: response.status, body: isJson ? JSON.parse(bytes.toString('utf8')) : bytes, headers: response.headers };
}
/** 성공해야 하는 요청. 다음 점검의 준비에 쓴다 */
async function call(role, method, path, options) {
  const response = await send(role, method, path, options);
  if (response.status >= 400) throw new Error(`${method} ${path} → ${response.status} ${response.body?.message || ''}`);
  return response.body;
}
async function getToken(role) {
  if (!tokens[role]) {
    const response = await fetch(BASE + '/api/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email: USERS[role], password: PASSWORD }) });
    if (!response.ok) throw new Error(`로그인 실패(${USERS[role]}): ${response.status}`);
    tokens[role] = (await response.json()).token;
  }
  return tokens[role];
}

// ── 시험 자료 ─────────────────────────────────────────────────
const getSha256 = bytes => createHash('sha256').update(bytes).digest('hex');
const createPdf = (tag = randomUUID()) => Buffer.from(`%PDF-1.4\n% HAVE scenario check ${tag}\n%%EOF\n`, 'latin1');
const getDate = days => new Date(Date.now() + (days * 24 + 9) * 60 * 60 * 1000).toISOString().slice(0, 10);
function getForm(parts) {
  const form = new FormData();
  for (const [name, value, fileName] of parts) form.append(name, value instanceof Uint8Array ? new Blob([value]) : new Blob([JSON.stringify(value)], { type: 'application/json' }), ...(fileName ? [fileName] : []));
  return form;
}
const getUpload = (file, data = {}, fileName = '점검.pdf') => ({ form: getForm([['file', file, fileName], ['data', data]]) });
const DISCLOSURE = { noAiUsed: false, usageScope: '목차와 초안 작성에 사용했어요.', tools: [{ toolName: 'ChatGPT', modelName: 'ChatGPT', usageMethod: '초안 작성, 교정·번역', contribution: '' }] };
const RISK = { aiUsageScore: 2, importanceScore: 2, evidenceGapScore: 1, pastFailureScore: 0, rationale: '핵심 장의 초안을 AI가 썼고 중요도가 높아요.' };
const REQUEST = { reviewerId: IDS.reviewer, approverId: IDS.approver, message: '3장 근거를 중심으로 봐 주세요.', dueDate: getDate(3) };
const ANSWER = '버전 ID는 승인 대상을 식별하고 SHA-256은 파일 바이트가 같은지 비교해요.';

async function createVersion(title = '점검 작업') {
  const pdf = createPdf();
  const work = await call('author', 'POST', '/api/works', { body: { title, aiDisclosureDraft: DISCLOSURE } });
  const version = await call('author', 'POST', `/api/works/${work.workId}/versions`, getUpload(pdf, { fileHash: getSha256(pdf) }));
  return { workId: work.workId, versionId: version.versionId, pdf };
}
async function createRequest(title) {
  const work = await createVersion(title);
  await call('author', 'POST', `/api/versions/${work.versionId}/contributions`, { body: { stage: 'DRAFT', actorType: 'AI', note: '초안을 만들었어요.' } });
  await call('author', 'POST', `/api/versions/${work.versionId}/risk-assessments`, { body: RISK });
  const request = await call('author', 'POST', `/api/versions/${work.versionId}/review-requests`, { body: REQUEST });
  return { ...work, requestId: request.requestId };
}
async function createAnswered(title) {
  const work = await createRequest(title);
  const challenges = await call('author', 'GET', `/api/review-requests/${work.requestId}/challenges`);
  await call('author', 'POST', `/api/review-requests/${work.requestId}/answers/submit`, { body: { answers: challenges.map(c => ({ challengeId: c.challengeId, answer: ANSWER, confidence: 'HIGH' })) } });
  return { ...work, challenges };
}
async function createInReview(title) {
  const work = await createAnswered(title);
  const started = await call('reviewer', 'POST', `/api/review-requests/${work.requestId}/review/start`);
  return { ...work, review: { evaluations: work.challenges.map(c => ({ challengeId: c.challengeId, score: 2, reason: '정확히 설명했어요.', critical: false })),
    checks: started.request.review.checks.map(c => ({ itemId: c.itemId, checked: true })), memo: '확인했어요.' } };
}
/** 검토자가 보완 항목 하나로 수정을 요청한 작업. itemId는 보완 항목 */
async function createRevisionRequired(title) {
  const work = await createInReview(title);
  const requested = await call('reviewer', 'POST', `/api/review-requests/${work.requestId}/review/revision-request`, { body: { ...work.review, checks: [], memo: '3장을 보완해 주세요.',
    feedbackItems: [{ targetSection: '3장 2절', content: '출처 표기가 빠졌어요.' }], dueDate: getDate(2) } });
  return { ...work, itemId: requested.review.feedback.items[0].feedbackItemId };
}
const resubmit = (work, pdf, data = {}, evidenceFiles = []) => send('author', 'POST', `/api/works/${work.workId}/resubmissions`, { form: getForm([['file', pdf, '수정본.pdf'],
  ['data', { fileHash: getSha256(pdf), changeNote: '3장 2절의 출처를 보완했어요.', response: '', responses: [], basis: null, ...data }], ...evidenceFiles.map((file, i) => ['evidenceFiles', file, `근거${i}.csv`])]) });
/** 검토를 시작해 만점으로 통과시킨다 */
async function passReview(requestId) {
  const started = await call('reviewer', 'POST', `/api/review-requests/${requestId}/review/start`);
  const challenges = await call('reviewer', 'GET', `/api/review-requests/${requestId}/challenges`);
  await call('reviewer', 'POST', `/api/review-requests/${requestId}/review/submit`, { body: { evaluations: challenges.map(c => ({ challengeId: c.challengeId, score: 2, reason: '정확히 설명했어요.', critical: false })),
    checks: started.request.review.checks.map(c => ({ itemId: c.itemId, checked: true })), memo: '확인했어요.' } });
}
async function createPassed(title) {
  const work = await createInReview(title);
  await call('reviewer', 'POST', `/api/review-requests/${work.requestId}/review/submit`, { body: work.review });
  return work;
}
async function createApproved(title) {
  const work = await createPassed(title);
  const approvalCase = await call('approver', 'GET', `/api/versions/${work.versionId}/approval-case`);
  const approved = await call('approver', 'POST', `/api/approval-cases/${approvalCase.caseId}/approve`, { body: { expectedRevision: approvalCase.revision }, headers: { 'Idempotency-Key': randomUUID() } });
  return { ...work, approvalId: approved.approval.approvalId, certificateId: approved.certificateId };
}

/** 서명 작업자가 발급을 끝낼 때까지 기다린 증명서 */
async function getIssued(certificateId) {
  for (let i = 0; i < 30; i++) {
    const certificate = await call('author', 'GET', `/api/certificates/${certificateId}`);
    if (certificate.signingState !== 'PENDING') return certificate;
    await new Promise(resolve => setTimeout(resolve, 500));
  }
  throw new Error('증명서가 발급되지 않았어요(15초).');
}
const verify = body => send(null, 'POST', '/api/public/verifications', { body });

// ── 시나리오 ──────────────────────────────────────────────────
const SCENARIOS = {
  // S1 정상 흐름 — 묶음 1: 등록에서 검토 요청까지 (나머지는 묶음 2 ~ 4에서 더한다)
  S1: ['정상 흐름', async () => {
    const pdf = createPdf(), hash = getSha256(pdf), title = `점검 S1 ${randomUUID().slice(0, 8)}`;
    const users = await call('author', 'GET', '/api/users');
    check('사용자 찾기에 본인이 없다', users.length >= 2 && users.every(u => u.userId !== IDS.author));

    const work = await send('author', 'POST', '/api/works', { body: { title, aiDisclosureDraft: DISCLOSURE } });
    checkEqual('작업을 만들면 201, 버전 · 검토자 · 최종 승인자는 아직 없다', [work.status, work.body.versions, work.body.reviewer, work.body.approver, work.body.myRoles], [201, [], null, null, ['AUTHOR']]);
    const { workId } = work.body;
    const listed = (await call('author', 'GET', '/api/works')).find(w => w.workId === workId);
    checkEqual('버전이 없는 작업도 목록에 있다(등록을 이어서 하기)', listed?.latestVersion, null);
    checkEqual('신고 초안이 작업에 남는다', (await call('author', 'GET', `/api/works/${workId}`)).aiDisclosureDraft?.usageScope, DISCLOSURE.usageScope);

    const changed = { ...DISCLOSURE, usageScope: '교정에만 사용했어요.' };
    const version = await send('author', 'POST', `/api/works/${workId}/versions`, getUpload(pdf, { fileHash: hash, changeReason: null, aiDisclosure: changed }, '점검 보고서.pdf'));
    checkEqual('결과물을 등록하면 201, v1 제출 완료, 서버가 계산한 해시가 같다', [version.status, version.body.versionNo, version.body.status, version.body.fileHash, version.body.fileName], [201, 1, 'SUBMITTED', hash, '점검 보고서.pdf']);
    checkEqual('함께 보낸 AI 사용 신고가 고정된다', version.body.aiDisclosure.usageScope, changed.usageScope);
    const { versionId } = version.body;

    const contribution = await send('author', 'POST', `/api/versions/${versionId}/contributions`, { body: { stage: 'DRAFT', actorType: 'AI', note: '초안을 만들었어요.' } });
    await call('author', 'POST', `/api/versions/${versionId}/contributions`, { body: { stage: 'REVISION', actorType: 'HUMAN', note: '직접 고쳤어요.' } });
    checkEqual('기여 기록 201, 순번 1부터', [contribution.status, contribution.body.recordId], [201, 1]);
    const web = await send('author', 'POST', `/api/versions/${versionId}/evidences`, { form: getForm([['data', { type: 'WEB_SOURCE', title: '문서', uri: 'https://example.com/a' }]]) });
    checkEqual('주소 근거 201', [web.status, web.body.uri], [201, 'https://example.com/a']);
    const support = Buffer.from('a,b\n1,2\n');
    const file = await send('author', 'POST', `/api/versions/${versionId}/evidences`, { form: getForm([['data', { type: 'SUPPORT_FILE', title: '실험', uri: null }], ['file', support, 'r.csv']]) });
    checkEqual('파일 근거 201, 서버가 해시를 계산하고 저장 위치는 주지 않는다', [file.status, file.body.fileHash, file.body.uri], [201, getSha256(support), null]);

    const risk = await send('author', 'POST', `/api/versions/${versionId}/risk-assessments`, { body: RISK });
    checkEqual('위험 분석 201, 5점은 보통', [risk.status, risk.body.total, risk.body.level], [201, 5, 'MEDIUM']);
    const request = await send('author', 'POST', `/api/versions/${versionId}/review-requests`, { body: REQUEST });
    checkEqual('검토 요청 201', [request.status, request.body.state, request.body.reviewer.userId, request.body.approver.userId], [201, 'REQUESTED', IDS.reviewer, IDS.approver]);

    const detail = await call('author', 'GET', `/api/works/${workId}`);
    checkEqual('버전은 이해 확인 대기, 검토자 · 최종 승인자가 정해진다', [detail.versions[0].status, detail.reviewer.userId, detail.approver.userId], ['CHALLENGE_PENDING', IDS.reviewer, IDS.approver]);
    checkEqual('기여 2건 · 근거 2건이 남는다', [detail.versions[0].contributions.length, detail.versions[0].evidences.length], [2, 2]);
    checkEqual('보통 위험은 과제 2개', (await call('author', 'GET', `/api/review-requests/${request.body.requestId}/challenges`)).length, 2);
    check('검토자에게 검토 요청 알림', (await call('reviewer', 'GET', '/api/notifications')).some(n => n.type === 'REVIEW_REQUESTED' && n.versionId === versionId));

    const download = await send('reviewer', 'GET', `/api/versions/${versionId}/file`);
    checkEqual('검토자가 받은 PDF의 해시가 등록한 파일과 같다', [download.status, download.headers.get('content-type'), getSha256(download.body)], [200, 'application/pdf', hash]);
    checkRejected('구성원이 아니면 파일을 열 수 없다(403)', await send('outsider', 'GET', `/api/versions/${versionId}/file`), 403, '이 작업의 구성원만 파일을 열 수 있어요.');

    // 이해 확인 → 검토 (묶음 2 · 3)
    const requestPath = `/api/review-requests/${request.body.requestId}`;
    const challenges = await call('author', 'GET', `${requestPath}/challenges`);
    const answered = await send('author', 'POST', `${requestPath}/answers/submit`, { body: { answers: challenges.map(c => ({ challengeId: c.challengeId, answer: ANSWER, confidence: 'HIGH' })) } });
    const getStatus = async () => (await call('author', 'GET', `/api/works/${workId}`)).versions[0].status;
    checkEqual('답변을 제출하면 검토 대기', [answered.status, await getStatus()], [200, 'REVIEW_PENDING']);
    check('내게 온 검토 요청에 보인다', (await call('reviewer', 'GET', '/api/review-requests?assignee=me')).some(r => r.requestId === request.body.requestId));
    const started = await send('reviewer', 'POST', `${requestPath}/review/start`);
    checkEqual('검토를 시작하면 검토 중', [started.status, started.body.halted, await getStatus()], [200, false, 'IN_REVIEW']);
    const review = { evaluations: challenges.map(c => ({ challengeId: c.challengeId, score: 2, reason: '정확히 설명했어요.', critical: false })), checks: started.body.request.review.checks.map(c => ({ itemId: c.itemId, checked: true })), memo: '확인했어요.' };
    const draft = await send('reviewer', 'PUT', `${requestPath}/review/draft`, { body: { ...review, memo: '쓰는 중' } });
    checkEqual('검토를 임시 저장해도 검토 중', [draft.status, draft.body.review.memo, await getStatus()], [200, '쓰는 중', 'IN_REVIEW']);
    const passed = await send('reviewer', 'POST', `${requestPath}/review/submit`, { body: review });
    checkEqual('검토를 통과하면 승인 대기', [passed.status, passed.body.review.feedback.decision, await getStatus()], [200, 'PASS', 'APPROVAL_PENDING']);

    // 최종 승인 → 발급 → 공유 → 공개 검증 (묶음 4)
    const item = await call('approver', 'GET', `/api/versions/${versionId}/approval-case`);
    checkEqual('승인 조건 다섯 가지를 모두 충족한다', [item.state, item.conditions.length, item.conditions.every(c => c.ok)], ['PENDING', 5, true]);
    check('검토 조건에 점수 · 기준 · 체크리스트가 보인다', item.conditions.find(c => c.key === 'review').label.includes('4/4점 (기준 3점)'));
    const approved = await send('approver', 'POST', `/api/approval-cases/${item.caseId}/approve`, { body: { expectedRevision: item.revision }, headers: { 'Idempotency-Key': randomUUID() } });
    checkEqual('최종 승인하면 승인 완료, 증명서 발급이 요청된다', [approved.status, approved.body.state, approved.body.approval.effect, await getStatus()], [200, 'APPROVED', 'VALID', 'APPROVED']);
    const certificate = await getIssued(approved.body.certificateId);
    checkEqual('서명 작업자가 증명서를 발급한다', [certificate.signingState, certificate.effect, certificate.isLatest, certificate.fileHash], ['READY', 'VALID', true, hash]);
    checkEqual('작성자에게 승인 · 발급 알림', (await call('author', 'GET', '/api/notifications')).filter(n => n.versionId === versionId && ['APPROVED', 'CERTIFICATE_ISSUED'].includes(n.type)).length, 2);
    const link = await send('author', 'POST', `/api/certificates/${certificate.certificateId}/share-links`, { body: { expiresAt: new Date(Date.now() + 7 * 86400000).toISOString() } });
    checkEqual('공유 링크 201, 주소의 # 뒤에 토큰', [link.status, link.body.url.endsWith('/verify/index.html#' + link.body.token), link.body.qrCode?.startsWith('data:image/png')], [201, true, true]);
    const page = await fetch(link.body.url.split('#')[0]);
    check('공개 검증 페이지가 열린다', page.ok && (await page.text()).includes('HAVE'));
    const verified = await verify({ token: link.body.token });
    checkEqual('로그인 없이 공개 검증: 승인 유효 · 최신 · 서명 통과 · 파일 미확인', [verified.status, verified.body.effect, verified.body.isLatest, verified.body.signature, verified.body.file], [200, 'VALID', true, 'PASS', 'NOT_CHECKED']);
    checkEqual('원본 파일이면 파일 일치', (await verify({ token: link.body.token, fileHash: hash })).body.file, 'MATCH');
    checkEqual('다른 파일이면 파일 불일치, 서명과 효력은 그대로', await verify({ token: link.body.token, fileHash: '0'.repeat(64) }).then(r => [r.body.file, r.body.signature, r.body.effect]), ['DIFFERENT', 'PASS', 'VALID']);
    checkEqual('증명서 번호로도 검증된다(제목 · 승인자는 주지 않음)', await verify({ serial: certificate.serial.toLowerCase() }).then(r => [r.status, r.body.signature, r.body.title, r.body.approver]), [200, 'PASS', null, null]);
  }],

  // S2 수정 요청 → 재제출(근거 그대로) (묶음 5)
  S2: ['수정 요청 → 재제출(근거 그대로)', async () => {
    const work = await createRevisionRequired('점검 S2');
    const before = (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0];
    checkEqual('수정 회차가 열린다', [before.status, before.revisionRound.source, before.revisionRound.state], ['REVISION_REQUIRED', 'REVIEW', 'OPEN']);
    check('작성자에게 수정 요청 알림', (await call('author', 'GET', '/api/notifications')).some(n => n.type === 'REVISION_REQUESTED' && n.versionId === work.versionId));
    const pdf = createPdf(), answers = [{ feedbackItemId: work.itemId, applied: true, response: '출처 두 곳을 더했어요.' }];
    checkRejected('답하지 않은 항목이 있으면 400', await resubmit(work, pdf), 400, '모든 피드백 항목에 반영 여부와 답변을 입력해 주세요.');
    checkRejected('변경 요약이 없으면 400', await resubmit(work, pdf, { changeNote: '', responses: answers }), 400, '변경 요약을 2,000자 이내로 입력해 주세요.');
    checkRejected('같은 파일이면 409', await resubmit(work, work.pdf, { responses: answers }), 409, '직전 버전과 같은 파일이에요.');
    const out = await resubmit(work, pdf, { responses: answers });
    checkEqual('근거가 그대로면 v2가 검토 대기', [out.status, out.body.basisChanged, out.body.version.versionNo, out.body.version.status], [201, false, 2, 'REVIEW_PENDING']);
    const v2 = out.body.version.versionId;
    const request = await call('reviewer', 'GET', `/api/versions/${v2}/review-request`);
    checkEqual('검토 요청과 위험 평가가 이어진다', [request.state, request.reviewer.userId, request.risk.total, request.review], ['REQUESTED', IDS.reviewer, 5, null]);
    const challenges = await call('reviewer', 'GET', `/api/review-requests/${request.requestId}/challenges`);
    checkEqual('답변은 이어지고 평가는 초기화된다', [challenges.length, challenges.every(c => c.response?.submittedAt && !c.evaluation && !c.reference)], [2, true]);
    check('검토자에게 재제출 알림', (await call('reviewer', 'GET', '/api/notifications')).some(n => n.type === 'RESUBMITTED' && n.versionId === v2));
    checkEqual('이력에 재제출 사유', (await call('author', 'GET', `/api/works/${work.workId}/history`))[0].reason, 'v1 피드백 1건 답변 · 3장 2절의 출처를 보완했어요.');
    const versions = (await call('author', 'GET', `/api/works/${work.workId}`)).versions;
    checkEqual('v1은 그대로 남고 회차는 제출됨', [versions[0].status, versions[0].revisionRound.state, versions[0].revisionRound.submittedVersionId], ['REVISION_REQUIRED', 'SUBMITTED', v2]);
    await passReview(request.requestId);
    checkEqual('v2를 다시 검토해 통과한다', (await call('author', 'GET', `/api/works/${work.workId}`)).versions[1].status, 'APPROVAL_PENDING');
    checkRejected('검토 중인 버전은 재제출할 수 없다(409)', await resubmit(work, createPdf(), { responses: answers }), 409, '수정 요청을 받은 버전만 재제출할 수 있어요.');
  }],

  // S3 수정 요청 → 재제출(근거 변경) (묶음 5)
  S3: ['수정 요청 → 재제출(근거 변경)', async () => {
    const work = await createRevisionRequired('점검 S3'), csv = Buffer.from('c,d\n');
    const out = await resubmit(work, createPdf(), { responses: [{ feedbackItemId: work.itemId, applied: false, response: '그대로 두었어요.' }],
      basis: { aiDisclosure: DISCLOSURE, evidences: [{ type: 'SUPPORT_FILE', title: '보완 실험', fileHash: getSha256(csv) }] } }, [csv]);
    checkEqual('근거가 바뀌면 v2는 이해 확인 대기', [out.status, out.body.basisChanged, out.body.version.status, out.body.version.evidences[0].fileHash], [201, true, 'CHALLENGE_PENDING', getSha256(csv)]);
    const v2 = out.body.version.versionId;
    const request = await call('author', 'GET', `/api/versions/${v2}/review-request`);
    const challenges = await call('author', 'GET', `/api/review-requests/${request.requestId}/challenges`);
    checkEqual('답변은 비고 이전 답변은 참고로', [challenges.every(c => !c.response), challenges[0].reference.versionNo, challenges[0].reference.answer], [true, 1, ANSWER]);
    check('답변을 내기 전에는 검토자에게 알리지 않는다', !(await call('reviewer', 'GET', '/api/notifications')).some(n => n.versionId === v2));
    await call('author', 'POST', `/api/review-requests/${request.requestId}/answers/submit`, { body: { answers: challenges.map(c => ({ challengeId: c.challengeId, answer: ANSWER, confidence: 'LOW' })) } });
    check('답변을 내면 재제출 알림', (await call('reviewer', 'GET', '/api/notifications')).some(n => n.type === 'RESUBMITTED' && n.versionId === v2));
  }],

  // S4 반려 → 재제출 (묶음 5 · 6)
  S4: ['최종 승인자 반려 → 재제출', async () => {
    const work = await createPassed('점검 S4');
    const item = await call('approver', 'GET', `/api/versions/${work.versionId}/approval-case`);
    const reject = (reason, key = randomUUID(), role = 'approver') => send(role, 'POST', `/api/approval-cases/${item.caseId}/reject`, { body: { expectedRevision: item.revision, reason }, headers: { 'Idempotency-Key': key } });
    checkRejected('반려 사유가 없으면 400', await reject(' '), 400, '반려 사유를 2,000자 이내로 입력해 주세요.');
    checkEqual('작성자는 반려할 수 없다(403)', (await reject('사유', randomUUID(), 'author')).status, 403);
    const key = randomUUID(), rejected = await reject('결론의 수치가 근거자료와 달라요.', key);
    checkEqual('반려하면 수정 요청 상태', [rejected.status, rejected.body.state, rejected.body.rejectionReason], [200, 'REJECTED', '결론의 수치가 근거자료와 달라요.']);
    checkEqual('같은 키로 다시 오면 기존 결과', [(await reject('결론의 수치가 근거자료와 달라요.', key)).status, (await reject('다시', randomUUID())).status], [200, 409]);
    const v1 = (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0];
    checkEqual('반려로 열린 회차는 기한이 없다', [v1.status, v1.revisionRound.source, v1.revisionRound.dueDate], ['REVISION_REQUIRED', 'REJECTION', null]);
    check('작성자에게 반려 알림', (await call('author', 'GET', '/api/notifications')).some(n => n.type === 'REJECTED' && n.versionId === work.versionId));
    checkRejected('반려 사유에 답하지 않으면 400', await resubmit(work, createPdf()), 400, '반려 사유에 대한 답변을 2,000자 이내로 입력해 주세요.');
    const out = await resubmit(work, createPdf(), { response: '수치를 고쳤어요.' });
    checkEqual('답하면 v2가 검토 대기', [out.status, out.body.version.status], [201, 'REVIEW_PENDING']);
    checkEqual('승인은 새 버전으로 넘어가지 않는다(404)', (await send('approver', 'GET', `/api/versions/${out.body.version.versionId}/approval-case`)).status, 404);
  }],

  // S5 요청 취소 (묶음 2)
  S5: ['검토 요청 취소 → 다시 요청', async () => {
    const work = await createRequest('점검 S5');
    const path = `/api/review-requests/${work.requestId}`;
    const challenges = await call('author', 'GET', `${path}/challenges`);
    const saved = await send('author', 'PUT', `${path}/answers`, { body: { answers: [{ challengeId: challenges[0].challengeId, answer: '쓰는 중', confidence: null }] } });
    checkEqual('답변 임시 저장 200, 제출 시각은 없다', [saved.status, saved.body[0].response.answer, saved.body[0].response.submittedAt, saved.body[1].response], [200, '쓰는 중', null, null]);
    checkRejected('취소 사유가 비면 400', await send('author', 'POST', `${path}/cancel`, { body: { reason: ' ' } }), 400, '취소 사유를 500자 이내로 입력해 주세요.');
    checkRejected('작성자가 아니면 취소할 수 없다(403)', await send('reviewer', 'POST', `${path}/cancel`, { body: { reason: '사유' } }), 403, '이 작업에 대한 권한이 없어요.');
    const canceled = await send('author', 'POST', `${path}/cancel`, { body: { reason: '파일을 잘못 올렸어요.' } });
    const getStatus = async () => (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0].status;
    checkEqual('취소 200, 요청은 CANCELED, 버전은 제출 완료', [canceled.status, canceled.body.state, await getStatus()], [200, 'CANCELED', 'SUBMITTED']);
    check('검토자에게 취소 알림', (await call('reviewer', 'GET', '/api/notifications')).some(n => n.type === 'REQUEST_CANCELED' && n.versionId === work.versionId));
    const history = await call('author', 'GET', `/api/works/${work.workId}/history`);
    checkEqual('이력에 취소와 사유가 남는다', [history[0].action, history[0].reason], ['CANCEL_REQUEST', '파일을 잘못 올렸어요.']);
    checkRejected('취소한 요청은 다시 취소할 수 없다(409)', await send('author', 'POST', `${path}/cancel`, { body: { reason: '사유' } }), 409, '검토가 시작되기 전에만 요청을 취소할 수 있어요.');

    await call('author', 'POST', `/api/versions/${work.versionId}/risk-assessments`, { body: RISK });
    await call('author', 'POST', `/api/versions/${work.versionId}/review-requests`, { body: { ...REQUEST, reviewerId: 3, approverId: 5 } });
    const detail = await call('author', 'GET', `/api/works/${work.workId}`);
    checkEqual('v1은 다시 요청하며 검토자 · 최종 승인자를 바꿀 수 있다', [detail.versions[0].status, detail.reviewer.userId, detail.approver.userId], ['CHALLENGE_PENDING', 3, 5]);
    checkRejected('이전 검토자는 구성원에서 빠진다(403)', await send('reviewer', 'GET', `/api/works/${work.workId}`), 403, '이 작업의 구성원만 볼 수 있어요.');

    const started = await createAnswered('점검 S5 시작됨');
    await call('reviewer', 'POST', `/api/review-requests/${started.requestId}/review/start`);
    checkRejected('검토가 시작되면 취소할 수 없다(409)', await send('author', 'POST', `/api/review-requests/${started.requestId}/cancel`, { body: { reason: '사유' } }), 409, '검토가 시작되기 전에만 요청을 취소할 수 있어요.');
  }],

  // S6 저장된 파일을 바꾼 뒤 검토 시작 (묶음 3)
  S6: ['저장된 파일이 바뀐 작업의 검토 시작', async () => {
    const work = await createAnswered('점검 S6');
    const folder = path.join(FILES, `w${work.workId}`, 'v1');
    let target = null;
    try { target = (await readdir(folder, { withFileTypes: true })).find(f => f.isFile())?.name; } catch {}
    if (!target || getSha256(await readFile(path.join(folder, target))) !== getSha256(work.pdf)) { check('서버의 파일 폴더를 찾았다(--files)', false, folder); return; }
    await writeFile(path.join(folder, target), Buffer.concat([work.pdf, Buffer.from('x')]));
    const started = await send('reviewer', 'POST', `/api/review-requests/${work.requestId}/review/start`);
    checkEqual('검토를 시작하지 않고 중지를 알린다', [started.status, started.body.halted, started.body.message, started.body.request.review.state], [200, true, '등록된 파일의 해시가 등록 당시 값과 달라요.', 'HALTED']);
    checkEqual('버전은 검토 대기 그대로', (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0].status, 'REVIEW_PENDING');
    checkEqual('HALT_REVIEW 이력이 남는다', (await call('reviewer', 'GET', `/api/works/${work.workId}/history`))[0].action, 'HALT_REVIEW');
    await writeFile(path.join(folder, target), work.pdf);
    const again = await send('reviewer', 'POST', `/api/review-requests/${work.requestId}/review/start`);
    checkEqual('파일을 되돌리면 검토를 시작할 수 있다', [again.status, again.body.halted], [200, false]);
  }],

  // S7 승인 → 철회 → 새 버전 (묶음 6)
  S7: ['승인 철회 → 새 버전', async () => {
    const work = await createApproved('점검 S7');
    await getIssued(work.certificateId);
    const link = await call('author', 'POST', `/api/certificates/${work.certificateId}/share-links`, { body: { expiresAt: null } });
    const revoke = (role, reason, key = randomUUID()) => send(role, 'POST', `/api/approvals/${work.approvalId}/revoke`, { body: { reason }, headers: { 'Idempotency-Key': key } });
    checkRejected('승인한 사람만 철회할 수 있다(403)', await revoke('author', '사유'), 403, '이 버전을 승인한 최종 승인자만 철회할 수 있어요.');
    checkRejected('철회 사유가 없으면 400', await revoke('approver', ' '), 400, '철회 사유를 2,000자 이내로 입력해 주세요.');
    const key = randomUUID(), revoked = await revoke('approver', '원본 데이터의 오류가 확인됐어요.', key);
    checkEqual('철회하면 효력이 REVOKED', [revoked.status, revoked.body.effect], [200, 'REVOKED']);
    checkEqual('같은 키는 기존 결과, 다른 키는 409', [(await revoke('approver', '원본 데이터의 오류가 확인됐어요.', key)).status, (await revoke('approver', '또')).status], [200, 409]);
    checkEqual('작업 상태는 승인 완료 그대로', (await call('author', 'GET', `/api/works/${work.workId}`)).versions[0].status, 'APPROVED');
    check('작성자 · 검토자에게 철회 알림', (await Promise.all(['author', 'reviewer'].map(role => call(role, 'GET', '/api/notifications')))).every(list => list.some(n => n.type === 'APPROVAL_REVOKED' && n.versionId === work.versionId)));
    const v2 = await send('author', 'POST', `/api/works/${work.workId}/versions`, getUpload(createPdf(), { changeReason: '원본 데이터를 고쳤어요.' }));
    checkEqual('철회 뒤 새 버전을 등록한다', [v2.status, v2.body.versionNo], [201, 2]);
    checkEqual('공개 검증: 승인 철회 · 후속 버전 있음 · 서명 통과 · 파일 일치가 함께 보인다', await verify({ token: link.token, fileHash: getSha256(work.pdf) }).then(r => [r.body.effect, r.body.isLatest, r.body.latestVersionNo, r.body.signature, r.body.file]), ['REVOKED', false, 2, 'PASS', 'MATCH']);
  }],

  // S8 공유 링크 두 개 중 하나 중지 (묶음 4)
  S8: ['공유 링크 중지', async () => {
    const work = await createApproved('점검 S8');
    await getIssued(work.certificateId);
    const createLink = expiresAt => send('author', 'POST', `/api/certificates/${work.certificateId}/share-links`, { body: { expiresAt } });
    const first = (await createLink(null)).body, second = (await createLink(null)).body;
    checkRejected('지난 만료 시각으로는 만들 수 없다(400)', await createLink(new Date(Date.now() - 1000).toISOString()), 400, '공유 링크 만료 시각은 현재보다 뒤여야 해요.');
    const disabled = await send('author', 'POST', `/api/share-links/${first.linkId}/disable`);
    checkEqual('한 링크를 중지한다', [disabled.status, disabled.body.state], [200, 'DISABLED']);
    checkRejected('중지한 링크는 대상을 찾을 수 없다(404)', await verify({ token: first.token }), 404, '승인 기록을 찾을 수 없어요');
    checkEqual('다른 링크와 승인 효력은 그대로다', await verify({ token: second.token }).then(r => [r.status, r.body.effect]), [200, 'VALID']);
    checkRejected('두 번 중지하면 409', await send('author', 'POST', `/api/share-links/${first.linkId}/disable`), 409, '이미 중지했거나 없는 링크예요.');
    checkRejected('모르는 토큰도 같은 404', await verify({ token: 'f'.repeat(32) }), 404, '승인 기록을 찾을 수 없어요');
    const short = (await createLink(new Date(Date.now() + 1500).toISOString())).body;
    checkEqual('만료 전에는 열린다', (await verify({ token: short.token })).status, 200);
    await new Promise(resolve => setTimeout(resolve, 2000));
    checkRejected('만료된 링크도 같은 404', await verify({ token: short.token }), 404, '승인 기록을 찾을 수 없어요');
  }],

  // S9 발급 실패 → 재시도 — 떠 있는 서버에서는 서명을 실패시킬 수 없어 서버 테스트(IssueRetryFlowTest)에서 본다. 여기서는 거절만 확인한다 (묶음 4)
  S9: ['발급 재시도의 거절 (실패 → 재시도는 IssueRetryFlowTest)', async () => {
    const work = await createApproved('점검 S9');
    await getIssued(work.certificateId);
    checkRejected('발급된 증명서는 재시도할 수 없다(409)', await send('author', 'POST', `/api/certificates/${work.certificateId}/retry-issue`), 409, '발급에 실패한 증명서만 다시 시도할 수 있어요.');
  }],

  // S10 권한과 중복 요청 — 묶음 3: 검토, 묶음 4: 승인
  S10: ['권한과 중복 요청', async () => {
    const work = await createAnswered('점검 S10');
    const base = `/api/review-requests/${work.requestId}/review`;
    checkRejected('작성자는 자기 작업을 검토할 수 없다(403)', await send('author', 'POST', `${base}/start`), 403, '이 버전의 지정 검토자만 할 수 있어요.');
    checkRejected('최종 승인자도 검토할 수 없다(403)', await send('approver', 'POST', `${base}/start`), 403, '이 버전의 지정 검토자만 할 수 있어요.');
    checkRejected('구성원이 아니면 작업을 볼 수 없다(403)', await send('outsider', 'GET', `/api/works/${work.workId}`), 403, '이 작업의 구성원만 볼 수 있어요.');
    checkRejected('구성원이 아니면 과제를 볼 수 없다(403)', await send('outsider', 'GET', `/api/review-requests/${work.requestId}/challenges`), 403, '이 작업에 대한 권한이 없어요.');
    checkRejected('토큰이 없으면 401', await send(null, 'GET', `/api/works/${work.workId}`), 401, '로그인이 필요해요.');
    await call('reviewer', 'POST', `${base}/start`);
    checkRejected('검토 시작을 두 번 하면 409', await send('reviewer', 'POST', `${base}/start`), 409, '검토를 시작할 수 있는 상태가 아니에요.');

    const passed = await createPassed('점검 S10 승인');
    const item = await call('approver', 'GET', `/api/versions/${passed.versionId}/approval-case`);
    const approve = (role, key, expectedRevision = item.revision) => send(role, 'POST', `/api/approval-cases/${item.caseId}/approve`, { body: { expectedRevision }, headers: key ? { 'Idempotency-Key': key } : {} });
    const key = randomUUID();
    checkEqual('작성자는 자기 작업을 승인할 수 없다(403)', (await approve('author', key)).status, 403);
    checkEqual('검토자는 자기가 검토한 작업을 승인할 수 없다(403)', (await approve('reviewer', key)).status, 403);
    checkEqual('구성원이 아니면 승인할 수 없다(403)', (await approve('outsider', key)).status, 403);
    checkRejected('멱등 키가 없으면 400', await approve('approver', null), 400, 'Idempotency-Key 헤더에 UUID를 넣어 주세요.');
    checkRejected('잠금 번호가 다르면 409', await approve('approver', key, item.revision - 1), 409, '다른 창에서 이 버전이 바뀌었어요. 다시 열어 주세요.');
    const first = await approve('approver', key), again = await approve('approver', key);
    checkEqual('같은 멱등 키로 다시 오면 기존 결과', [first.status, again.status, again.body.approval.approvalId === first.body.approval.approvalId], [200, 200, true]);
    checkEqual('다른 키로 다시 승인하면 409', (await approve('approver', randomUUID())).status, 409);
    checkEqual('이력에 승인은 한 번뿐', (await call('author', 'GET', `/api/works/${passed.workId}/history?type=approval`)).filter(e => e.action === 'APPROVE').length, 1);
    checkRejected('구성원이 아니면 증명서를 볼 수 없다(403)', await send('outsider', 'GET', `/api/certificates/${first.body.certificateId}`), 403, '이 작업의 구성원만 증명서를 볼 수 있어요.');
  }],

  // S11 입력 오류 — 묶음 1: 등록에서 나는 것 (답변 · 점수는 묶음 2 · 3에서 더한다)
  S11: ['입력 오류 (등록)', async () => {
    const pdf = createPdf();
    const work = await call('author', 'POST', '/api/works', { body: { title: '점검 S11', aiDisclosureDraft: DISCLOSURE } });
    const path = `/api/works/${work.workId}/versions`;
    checkRejected('작업명이 비면 400', await send('author', 'POST', '/api/works', { body: { title: ' ', aiDisclosureDraft: DISCLOSURE } }), 400, '작업명을 1~100자로 입력해 주세요.');
    checkRejected('AI 도구를 적지 않으면 400', await send('author', 'POST', '/api/works', { body: { title: '점검', aiDisclosureDraft: { ...DISCLOSURE, tools: [] } } }), 400, 'AI 도구·모델을 100자 이내로 입력해 주세요.');
    checkRejected('PDF가 아니면 400', await send('author', 'POST', path, getUpload(Buffer.from('hello'), {}, '점검.pdf')), 400, 'PDF 파일만 등록할 수 있어요.');
    checkRejected('확장자가 .pdf가 아니면 400', await send('author', 'POST', path, getUpload(pdf, {}, '점검.txt')), 400, 'PDF 파일만 등록할 수 있어요.');
    const big = Buffer.alloc(20 * 1024 * 1024 + 1); createPdf().copy(big);
    checkRejected('20 MB를 넘으면 400', await send('author', 'POST', path, getUpload(big)), 400, '20 MB 이하의 PDF를 선택해 주세요.');
    checkRejected('보낸 해시와 다르면 400', await send('author', 'POST', path, getUpload(pdf, { fileHash: 'a'.repeat(64) })), 400, '파일이 전송 중에 바뀌었어요.');
    checkEqual('거절된 업로드는 버전을 남기지 않는다', (await call('author', 'GET', `/api/works/${work.workId}`)).versions.length, 0);

    const version = await call('author', 'POST', path, getUpload(pdf, { fileHash: getSha256(pdf) }));
    const base = `/api/versions/${version.versionId}`;
    checkRejected('기여 내용이 비면 400', await send('author', 'POST', `${base}/contributions`, { body: { stage: 'DRAFT', actorType: 'AI', note: '' } }), 400, '기여 기록 1의 단계·수행 주체·내용을 모두 입력해 주세요.');
    checkRejected('근거 주소가 http가 아니면 400', await send('author', 'POST', `${base}/evidences`, { form: getForm([['data', { type: 'WEB_SOURCE', title: '문서', uri: 'ftp://example.com' }]]) }), 400, '근거자료 1의 주소는 http 또는 https로 시작해야 해요.');
    checkRejected('파일 근거에 파일이 없으면 400', await send('author', 'POST', `${base}/evidences`, { form: getForm([['data', { type: 'SUPPORT_FILE', title: '실험' }]]) }), 400, '근거자료 1의 파일을 선택해 주세요.');
    checkRejected('위험 점수가 범위를 벗어나면 400', await send('author', 'POST', `${base}/risk-assessments`, { body: { ...RISK, evidenceGapScore: 3 } }), 400, '위험 분석 4개 지표를 모두 선택해 주세요.');
    await call('author', 'POST', `${base}/risk-assessments`, { body: RISK });
    const request = body => send('author', 'POST', `${base}/review-requests`, { body: { ...REQUEST, ...body } });
    checkRejected('검토 기한이 지났으면 400', await request({ dueDate: getDate(-1) }), 400, '검토 기한은 오늘 이후 날짜로 선택해 주세요.');
    checkRejected('작성자를 검토자로 지정하면 400', await request({ reviewerId: IDS.author }), 400, '작성자 본인은 검토자가 될 수 없어요.');
    checkRejected('최종 승인자가 검토자와 같으면 400', await request({ approverId: IDS.reviewer }), 400, '최종 승인자는 작성자 · 검토자와 다른 사람이어야 해요.');
    checkRejected('승인 전에 새 버전을 등록하면 409', await send('author', 'POST', path, getUpload(createPdf(), { changeReason: '수정' })), 409, '승인 완료된 작업에만 새 버전을 등록할 수 있어요.');
    const requested = await call('author', 'POST', `${base}/review-requests`, { body: REQUEST });
    const challenges = await call('author', 'GET', `/api/review-requests/${requested.requestId}/challenges`);
    checkRejected('답변이 20자 미만이면 400', await send('author', 'POST', `/api/review-requests/${requested.requestId}/answers/submit`, { body: { answers: challenges.map(c => ({ challengeId: c.challengeId, answer: '짧아요', confidence: 'HIGH' })) } }), 400, '1번 답변을 20자 이상 입력해 주세요.');
    checkRejected('검토 요청 뒤에 근거를 더하면 409', await send('author', 'POST', `${base}/evidences`, { form: getForm([['data', { type: 'REFERENCE', title: '책', uri: '' }]]) }), 409, '검토 요청 뒤에는 근거자료를 바꿀 수 없어요.');

    const reviewing = await createInReview('점검 S11 검토'), reviewBase = `/api/review-requests/${reviewing.requestId}/review`;
    const getReview = values => ({ body: { ...reviewing.review, ...values } });
    const low = await send('reviewer', 'POST', `${reviewBase}/submit`, getReview({ evaluations: reviewing.review.evaluations.map(e => ({ ...e, score: 1 })), checks: [] }));
    checkRejected('점수가 모자라면 400', low, 400, '통과하려면 4점 중 3점 이상이어야 해요 (위험 보통).');
    checkEqual('모자란 사유를 모두 담는다', Object.keys(low.body.fields).sort(), ['checks', 'score']);
    checkRejected('점수 범위를 벗어나면 400', await send('reviewer', 'PUT', `${reviewBase}/draft`, getReview({ evaluations: [{ ...reviewing.review.evaluations[0], score: 3 }] })), 400, '모든 답변에 점수(0~2)와 근거를 입력해 주세요.');
    checkRejected('치명 오류가 있으면 통과할 수 없다(400)', await send('reviewer', 'POST', `${reviewBase}/submit`, getReview({ evaluations: reviewing.review.evaluations.map(e => ({ ...e, critical: true })) })), 400, '치명 오류가 있는 답변이 있으면 통과할 수 없어요.');
    checkRejected('보완 항목이 없는 수정 요청은 400', await send('reviewer', 'POST', `${reviewBase}/revision-request`, getReview({ feedbackItems: [], dueDate: getDate(2) })), 400, '보완 요청 항목을 한 개 이상, 대상 구간과 내용을 함께 적어 주세요.');
    checkRejected('보완 기한이 지났으면 400', await send('reviewer', 'POST', `${reviewBase}/revision-request`, getReview({ feedbackItems: [{ targetSection: '3장', content: '보완' }], dueDate: getDate(-1) })), 400, '보완 기한을 오늘 이후 날짜로 선택해 주세요.');

    const approved = await createApproved('점검 S11 새 버전');
    const next = `/api/works/${approved.workId}/versions`;
    checkRejected('새 버전에 변경 사유가 없으면 400', await send('author', 'POST', next, getUpload(createPdf())), 400, '변경 사유를 2,000자 이내로 입력해 주세요.');
    checkRejected('직전 버전과 같은 파일이면 409', await send('author', 'POST', next, getUpload(approved.pdf, { changeReason: '수정' })), 409, '직전 버전과 같은 파일이에요.');
    checkRejected('작성자가 아니면 등록할 수 없다(403)', await send('reviewer', 'POST', next, getUpload(createPdf(), { changeReason: '수정' })), 403, '작성자만 결과물을 등록할 수 있어요.');
    const v2 = await send('author', 'POST', next, getUpload(createPdf(), { changeReason: '3장을 보완했어요.' }));
    checkEqual('바뀐 파일이면 v2 등록 201', [v2.status, v2.body.versionNo, v2.body.changeReason], [201, 2, '3장을 보완했어요.']);
    await call('author', 'POST', `/api/versions/${v2.body.versionId}/risk-assessments`, { body: RISK });
    checkRejected('v2에서 검토자를 바꾸면 409', await send('author', 'POST', `/api/versions/${v2.body.versionId}/review-requests`, { body: { ...REQUEST, reviewerId: 3 } }), 409, '이 작업의 검토자와 최종 승인자는 바꿀 수 없어요.');
  }],

  // S12 이력과 알림 (묶음 7). DB의 한 행을 고쳤을 때의 경고는 서버 테스트(HistoryFlowTest)와 jdbc 점검에서 본다
  S12: ['이력과 알림', async () => {
    const work = await createApproved('점검 S12');
    await getIssued(work.certificateId);
    const path = `/api/works/${work.workId}`;
    const history = await call('author', 'GET', `${path}/history`);
    checkEqual('등록부터 발급까지 시간 역순으로 남는다', history.map(e => e.action), ['ISSUE_CERTIFICATE', 'APPROVE', 'PASS_REVIEW', 'START_REVIEW', 'SUBMIT_ANSWERS', 'REQUEST_REVIEW', 'ASSESS_RISK', 'ADD_CONTRIBUTION', 'UPLOAD_VERSION', 'CREATE_WORK']);
    check('시각이 뒤섞이지 않는다', history.every((e, i) => !i || history[i - 1].occurredAt >= e.occurredAt));
    checkEqual('유형으로 거른다', (await call('author', 'GET', `${path}/history?type=review`)).map(e => e.action), ['PASS_REVIEW', 'START_REVIEW']);
    checkEqual('최신 상태는 마지막 이력', await call('approver', 'GET', `${path}/status`).then(s => [s.eventCount, s.lastEvent.action]), [10, 'ISSUE_CERTIFICATE']);
    checkEqual('해시 사슬 이상 없음', await call('reviewer', 'GET', `${path}/history/chain`).then(c => [c.valid, c.eventCount, c.brokenEventId]), [true, 10, null]);
    checkRejected('구성원이 아니면 이력을 볼 수 없다(403)', await send('outsider', 'GET', `${path}/history`), 403, '이 작업의 구성원만 이력을 볼 수 있어요.');
    checkRejected('모르는 유형이면 400', await send('author', 'GET', `${path}/history?type=nope`), 400, '기록 유형을 확인해 주세요.');
    const item = (await call('author', 'GET', '/api/notifications?unread=true')).find(n => n.type === 'CERTIFICATE_ISSUED' && n.versionId === work.versionId);
    const read = await send('author', 'POST', `/api/notifications/${item.notificationId}/read`);
    checkEqual('알림을 읽으면 읽은 시각이 남는다', [read.status, !!read.body.readAt], [200, true]);
    check('읽지 않은 알림에서 빠진다', !(await call('author', 'GET', '/api/notifications?unread=true')).some(n => n.notificationId === item.notificationId));
    checkEqual('남의 알림은 404', (await send('reviewer', 'POST', `/api/notifications/${item.notificationId}/read`)).status, 404);
  }]
};

// ── 실행 ─────────────────────────────────────────────────────
try {
  await fetch(BASE + '/api/health');
} catch {
  console.error(`서버에 연결할 수 없어요: ${BASE} (먼저 gradlew.bat bootRun으로 서버를 띄워 주세요)`);
  process.exit(1);
}
const names = Object.keys(SCENARIOS).filter(name => !ONLY || name === ONLY);
if (!names.length) { console.error(`없는 시나리오예요: ${ONLY} (있는 것: ${Object.keys(SCENARIOS).join(', ')})`); process.exit(1); }
for (const name of names) {
  const [title, run] = SCENARIOS[name];
  current = name;
  console.log(`\n${name} ${title}`);
  try { await run(); } catch (error) { check('끝까지 진행', false, error.message); }
}
console.log('');
for (const name of names) {
  const rows = results.filter(r => r.scenario === name);
  console.log(`${name.padEnd(4)} ${rows.filter(r => r.ok).length}/${rows.length}`);
}
const failed = results.filter(r => !r.ok).length;
console.log(`\n합계 ${results.length - failed}/${results.length} ${failed ? `실패 ${failed}건` : '모두 통과'}`);
process.exitCode = failed ? 1 : 0;
