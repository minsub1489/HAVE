// HAVE 통합 시나리오 점검 — 서버의 REST를 시나리오(S1 ~ S13, 1단계 문서 9절)대로 불러 보고 통과 수를 출력한다. 2단계 묶음 1부터 묶음마다 더한다.
//
//   1) 서버를 띄운다:  cd have-server && gradlew.bat bootRun
//   2) 다른 창에서:    cd have-project && node tools/scenario-check.mjs   (Node 20 이상)
//
// 옵션:  --base http://localhost:8080   서버 주소
//        --only S11                     한 시나리오만
// 점검용 작업이 서버에 남는다(제목이 "점검 …"). stub 프로필은 서버를 껐다 켜면 사라진다.
import { createHash, randomUUID } from 'node:crypto';

const args = process.argv.slice(2);
const getOption = name => args.includes(name) ? args[args.indexOf(name) + 1] : null;
const BASE = getOption('--base') || 'http://localhost:8080';
const ONLY = getOption('--only');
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
async function createApproved(title) {
  const work = await createAnswered(title), { challenges } = work;
  const started = await call('reviewer', 'POST', `/api/review-requests/${work.requestId}/review/start`);
  await call('reviewer', 'POST', `/api/review-requests/${work.requestId}/review/submit`, { body: {
    evaluations: challenges.map(c => ({ challengeId: c.challengeId, score: 2, reason: '정확히 설명했어요.', critical: false })),
    checks: started.request.review.checks.map(c => ({ itemId: c.itemId, checked: true })), memo: '확인했어요.' } });
  const approvalCase = await call('approver', 'GET', `/api/versions/${work.versionId}/approval-case`);
  await call('approver', 'POST', `/api/approval-cases/${approvalCase.caseId}/approve`, { body: { expectedRevision: approvalCase.revision }, headers: { 'Idempotency-Key': randomUUID() } });
  return work;
}

// ── 시나리오 ──────────────────────────────────────────────────
const SCENARIOS = {
  // S1 정상 흐름 — 묶음 1: 등록에서 검토 요청까지 (나머지는 묶음 2 ~ 4에서 더한다)
  S1: ['정상 흐름 (등록 → 검토 요청)', async () => {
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

    const approved = await createApproved('점검 S11 새 버전');
    const next = `/api/works/${approved.workId}/versions`;
    checkRejected('새 버전에 변경 사유가 없으면 400', await send('author', 'POST', next, getUpload(createPdf())), 400, '변경 사유를 2,000자 이내로 입력해 주세요.');
    checkRejected('직전 버전과 같은 파일이면 409', await send('author', 'POST', next, getUpload(approved.pdf, { changeReason: '수정' })), 409, '직전 버전과 같은 파일이에요.');
    checkRejected('작성자가 아니면 등록할 수 없다(403)', await send('reviewer', 'POST', next, getUpload(createPdf(), { changeReason: '수정' })), 403, '작성자만 결과물을 등록할 수 있어요.');
    const v2 = await send('author', 'POST', next, getUpload(createPdf(), { changeReason: '3장을 보완했어요.' }));
    checkEqual('바뀐 파일이면 v2 등록 201', [v2.status, v2.body.versionNo, v2.body.changeReason], [201, 2, '3장을 보완했어요.']);
    await call('author', 'POST', `/api/versions/${v2.body.versionId}/risk-assessments`, { body: RISK });
    checkRejected('v2에서 검토자를 바꾸면 409', await send('author', 'POST', `/api/versions/${v2.body.versionId}/review-requests`, { body: { ...REQUEST, reviewerId: 3 } }), 409, '이 작업의 검토자와 최종 승인자는 바꿀 수 없어요.');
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
