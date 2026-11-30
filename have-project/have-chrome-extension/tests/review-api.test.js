// 묶음 2 · 3 · 5 — 검토 슬라이스: 임시 저장한 답변 · 평가, 취소된 요청, 재제출로 이어진 요청
// 실행: node --test tests/review-api.test.js
const test = require('node:test');
const assert = require('node:assert/strict');
const createReviewApi = require('../scripts/api/review-api.js');
const createServerState = require('../scripts/api/server-state.js');

const getRequest = (values = {}) => ({ requestId: 31, versionId: 21, state: 'REQUESTED', reviewer: { userId: 2, name: '김지은' }, approver: { userId: 4, name: '박서연' },
  message: '', dueDate: '2026-12-02', requestedAt: '2026-11-30T05:14:02Z', review: null,
  risk: { assessmentSeq: 1, policyVersion: 'GP-2026-1', aiUsageScore: 2, importanceScore: 2, evidenceGapScore: 1, pastFailureScore: 0, rationale: '근거', total: 5, level: 'MEDIUM' }, ...values });
const getChallenge = (values = {}) => ({ challengeId: 71, kind: 'TEACH_BACK', prompt: '설명', rubric: null, response: null, evaluation: null, reference: null, ...values });

async function load(request, challenges, versions) {
  const serverState = createServerState();
  createReviewApi({ getQuery: () => '', request: async (method, path) => path.endsWith('/challenges') ? challenges : request }, serverState);
  serverState.addLoader('work', 1, async state => { state.works.push({ versions }); });
  return (await serverState.load({})).works[0].versions;
}
const getVersion = (values = {}) => ({ versionId: 21, n: 1, revisionRound: null, risk: null, request: null, canceledRequests: [], ...values });

test('임시 저장한 답변은 제출 시각 없이, 임시 저장한 평가 · 체크는 검토에 채워진다', async () => {
  const [version] = await load(getRequest({ state: 'IN_REVIEW', review: { reviewId: 35, state: 'IN_PROGRESS', memo: '쓰는 중', reviewDigest: null, feedback: null,
    checks: [{ itemId: 1, criterion: 'a', required: true, checked: true }, { itemId: 2, criterion: 'b', required: true, checked: false }] } }),
  [getChallenge({ response: { responseId: 81, answer: '쓰는 중', confidence: 'LOW', submittedAt: null }, evaluation: { score: 1, reason: '', critical: false } })], [getVersion()]);
  assert.equal(version.request.challenges[0].answer, '쓰는 중');
  assert.equal(version.request.challenges[0].submittedAt, null);
  assert.deepEqual(version.review.evaluations, [{ score: 1, reason: '', critical: false }]);
  assert.deepEqual(version.review.checks, [true, false]);
  assert.equal(version.review.checkItems[1].itemId, 2);
  assert.equal(version.request.copiedFrom, undefined);
});

test('취소된 요청은 canceledRequests로 가고 위험 분석은 남는다', async () => {
  const [version] = await load(getRequest({ state: 'CANCELED' }), [getChallenge()], [getVersion()]);
  assert.equal(version.request, null);
  assert.equal(version.canceledRequests[0].requestId, 31);
  assert.equal(version.risk.total, 5);
});

test('근거를 바꾼 재제출: 이전 답변이 참고로 붙고 답변을 다시 받는다', async () => {
  const base = getVersion({ versionId: 20, n: 1, revisionRound: { submittedVersionId: 21 } });
  const versions = await load(getRequest(), [getChallenge({ reference: { versionNo: 1, answer: '이전 답변', confidence: 'HIGH' } })], [base, getVersion({ n: 2 })]);
  assert.deepEqual(versions[1].request.challenges[0].previous, { n: 1, answer: '이전 답변', confidence: 'HIGH' });
  assert.equal(versions[1].request.copiedFrom, 1);
  assert.equal(versions[1].request.answersReset, true);
  assert.equal(versions[1].risk.copiedFrom, 1);
  assert.equal(versions[0].request.copiedFrom, undefined);
});

test('근거가 그대로인 재제출: 답변이 이어졌다고 표시한다', async () => {
  const base = getVersion({ versionId: 20, n: 1, revisionRound: { submittedVersionId: 21 } });
  const versions = await load(getRequest(), [getChallenge({ response: { responseId: 1, answer: '답', confidence: 'LOW', submittedAt: '2026-11-30T05:14:02Z' } })], [base, getVersion({ n: 2 })]);
  assert.equal(versions[1].request.copiedFrom, 1);
  assert.equal(versions[1].request.answersReset, false);
});
