// HAVE 확장 프로그램 — 화면이 쓰는 코드 값 · 입력 검사 · 조회 테스트
// 실행: have-chrome-extension 폴더에서  node --test tests/model.test.js   (Node.js 18 이상)
// 묶음 10(1130): 상태를 바꾸는 1.1.0의 로컬 규칙은 서버(Java)로 옮겼으므로 그 테스트를 여기서 지웠다.
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const S = path.join(__dirname, '..', 'scripts');
const core = require(path.join(S, 'core.js'));
const M = require(path.join(S, 'model.js'));
const R = require(path.join(S, 'review-model.js'));

const due = core.getDateAfter(3);
async function form(o = {}) {
  return { title: '테스트 보고서', file: await M.prepareFile('t.pdf', M.createSamplePdf('T', o.tag || 'a')), aiUsed: true, tool: 'Claude', useTypes: ['초안 작성'], scope: '초안 작성',
    contributions: [{ stage: 'DRAFT', actorType: 'AI', note: '초안' }], evidence: [], riskScores: [3, 3, 1, 1], rationale: '중요 문서', reviewerId: 2, approverId: 4,
    message: '', dueDate: due, ...o };
}
/** 위험 등급이 HIGH인 검토 중 버전 (과제 3개, 6점 중 5점 이상) */
function getVersion(o = {}) {
  return { id: 'v1', n: 1, status: 'IN_REVIEW', file: { name: 't.pdf', hash: 'a'.repeat(64) }, disclosure: { aiUsed: true, tool: 'Claude', useTypes: [], scope: '초안' }, evidence: [],
    risk: { scores: [3, 3, 1, 0], policyVersion: M.GATE_POLICY.version }, request: { reviewer: '김지은', approver: '박서연', challenges: [{}, {}, {}] }, ...o };
}

test('위험 등급별 과제 수와 통과 기준 (통일표 5절)', () => {
  assert.equal(M.getRiskLevel([1, 1, 1, 0]), 'LOW');
  assert.equal(M.getRiskLevel([2, 1, 1, 0]), 'MEDIUM');
  assert.equal(M.getRiskLevel([3, 3, 1, 0]), 'HIGH');
  assert.equal(M.getRiskLevel([3, 3, 1]), null, '지표가 빠지면 등급이 없다');
  assert.deepEqual(M.getGateRule('LOW').kinds, ['TEACH_BACK']);
  assert.equal(M.getGateRule('MEDIUM').minScore, 3); assert.equal(M.getGateRule('MEDIUM').maxScore, 4);
  assert.equal(M.getGateRule('HIGH').minScore, 5); assert.equal(M.getGateRule('HIGH').maxScore, 6);
});

test('등록 입력 검사: AI 미사용이면 기여 주체는 사람, URL 형식, 승인자 지정', async () => {
  assert.deepEqual(M.getRegistrationErrors(await form()), {});
  const f = await form({ aiUsed: false, contributions: [{ stage: 'DRAFT', actorType: 'AI', note: 'x' }], evidence: [{ type: 'WEB_SOURCE', title: 't', uri: 'file:///x' }], approverId: null });
  const e = M.getRegistrationErrors(f);
  assert.match(e['contribution-0'], /사람/); assert.match(e['evidence-0'], /http/); assert.match(e.approver, /최종 승인자/);
  assert.match(M.getRegistrationErrors(await form({ approverId: 2 })).approver, /다른 사람/);
  const file = await M.prepareFile('t.pdf', M.createSamplePdf('T', 'a'));
  assert.match(M.getRegistrationErrors({ ...f, file, baseHash: file.hash }, 0).file, /같은 파일/);
});

test('PDF만 등록할 수 있다', async () => {
  await assert.rejects(M.prepareFile('t.txt', M.createSamplePdf()), /PDF 파일만/);
  await assert.rejects(M.prepareFile('t.pdf', new TextEncoder().encode('hello')), /PDF 파일만/);
  const file = await M.prepareFile('t.pdf', M.createSamplePdf());
  assert.match(file.hash, /^[0-9a-f]{64}$/);
  assert.equal(await core.getSha256(new Uint8Array(Buffer.from(file.data, 'base64'))), file.hash);
});

test('이해 확인 답변: 20자 이상과 확신 정도 (UC03)', () => {
  const version = getVersion(), answers = Array(3).fill('핵심 근거를 자신의 말로 충분히 길게 설명합니다.');
  assert.deepEqual(M.getAnswerErrors(version, answers, Array(3).fill('MEDIUM')), []);
  assert.match(M.getAnswerErrors(version, ['짧음', '', ''], Array(3).fill('MEDIUM'))[0].message, /20자/);
  assert.match(M.getAnswerErrors(version, answers, [null, null, null])[0].message, /확신/);
});

test('검토 통과 · 수정 요청을 막는 이유 (UC04)', () => {
  const version = getVersion(), ev = scores => scores.map(score => ({ score, reason: '근거', critical: false }));
  const payload = { evaluations: ev([2, 2, 1]), checks: [true, true, true, true], memo: '좋아요' };
  assert.deepEqual(R.getReviewBlockers(version, payload), []);
  assert.match(R.getReviewBlockers(version, { ...payload, evaluations: ev([2, 1, 1]) }).join(), /5점 이상/);
  assert.match(R.getReviewBlockers(version, { ...payload, evaluations: [...ev([2, 2]), { score: 2, reason: 'r', critical: true }] }).join(), /치명 오류/);
  assert.match(R.getReviewBlockers(version, { ...payload, checks: [true, true, false, true] }).join(), /체크리스트/);
  assert.match(R.getReviewBlockers(version, { ...payload, memo: '' }).join(), /검토 메모/);
  const items = [{ section: '2장', content: '출처 추가' }];
  assert.deepEqual(R.getRevisionBlockers({ memo: 'm', feedbackItems: items, dueDate: due }), []);
  assert.match(R.getRevisionBlockers({ memo: 'm', feedbackItems: [], dueDate: due }).join(), /보완 요청 항목/);
  assert.match(R.getRevisionBlockers({ memo: 'm', feedbackItems: items, dueDate: '2020-01-01' }).join(), /보완 기한/);
});

test('수정본: 피드백 항목과 반려 사유에 모두 답해야 하고, 근거가 바뀌었는지 본다 (UC05)', () => {
  const version = getVersion({ status: 'REVISION_REQUIRED', revisionRound: { source: 'REVIEW', state: 'OPEN', dueDate: '2026-12-01' },
    review: { feedbackItems: [{ id: 1, section: '2장', content: '출처' }, { id: 2, section: '3장', content: '표' }] } });
  assert.equal(M.isAllResolved(version, { 1: { applied: true, response: '추가' } }), false);
  assert.equal(M.isAllResolved(version, { 1: { applied: true, response: '추가' }, 2: { applied: false, response: '이유' } }), true);
  const rejected = getVersion({ revisionRound: { source: 'REJECTION', state: 'OPEN' }, approvalCase: { rejectionReason: '근거 부족' } });
  assert.equal(M.getRevisionItems(rejected)[0].content, '근거 부족');
  assert.equal(M.getRevisionState(version.revisionRound, '2026-12-02T00:00:00Z'), 'EXPIRED');
  assert.equal(M.getRevisionState({ ...version.revisionRound, state: 'SUBMITTED' }, '2026-12-02T00:00:00Z'), 'SUBMITTED');
  const basis = M.getBasisDraft(version);
  assert.equal(M.isBasisChanged(version, basis), false);
  assert.equal(M.isBasisChanged(version, { ...basis, scope: '전체' }), true);
  assert.equal(M.isBasisChanged(version, { ...basis, evidence: [{ type: 'REFERENCE', title: '책' }] }), true);
});

test('승인 효력은 철회 여부만 보고, 후속 버전은 따로 알린다 (통일표 3.2)', () => {
  const v1 = getVersion({ status: 'APPROVED', approval: { approver: '박서연' } }), v2 = getVersion({ n: 2, status: 'REVIEW_PENDING' }), work = { versions: [v1, v2] };
  assert.equal(M.getEffect(work, v1), 'VALID');
  assert.deepEqual(M.getLatestInfo(work, v1), { latestN: 2, isLatest: false });
  assert.equal(M.getEffect(work, { ...v1, revocation: { reason: '출처 오류' } }), 'REVOKED');
  assert.equal(M.getEffect(work, v2), 'NONE');
});

test('알림 10종의 문구, 안 읽은 수', () => {
  const state = { works: [{ id: 'w1', title: '보고서', owner: '김하늘', versions: [getVersion()] }], notifications: [] };
  for (const type of Object.keys(M.NOTIFICATION)) state.notifications.push({ id: type, to: '김하늘', type, workId: 'w1', n: 1, createdAt: '2026-11-30T00:00:00Z', readAt: null });
  assert.equal(state.notifications.length, 10);
  for (const n of state.notifications) assert.match(M.getNotificationText(state, n), /보고서.* v1/);
  assert.equal(M.getUnreadCount(state, '김하늘'), 10); assert.equal(M.getUnreadCount(state, '박서연'), 0);
});

test('app.html이 부르는 파일이 모두 있고, screens · api의 파일을 빠짐없이 부른다', () => {
  const html = fs.readFileSync(path.join(S, '..', 'app.html'), 'utf8');
  const used = [...html.matchAll(/<script defer src="scripts\/([^"]+)"/g)].map(m => m[1]);
  for (const f of used) assert.ok(fs.existsSync(path.join(S, f)), f);
  for (const dir of ['screens', 'api']) for (const f of fs.readdirSync(path.join(S, dir))) assert.ok(used.includes(`${dir}/${f}`), `${dir}/${f}`);
});

test('화면의 버튼(data-action)마다 처리기가 있다', () => {
  const files = [path.join(S, 'app.js'), path.join(S, 'registration.js'), path.join(S, 'review-ui.js'), ...fs.readdirSync(path.join(S, 'screens')).map(f => path.join(S, 'screens', f))];
  const text = files.map(f => fs.readFileSync(f, 'utf8')).join('\n');
  const handled = [...text.matchAll(/addAction\((\[[^\]]*\]|'[^']*')/g)].flatMap(m => m[1].match(/[\w-]+/g));
  const prefixes = [...text.matchAll(/addActionPrefix\('([^']*)'/g)].map(m => m[1]);
  for (const [, name] of text.matchAll(/data-action="([\w-]+)"/g)) assert.ok(handled.includes(name) || prefixes.some(p => name.startsWith(p)), name);
});
