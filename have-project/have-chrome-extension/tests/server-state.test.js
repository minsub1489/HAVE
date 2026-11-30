// 2단계 기반 — 서버 상태 어댑터. 서버 응답(tests/fixtures/server-state.json, stub 서버에서 기록)으로 1.1.0 모양의 state를 만드는지 본다.
// 실행: node --test tests/server-state.test.js
const test = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');
const fixture = require('./fixtures/server-state.json');
const M = require('../scripts/model.js');
const R = require('../scripts/review-model.js');

const SCRIPTS = path.join(__dirname, '../scripts/api');
const MODULES = ['work', 'review', 'approval', 'certificate', 'history', 'notification'];

function getQuery(params = {}) {
  const pairs = Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '');
  return pairs.length ? '?' + pairs.map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(v)}`).join('&') : '';
}

/** 기록해 둔 응답을 돌려주는 가짜 HaveApi. sent에 보낸 요청이 쌓인다 */
function getApi(email, overrides = {}) {
  const sent = [];
  const api = {
    sent, getQuery,
    async request(method, requestPath, options = {}) {
      sent.push({ method, path: requestPath, options });
      const call = overrides[`${method} ${requestPath}`] || fixture[email].calls[`${method} ${requestPath}`];
      if (!call) throw Object.assign(new Error(`기록에 없는 요청: ${method} ${requestPath}`), { status: 500 });
      if (call.status !== 200) throw Object.assign(new Error(call.message), { status: call.status, code: call.code });
      return structuredClone(call.body);
    }
  };
  return api;
}

function getModules(api) {
  const serverState = require(path.join(SCRIPTS, 'server-state.js'))();
  const modules = { serverState };
  for (const name of MODULES) modules[name] = require(path.join(SCRIPTS, `${name}-api.js`))(api, serverState);
  return modules;
}

async function getState(email, overrides) {
  const api = getApi(email, overrides);
  const { serverState } = getModules(api);
  return { state: await serverState.load(fixture[email].user), api };
}

test('로더는 작업 → 검토 → 승인 → 증명서 → 이력 → 알림 순서로 등록된다', () => {
  const { serverState } = getModules(getApi('haneul@have.test'));
  assert.deepEqual(serverState.getLoaderNames(), ['work', 'review', 'approval', 'certificate', 'history', 'notification']);
});

test('작성자: 승인 완료 작업이 1.1.0 모양의 state가 된다', async () => {
  const { state } = await getState('haneul@have.test');
  assert.deepEqual(state.loadErrors, []);
  assert.equal(state.schema, 2);
  assert.equal(state.server, true);

  const work = M.getWork(state, '7');
  assert.equal(work.workId, 7);
  assert.equal(work.owner, '김하늘');
  assert.equal(work.ownerId, 1);
  assert.deepEqual(work.myRoles, ['AUTHOR']);

  const version = M.getLatestVersion(work);
  assert.equal(version.n, 1);
  assert.equal(version.status, 'APPROVED');
  assert.match(version.file.hash, /^[0-9a-f]{64}$/);
  assert.equal(version.file.size, null);
  assert.equal(version.disclosure.aiUsed, true);
  assert.equal(version.contributions.length, 2);
  assert.equal(version.evidence.length, 1);

  // 위험 분석 · 검토 요청 · 이해 확인
  assert.equal(version.risk.scores.length, 4);
  assert.equal(M.getVersionLevel(version), 'MEDIUM');
  assert.equal(version.request.state, 'CLOSED');
  assert.equal(version.request.reviewer, '김지은');
  assert.equal(version.request.approver, '박서연');
  assert.equal(version.request.challenges.length, 2);
  assert.ok(version.request.challenges.every(c => c.answer && c.submittedAt && c.confidence === 'HIGH'));

  // 검토 · 승인 · 증명서
  assert.equal(version.review.state, 'COMPLETED');
  assert.equal(version.review.decision, 'PASS');
  assert.equal(version.review.evaluations.length, 2);
  assert.ok(version.review.checks.every(Boolean));
  assert.equal(version.approvalCase.state, 'APPROVED');
  assert.equal(version.approval.approver, '박서연');
  assert.equal(version.certificate.signingState, 'READY');
  assert.match(version.certificate.serial, /^HAVE-/);
  assert.equal(version.certificate.links.length, 1);
  assert.equal(M.getEffect(work, version), 'VALID');
});

test('작성자: 검토 중인 작업은 승인 정보가 없다(404는 오류가 아니다)', async () => {
  const { state, api } = await getState('haneul@have.test');
  const version = M.getLatestVersion(M.getWork(state, '5'));
  assert.equal(version.status, 'IN_REVIEW');
  assert.equal(version.request.state, 'IN_REVIEW');
  assert.equal(version.review.state, 'IN_PROGRESS');
  assert.equal(version.approvalCase ?? null, null);
  assert.equal(version.certificate ?? null, null);
  // 승인 대기 전인 버전은 승인 건을 묻지 않는다
  assert.ok(!api.sent.some(s => s.path === '/api/versions/5/approval-case'));
});

test('목록 · 대기열 · 알림 계산이 서버 state에서 그대로 돈다', async () => {
  const author = (await getState('haneul@have.test')).state;
  assert.equal(M.getWorks(author, '', 'approved').length, 1);
  assert.equal(M.getWorks(author, '', 'ongoing').length, 1);
  assert.equal(R.getPendingWorks(author, 'review', '김하늘').length, 0);
  const mine = M.getNotifications(author, '김하늘');
  assert.ok(mine.length > 0);
  assert.equal(M.getUnreadCount(author, '김하늘'), mine.filter(n => !n.readAt).length);
  for (const notification of mine) assert.equal(typeof M.getNotificationText(author, notification), 'string');

  const approver = (await getState('seoyeon@have.test')).state;
  assert.deepEqual(M.getWork(approver, '7').myRoles, ['APPROVER']);
  assert.equal(approver.works.filter(w => w.versions.some(v => v.approval && v.request?.approver === '박서연')).length, 1);
  assert.equal(R.getPendingWorks(approver, 'approval', '박서연').length, 0);
});

test('필수 로더(작업)가 실패하면 load가 실패한다', async () => {
  const overrides = { 'GET /api/works': { status: 500, code: 'INTERNAL_ERROR', message: '서버에서 처리하지 못했어요.' } };
  await assert.rejects(getState('haneul@have.test', overrides), { status: 500 });
});

test('그 밖의 로더가 실패하면 loadErrors에 적고 나머지를 그린다', async () => {
  const overrides = { 'GET /api/notifications': { status: 500, code: 'INTERNAL_ERROR', message: '서버에서 처리하지 못했어요.' } };
  const { state } = await getState('haneul@have.test', overrides);
  assert.deepEqual(state.loadErrors, [{ name: 'notification', message: '서버에서 처리하지 못했어요.' }]);
  assert.equal(state.works.length, 2);
  assert.deepEqual(state.notifications, []);
});

test('401은 어느 로더에서 나도 load의 실패다(로그인 화면으로 가야 한다)', async () => {
  const overrides = { 'GET /api/notifications': { status: 401, code: 'UNAUTHORIZED', message: '로그인이 필요해요.' } };
  await assert.rejects(getState('haneul@have.test', overrides), { status: 401 });
});

test('버전이 아직 없는 작업은 pendingWorks로 간다', async () => {
  const empty = { workId: 9, title: '파일을 올리기 전', owner: { userId: 1, name: '김하늘' }, myRoles: ['AUTHOR'], latestVersion: null };
  const detail = { workId: 9, title: '파일을 올리기 전', owner: { userId: 1, name: '김하늘' }, myRoles: ['AUTHOR'], aiDisclosureDraft: null, versions: [] };
  const works = structuredClone(fixture['haneul@have.test'].calls['GET /api/works'].body);
  const overrides = { 'GET /api/works': { status: 200, body: [...works, empty] }, 'GET /api/works/9': { status: 200, body: detail } };
  const { state } = await getState('haneul@have.test', overrides);
  assert.equal(state.works.length, 2);
  assert.deepEqual(state.pendingWorks.map(w => w.workId), [9]);
});

test('원시 호출은 docs/api.md의 주소와 메서드를 쓴다', async () => {
  const api = getApi('haneul@have.test');
  api.request = async (method, requestPath, options = {}) => { api.sent.push({ method, path: requestPath, options }); return {}; };
  const { work, review, approval, certificate, history, notification } = getModules(api);
  const key = '7b1f6c1e-0c1d-4a3e-9d55-1f2e3a4b5c6d';

  await work.createWork({ title: 't' });
  await work.getWorks({ role: 'AUTHOR', status: 'APPROVED' });
  await work.addContribution(3, { stage: 'DRAFT' });
  await review.assessRisk(3, {});
  await review.requestReview(3, {});
  await review.cancelRequest(4, { reason: 'r' });
  await review.submitAnswers(4, { answers: [] });
  await review.getAssignedRequests('REQUESTED');
  await review.startReview(4);
  await review.submitReview(4, {});
  await review.requestRevision(4, {});
  await approval.approve(5, 2, key);
  await approval.reject(5, 2, 'r', key);
  await approval.revoke(6, 'r', key);
  await certificate.retryIssue(7);
  await certificate.createShareLink(7, null);
  await certificate.disableShareLink(8);
  await history.getHistory(1, 2, 'approval');
  await notification.setRead(9);

  assert.deepEqual(api.sent.map(s => `${s.method} ${s.path}`), [
    'POST /api/works',
    'GET /api/works?role=AUTHOR&status=APPROVED',
    'POST /api/versions/3/contributions',
    'POST /api/versions/3/risk-assessments',
    'POST /api/versions/3/review-requests',
    'POST /api/review-requests/4/cancel',
    'POST /api/review-requests/4/answers/submit',
    'GET /api/review-requests?assignee=me&state=REQUESTED',
    'POST /api/review-requests/4/review/start',
    'POST /api/review-requests/4/review/submit',
    'POST /api/review-requests/4/review/revision-request',
    'POST /api/approval-cases/5/approve',
    'POST /api/approval-cases/5/reject',
    'POST /api/approvals/6/revoke',
    'POST /api/certificates/7/retry-issue',
    'POST /api/certificates/7/share-links',
    'POST /api/share-links/8/disable',
    'GET /api/works/1/history?versionNo=2&type=approval',
    'POST /api/notifications/9/read'
  ]);
  for (const sent of api.sent.filter(s => /approve|reject|revoke/.test(s.path))) assert.equal(sent.options.idempotencyKey, key);
  assert.deepEqual(api.sent.find(s => s.path.endsWith('/reject')).options.body, { expectedRevision: 2, reason: 'r' });
});
