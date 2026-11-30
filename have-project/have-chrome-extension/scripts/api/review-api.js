/* HAVE API 모듈 — 03 Review (IReviewAPI, docs/api.md 5절). 담당: B
   원시 호출: 주소마다 함수 하나, 이름은 서버 오퍼레이션과 같다. 응답은 서버 JSON 그대로다.
   서버 상태: 검토 슬라이스(위험 분석 · 검토 요청 · 과제와 답변 · 검토)의 로더를 등록한다. */
(function (root, createReviewApi) {
  if (typeof module === 'object' && module.exports) module.exports = createReviewApi;
  else root.HaveReviewApi = createReviewApi(root.HaveApi, root.HaveServerState);
})(globalThis, function createReviewApi(api, serverState) {
  'use strict';

  // ── 원시 호출 ──
  const assessRisk = (versionId, body) => api.request('POST', `/api/versions/${versionId}/risk-assessments`, { body });
  const requestReview = (versionId, body) => api.request('POST', `/api/versions/${versionId}/review-requests`, { body });
  const getReviewRequest = versionId => api.request('GET', `/api/versions/${versionId}/review-request`);
  /** 2단계(B15). body: { reason } */
  const cancelRequest = (requestId, body) => api.request('POST', `/api/review-requests/${requestId}/cancel`, { body });
  const getChallenges = requestId => api.request('GET', `/api/review-requests/${requestId}/challenges`);
  /** 2단계(B15). body: { answers: [{ challengeId, answer, confidence }] } */
  const saveAnswers = (requestId, body) => api.request('PUT', `/api/review-requests/${requestId}/answers`, { body });
  const submitAnswers = (requestId, body) => api.request('POST', `/api/review-requests/${requestId}/answers/submit`, { body });
  /** state: 'REQUESTED,IN_REVIEW'(기본) 처럼 쉼표로 */
  const getAssignedRequests = (state = '') => api.request('GET', '/api/review-requests' + api.getQuery({ assignee: 'me', state }));
  const startReview = requestId => api.request('POST', `/api/review-requests/${requestId}/review/start`);
  /** 2단계(B15). body: { evaluations, checks, memo } */
  const saveReviewDraft = (requestId, body) => api.request('PUT', `/api/review-requests/${requestId}/review/draft`, { body });
  const submitReview = (requestId, body) => api.request('POST', `/api/review-requests/${requestId}/review/submit`, { body });
  /** 2단계(B13). body: 5.11의 본문 + { feedbackItems, dueDate } */
  const requestRevision = (requestId, body) => api.request('POST', `/api/review-requests/${requestId}/review/revision-request`, { body });

  // ── 서버 상태: 검토 슬라이스 ──
  const HALTED_REASON = '등록된 파일의 해시가 등록 당시 값과 달라요.';

  /** 서버의 risk(docs/api.md 2.3) → 1.1.0의 risk. scores는 [AI 사용 비중, 중요도, 검증 근거 부족, 과거 실패] 순서 */
  function getRiskView(risk) {
    if (!risk) return null;
    return { seq: risk.assessmentSeq, scores: [risk.aiUsageScore, risk.importanceScore, risk.evidenceGapScore, risk.pastFailureScore],
      rationale: risk.rationale || '', policyVersion: risk.policyVersion, level: risk.level, total: risk.total };
  }

  /** 서버의 과제(5.5) → 1.1.0의 challenge. 1.1.0은 답변을 과제 안에 둔다 */
  function getChallengeView(challenge) {
    const view = { id: String(challenge.challengeId), challengeId: challenge.challengeId, kind: challenge.kind, prompt: challenge.prompt,
      rubric: challenge.rubric || null, answer: challenge.response?.answer || '', confidence: challenge.response?.confidence || null,
      submittedAt: challenge.response?.submittedAt || null, responseId: challenge.response?.responseId ?? null };
    if (challenge.reference) {
      view.previous = { n: challenge.reference.versionNo, answer: challenge.reference.answer, confidence: challenge.reference.confidence || null };
    }
    return view;
  }

  /** 서버의 Review(2.4)와 과제별 평가 → 1.1.0의 review. checks는 체크리스트 순서의 참 · 거짓, 서버 항목은 checkItems에 둔다 */
  function getReviewView(review, challenges, reviewerName) {
    if (!review) return null;
    const items = review.checks || [];
    return { id: String(review.reviewId), reviewId: review.reviewId, state: review.state, actor: reviewerName, startedAt: null,
      evaluations: challenges.map(c => c.evaluation ? { score: c.evaluation.score, reason: c.evaluation.reason || '', critical: !!c.evaluation.critical } : null),
      checks: items.map(item => !!item.checked), checkItems: items.map(item => ({ itemId: item.itemId, criterion: item.criterion, required: item.required })),
      memo: review.memo || '',
      feedbackItems: (review.feedback?.items || []).map(item => ({ id: String(item.feedbackItemId), feedbackItemId: item.feedbackItemId,
        section: item.targetSection, content: item.content })),
      decision: review.feedback?.decision || null, decidedAt: null, digest: review.reviewDigest || '',
      haltedReason: review.state === 'HALTED' ? HALTED_REASON : '' };
  }

  /** 버전 하나에 검토 슬라이스를 채운다. request는 서버의 ReviewRequest(2.3), challenges는 5.5의 목록 */
  function setReviewView(version, request, challenges) {
    version.risk = getRiskView(request.risk);
    version.riskHistory = version.risk ? [version.risk] : [];
    const view = { id: String(request.requestId), requestId: request.requestId, reviewer: request.reviewer?.name || '', reviewerId: request.reviewer?.userId ?? null,
      approver: request.approver?.name || '', approverId: request.approver?.userId ?? null, message: request.message || '', dueDate: request.dueDate || '',
      state: request.state, requestedAt: request.requestedAt, riskSeq: request.risk?.assessmentSeq ?? null,
      challenges: challenges.map(getChallengeView) };
    if (request.state === 'CANCELED') {
      // 1.1.0은 취소된 요청을 따로 모으고 현재 요청을 비운다
      version.canceledRequests = [{ ...view, cancelReason: request.cancelReason || '' }];
      version.request = null;
      version.review = null;
      return;
    }
    version.request = view;
    version.review = getReviewView(request.review, challenges, view.reviewer);
  }

  /** 재제출로 생긴 버전: 위험 평가 · 과제가 어느 버전에서 이어졌는지(copiedFrom), 근거가 바뀌어 답변을 다시 받는지(answersReset) */
  function setCopiedView(version, work) {
    const base = work.versions.find(v => v.revisionRound?.submittedVersionId === version.versionId);
    const request = version.request || version.canceledRequests.at(-1);
    if (!base || !request) return;
    request.copiedFrom = base.n;
    request.answersReset = request.challenges.some(c => c.previous);
    if (version.risk) version.risk.copiedFrom = base.n;
  }

  async function loadReviews(state) {
    await serverState.forEachVersion(state, async (version, work) => {
      const request = await serverState.getOrNull(getReviewRequest(version.versionId));
      if (!request) return;
      setReviewView(version, request, await getChallenges(request.requestId));
      setCopiedView(version, work);
    });
  }
  serverState?.addLoader('review', 20, loadReviews);

  return { assessRisk, requestReview, getReviewRequest, cancelRequest, getChallenges, saveAnswers, submitAnswers, getAssignedRequests,
    startReview, saveReviewDraft, submitReview, requestRevision,
    getRiskView, getChallengeView, getReviewView, setReviewView, setCopiedView, loadReviews };
});
