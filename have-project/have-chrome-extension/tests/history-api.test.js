// 묶음 7 — 이력 슬라이스(work.events, 취소 사유)와 할 일 수
// 실행: node --test tests/history-api.test.js
const test = require('node:test');
const assert = require('node:assert/strict');
const createHistoryApi = require('../scripts/api/history-api.js');
const createServerState = require('../scripts/api/server-state.js');
const R = require('../scripts/review-model.js');

const EVENTS = [
  { eventId: 3, versionNo: 1, action: 'CANCEL_REQUEST', actor: { userId: 1, name: '김하늘' }, reason: '파일을 잘못 올렸어요.', occurredAt: '2026-11-30T07:00:00Z', eventHash: 'c' },
  { eventId: 2, versionNo: 1, action: 'VERIFY', actor: null, reason: null, occurredAt: '2026-11-30T06:00:00Z', eventHash: 'b' },
  { eventId: 1, versionNo: null, action: 'CREATE_WORK', actor: { userId: 1, name: '김하늘' }, reason: null, occurredAt: '2026-11-30T05:00:00Z', eventHash: 'a' }
];

test('서버의 이력(시간 역순)을 1.1.0의 events(시간 순)로 바꾸고 취소 사유를 채운다', async () => {
  const serverState = createServerState(), paths = [];
  createHistoryApi({ request: async (method, path) => { paths.push(path); return structuredClone(EVENTS); } }, serverState);
  serverState.addLoader('work', 1, async state => {
    state.works.push({ workId: 7, events: [], versions: [{ n: 1, canceledRequests: [{ cancelReason: '' }] }, { n: 2, canceledRequests: [] }] });
  });
  const state = await serverState.load({});
  assert.deepEqual(paths, ['/api/works/7/history']);
  assert.deepEqual(state.works[0].events.map(e => [e.id, e.n, e.action, e.actor, e.note]), [['1', null, 'CREATE_WORK', '김하늘', ''],
    ['2', 1, 'VERIFY', '', ''], ['3', 1, 'CANCEL_REQUEST', '김하늘', '파일을 잘못 올렸어요.']]);
  assert.equal(state.works[0].versions[0].canceledRequests[0].cancelReason, '파일을 잘못 올렸어요.');
});

test('할 일 수는 내 확인 필요 · 등록을 마치지 않은 작업 · 검토할 작업 · 승인할 작업의 합이다', () => {
  const getWork = (ownerId, status, request = {}) => ({ title: '', ownerId, versions: [{ n: 1, status, file: { name: '' }, request }] });
  const state = { pendingWorks: [{ ownerId: 1 }, { ownerId: 2 }], works: [getWork(1, 'CHALLENGE_PENDING'), getWork(1, 'APPROVED'), getWork(1, 'SUBMITTED', null),
    getWork(2, 'REVIEW_PENDING', { reviewer: '김하늘' }), getWork(2, 'CHALLENGE_PENDING', { reviewer: '김하늘' }), getWork(3, 'APPROVAL_PENDING', { approver: '김하늘' })] };
  assert.equal(R.getTodoCount(state, { userId: 1, name: '김하늘' }), 5);
  assert.equal(R.getTodoCount(state, { userId: 9, name: '없는 사람' }), 0);
});
