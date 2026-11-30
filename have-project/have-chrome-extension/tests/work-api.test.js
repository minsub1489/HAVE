// 묶음 1 — 등록 순서(HaveRegisterFlow)와 임시 저장(HaveDraftStore), 사용자 ID로 고르는 양식의 검사.
// 실행: node --test tests/work-api.test.js
const test = require('node:test');
const assert = require('node:assert/strict');
const createWorkApi = require('../scripts/api/work-api.js');
const createReviewApi = require('../scripts/api/review-api.js');
const createRegisterFlow = require('../scripts/api/register-flow.js');
const createDraftStore = require('../scripts/draft-store.js');
const createServerState = require('../scripts/api/server-state.js');
const core = require('../scripts/core.js');
const M = require('../scripts/model.js');

const HASH = 'a'.repeat(64);

/** 등록 마법사가 만드는 양식 */
function getForm(values = {}) {
  return {
    isVersion: false, title: ' 새 보고서 ', file: { name: '보고서.pdf', size: 5, data: btoa('%PDF-'), hash: HASH }, changeReason: '', baseHash: '',
    aiUsed: true, tool: 'ChatGPT · GPT-4o', useTypes: ['초안 작성', '교정·번역'], scope: '초안',
    contributions: [{ stage: 'DRAFT', actorType: 'AI', note: '초안' }, { stage: 'REVISION', actorType: 'HUMAN', note: '수정' }],
    evidence: [{ type: 'WEB_SOURCE', title: '문서', uri: 'https://example.com/a', fileName: '', fileHash: '' },
      { type: 'SUPPORT_FILE', title: '실험', uri: '', fileName: 'r.csv', fileHash: 'b'.repeat(64), file: new Blob(['1,2']) }],
    riskScores: [2, 2, 1, 0], rationale: '중요 문서', reviewerId: 2, approverId: 4, message: ' 봐 주세요 ', dueDate: '2099-01-01', saved: null, ...values
  };
}

/** 응답을 흉내 내는 서버. fail[이름]이 있으면 그 호출에서 던진다. lost[이름]이면 저장하고 나서 응답만 잃는다 */
function getServer() {
  const server = { calls: [], fail: {}, lost: {}, works: [], nextId: 10 };
  const getError = (status, message, extra = {}) => Object.assign(new Error(message), { status, ...extra });
  const commands = {
    'POST /api/works': body => { const work = { workId: server.nextId++, title: body.title, versions: [] }; server.works.push(work); return work; },
    'GET /api/works/:id': (_, id) => server.works.find(w => w.workId === id),
    'POST /api/works/:id/versions': ({ data }, id) => {
      const work = server.works.find(w => w.workId === id);
      const version = { versionId: server.nextId++, versionNo: work.versions.length + 1, status: 'SUBMITTED', fileHash: data.fileHash, contributions: [], evidences: [] };
      work.versions.push(version);
      return version;
    },
    'POST /api/versions/:id/contributions': (body, id) => { const v = getVersion(id), row = { recordId: v.contributions.length + 1, ...body }; v.contributions.push(row); return row; },
    'POST /api/versions/:id/evidences': ({ data }, id) => { const row = { evidenceId: server.nextId++, ...data, fileHash: data.type === 'SUPPORT_FILE' ? 'b'.repeat(64) : null }; getVersion(id).evidences.push(row); return row; },
    'POST /api/versions/:id/risk-assessments': () => ({ level: 'MEDIUM' }),
    'POST /api/versions/:id/review-requests': (_, id) => { getVersion(id).status = 'CHALLENGE_PENDING'; return { requestId: server.nextId++ }; }
  };
  const getVersion = id => server.works.flatMap(w => w.versions).find(v => v.versionId === id);
  const api = {
    getQuery: () => '',
    async request(method, path, { body, form } = {}) {
      const id = Number(/\/(\d+)/.exec(path)?.[1]), name = `${method} ${path.replace(/\/\d+/, '/:id')}`;
      server.calls.push({ name, id, body, form });
      if (server.fail[name]) { const error = server.fail[name]; delete server.fail[name]; throw getError(error.status, error.message, error); }
      const result = structuredClone(commands[name](form || body, id));
      if (server.lost[name]) { delete server.lost[name]; throw getError(0, '서버에 연결할 수 없어요.', { code: 'NETWORK_ERROR' }); }
      return result;
    }
  };
  server.flow = createRegisterFlow(createWorkApi(api), createReviewApi(api));
  server.getNames = () => server.calls.map(c => c.name);
  server.getCount = name => server.calls.filter(c => c.name === name).length;
  return server;
}

const ORDER = ['POST /api/works', 'POST /api/works/:id/versions', 'POST /api/versions/:id/contributions', 'POST /api/versions/:id/contributions',
  'POST /api/versions/:id/evidences', 'POST /api/versions/:id/evidences', 'POST /api/versions/:id/risk-assessments', 'POST /api/versions/:id/review-requests'];

test('등록은 작업 → 버전 → 기여 → 근거 → 위험 분석 → 검토 요청 순서로 부른다', async () => {
  const server = getServer(), form = getForm(), steps = [];
  const out = await server.flow.registerWork(form, (key, index) => steps.push(key + index));
  assert.deepEqual(server.getNames(), ORDER);
  assert.deepEqual(steps, ['WORK0', 'VERSION0', 'CONTRIBUTION0', 'CONTRIBUTION1', 'EVIDENCE0', 'EVIDENCE1', 'RISK0', 'REQUEST0']);
  assert.equal(out.workId, server.works[0].workId);
  assert.equal(out.versionId, server.works[0].versions[0].versionId);
  assert.ok(server.flow.getProgress(form).every(p => p.done));
});

test('본문은 docs/api.md의 모양이다', async () => {
  const server = getServer();
  await server.flow.registerWork(getForm());
  const [work, version, contribution, , web, file, risk, request] = server.calls;
  const disclosure = { noAiUsed: false, usageScope: '초안', tools: [{ toolName: 'ChatGPT · GPT-4o', modelName: 'ChatGPT · GPT-4o', usageMethod: '초안 작성, 교정·번역', contribution: '' }] };
  assert.deepEqual(work.body, { title: '새 보고서', aiDisclosureDraft: disclosure });
  assert.deepEqual(version.form.data, { fileHash: HASH, changeReason: null, aiDisclosure: disclosure });
  assert.equal(version.form.file.name, '보고서.pdf');
  assert.equal(await version.form.file.text(), '%PDF-');
  assert.deepEqual(contribution.body, { stage: 'DRAFT', actorType: 'AI', note: '초안' });
  assert.deepEqual(web.form.data, { type: 'WEB_SOURCE', title: '문서', uri: 'https://example.com/a' });
  assert.equal(web.form.file, undefined);
  assert.deepEqual(file.form.data, { type: 'SUPPORT_FILE', title: '실험', uri: null });
  assert.equal(await file.form.file.text(), '1,2');
  assert.deepEqual(risk.body, { aiUsageScore: 2, importanceScore: 2, evidenceGapScore: 1, pastFailureScore: 0, rationale: '중요 문서' });
  assert.deepEqual(request.body, { reviewerId: 2, approverId: 4, message: '봐 주세요', dueDate: '2099-01-01' });
});

test('AI 미사용이면 신고를 비우고 AI 사용 비중을 0으로 보낸다', () => {
  const { flow } = getServer(), form = getForm({ aiUsed: false, riskScores: [null, 1, 0, 0] });
  assert.deepEqual(flow.getDisclosureBody(form), { noAiUsed: true, usageScope: '', tools: [] });
  assert.equal(flow.getRiskBody(form).aiUsageScore, 0);
});

test('중간에 실패하면 저장된 데까지 적고, 다시 부르면 남은 단계부터 이어서 한다', async () => {
  const server = getServer(), form = getForm();
  server.fail['POST /api/versions/:id/evidences'] = { status: 400, message: '근거자료 1의 주소는 http 또는 https로 시작해야 해요.' };
  await assert.rejects(server.flow.registerWork(form), error => {
    assert.deepEqual(error.registerStep, { key: 'EVIDENCE', index: 0 });
    return true;
  });
  assert.ok(server.flow.isPartlySaved(form));
  assert.deepEqual(server.flow.getProgress(form).map(p => `${p.label} ${p.text} ${p.done}`),
    ['작업 생성 저장됨 true', '결과물 등록 저장됨 true', '기여 기록 2/2건 true', '근거자료 0/2건 false', '위험 분석 남음 false', '검토 요청 남음 false']);

  await server.flow.registerWork(form);
  assert.equal(server.getCount('POST /api/works'), 1);
  assert.equal(server.getCount('POST /api/works/:id/versions'), 1);
  assert.equal(server.works[0].versions[0].contributions.length, 2);
  assert.equal(server.works[0].versions[0].evidences.length, 2);
  assert.equal(server.works[0].versions[0].status, 'CHALLENGE_PENDING');
});

for (const name of [...new Set(ORDER)].filter(n => n !== 'POST /api/works')) {
  test(`응답을 잃어도 두 번 저장하지 않는다: ${name}`, async () => {
    const server = getServer(), form = getForm();
    server.lost[name] = true;
    await assert.rejects(server.flow.registerWork(form), { message: '서버에 연결할 수 없어요.' });
    await server.flow.registerWork(form);
    const [version, ...rest] = server.works[0].versions;
    assert.equal(rest.length, 0);
    assert.equal(version.contributions.length, 2);
    assert.equal(version.evidences.length, 2);
    assert.equal(version.status, 'CHALLENGE_PENDING');
    assert.equal(server.getCount('POST /api/versions/:id/review-requests'), 1);
  });
}

test('검토 요청이 409여도 이미 요청돼 있으면 성공으로 본다. 아니면 실패다', async () => {
  const server = getServer(), form = getForm();
  server.fail['POST /api/versions/:id/review-requests'] = { status: 409, message: '제출 완료 상태에서만 검토를 요청할 수 있어요.' };
  await assert.rejects(server.flow.registerWork(form), { message: '제출 완료 상태에서만 검토를 요청할 수 있어요.' });
  server.fail['POST /api/versions/:id/review-requests'] = { status: 409, message: '제출 완료 상태에서만 검토를 요청할 수 있어요.', get code() { server.works[0].versions[0].status = 'CHALLENGE_PENDING'; return 'CONFLICT'; } };
  assert.equal((await server.flow.registerWork(form)).workId, server.works[0].workId);
});

test('검토 요청에서 실패한 뒤 위험 분석을 고치면 다시 분석하고, 그대로면 다시 하지 않는다', async () => {
  const server = getServer(), form = getForm();
  const fail = () => { server.fail['POST /api/versions/:id/review-requests'] = { status: 400, message: '검토 기한은 오늘 이후 날짜로 선택해 주세요.', fields: { dueDate: '검토 기한은 오늘 이후 날짜로 선택해 주세요.' } }; };
  fail();
  await assert.rejects(server.flow.registerWork(form));
  fail();
  await assert.rejects(server.flow.registerWork(form));
  assert.equal(server.getCount('POST /api/versions/:id/risk-assessments'), 1);
  form.riskScores = [3, 3, 1, 1];
  await server.flow.registerWork(form);
  assert.equal(server.getCount('POST /api/versions/:id/risk-assessments'), 2);
});

test('새 버전 등록은 작업을 만들지 않고 변경 사유를 보낸다. 버전이 저장되기 전에는 일부 저장이 아니다', async () => {
  const server = getServer();
  server.works.push({ workId: 5, versions: [{ versionId: 6, versionNo: 1, status: 'APPROVED', fileHash: 'c'.repeat(64), contributions: [], evidences: [] }] });
  const form = getForm({ isVersion: true, changeReason: ' 3장 보완 ', saved: server.flow.createSaved({ workId: 5, baseVersionNo: 1 }) });
  assert.equal(server.flow.isPartlySaved(form), false);
  const out = await server.flow.registerWork(form);
  assert.equal(out.workId, 5);
  assert.equal(server.getCount('POST /api/works'), 0);
  const upload = server.calls.find(c => c.name === 'POST /api/works/:id/versions');
  assert.equal(upload.id, 5);
  assert.equal(upload.form.data.changeReason, '3장 보완');
  assert.notEqual(out.versionId, 6);
});

test('취소 뒤 다시 요청하면 위험 분석과 검토 요청만 한다', async () => {
  const server = getServer();
  server.works.push({ workId: 5, versions: [{ versionId: 6, versionNo: 1, status: 'SUBMITTED', contributions: [], evidences: [] }] });
  await server.flow.requestReviewAgain(6, getForm());
  assert.deepEqual(server.getNames(), ['POST /api/versions/:id/risk-assessments', 'POST /api/versions/:id/review-requests']);
});

test('서버의 오류를 그 단계의 칸 오류로 바꾼다', () => {
  const { flow } = getServer();
  const getErrors = (key, error, index = 0) => flow.getFormErrors({ registerStep: { key, index }, ...error });
  assert.deepEqual(getErrors('WORK', { status: 400, message: 'm', fields: { title: '작업명' } }), { page: 0, errors: { title: '작업명' } });
  assert.deepEqual(getErrors('WORK', { status: 400, message: 'm', fields: { 'tools[0].toolName': '도구' } }), { page: 1, errors: { tool: '도구' } });
  assert.deepEqual(getErrors('VERSION', { status: 409, message: '직전 버전과 같은 파일이에요.', fields: {} }), { page: 0, errors: { file: '직전 버전과 같은 파일이에요.' } });
  assert.deepEqual(getErrors('CONTRIBUTION', { status: 400, message: 'c' }, 1), { page: 2, errors: { 'contribution-1': 'c' } });
  assert.deepEqual(getErrors('REQUEST', { status: 400, message: 'm', fields: { approverId: 'a' } }), { page: 4, errors: { approver: 'a' } });
  assert.deepEqual(getErrors('RISK', { status: 0, message: '서버에 연결할 수 없어요.' }), { page: null, errors: { submit: '위험 분석 단계에서 멈췄어요. 서버에 연결할 수 없어요.' } });
});

test('이어서 하기: 서버에 저장된 줄과 같은 내용의 양식 줄에 ID를 적고, 양식에 없는 줄을 돌려준다', () => {
  const { flow } = getServer(), form = getForm();
  const rest = flow.setSavedRows(form, {
    contributions: [{ recordId: 1, stage: 'DRAFT', actorType: 'AI', note: '초안' }, { recordId: 2, stage: 'IDEA', actorType: 'HUMAN', note: '다른 줄' }],
    evidence: [{ evidenceId: 7, type: 'SUPPORT_FILE', title: '실험', uri: '', fileHash: 'b'.repeat(64) }]
  });
  assert.deepEqual(form.contributions.map(c => c.recordId), [1, undefined]);
  assert.deepEqual(form.evidence.map(e => e.evidenceId), [undefined, 7]);
  assert.deepEqual(rest.contributions.map(c => c.recordId), [2]);
  assert.deepEqual(rest.evidence, []);
});

test('양식 검사: 검토자 · 최종 승인자는 사용자 ID로, 직전 버전과 같은 파일은 첫 단계에서 막는다', () => {
  assert.deepEqual(M.getRegistrationErrors(getForm()), {});
  assert.deepEqual(Object.keys(M.getRegistrationErrors(getForm({ reviewerId: null, approverId: null }), 4)), ['reviewer', 'approver']);
  assert.equal(M.getRegistrationErrors(getForm({ approverId: 2 }), 4).approver, '최종 승인자는 작성자 · 검토자와 다른 사람이어야 해요.');
  assert.equal(M.getRegistrationErrors(getForm({ isVersion: true, changeReason: '수정', baseHash: HASH }), 0).file, '직전 버전과 같은 파일이에요. 수정한 파일을 선택해 주세요.');
});

test('임시 저장: 사용자별로 두고 파일은 저장하지 않으며, 불러오면 state.draft가 된다', async () => {
  const values = {};
  const storage = { get: async key => ({ [key]: values[key] }), set: async v => Object.assign(values, structuredClone(v)), remove: async key => { delete values[key]; } };
  const serverState = createServerState();
  const store = createDraftStore(storage, serverState);
  const draft = await store.setDraft(1, getForm(), '2026-11-30T12:00:00Z');
  assert.equal(draft.file, null);
  assert.equal(draft.savedAt, '2026-11-30T12:00:00Z');
  assert.equal(draft.evidence[1].file, undefined);
  assert.equal(draft.evidence[1].fileHash, '');
  assert.ok(M.getRegistrationErrors({ ...draft }, 2)['evidence-1'], '파일 근거는 다시 골라야 한다');

  const state = await serverState.load({ userId: 1 });
  assert.equal(state.draft.title, ' 새 보고서 ');
  assert.equal((await serverState.load({ userId: 2 })).draft, null);
  await store.clearDraft(1);
  assert.equal(await store.getDraft(1), null);
});

test('임시 저장할 곳이 없으면 알려 준다', async () => {
  const store = createDraftStore(undefined, undefined);
  assert.equal(await store.getDraft(1), null);
  await assert.rejects(store.setDraft(1, getForm()), { message: '이 브라우저에는 임시 저장할 수 없어요.' });
});

test('읽어 둔 PDF의 해시는 보낼 파일의 해시와 같다', async () => {
  const server = getServer(), bytes = new TextEncoder().encode('%PDF-1.4 내용');
  const file = await M.prepareFile('a.pdf', bytes);
  await server.flow.registerWork(getForm({ file }));
  const sent = server.calls.find(c => c.name === 'POST /api/works/:id/versions').form;
  assert.equal(await core.getSha256(new Uint8Array(await sent.file.arrayBuffer())), sent.data.fileHash);
});
