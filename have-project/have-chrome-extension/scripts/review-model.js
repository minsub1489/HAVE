/* HAVE 검토 · 승인 대기 목록과 검토 입력 검사 — 화면이 미리 알려 주는 용도이고, 결정은 서버가 다시 검사한다.
   묶음 10(1130): 상태를 바꾸는 규칙(startReview · approve · revoke …)은 모두 서버에 있어 지웠다. */
(function (root, factory) {
  const isNode = typeof module === 'object' && module.exports;
  const api = isNode ? factory(require('./model.js'), require('./core.js')) : factory(root.HaveModel, root.HaveCore);
  if (isNode) module.exports = api;
  else root.HaveReviewModel = api;
})(globalThis, function (model, core) {
  'use strict';

  /** 검토·승인 대기 목록 (IReviewAPI.getAssignedRequests, IApprovalAPI.getApprovalTargets) */
  function getPendingWorks(state, mode, actor) {
    return state.works.filter(work => {
      const v = model.getLatestVersion(work);
      if (mode === 'review') return ['REVIEW_PENDING', 'IN_REVIEW'].includes(v.status) && v.request?.reviewer === actor;
      if (mode === 'approval') return v.status === 'APPROVAL_PENDING' && v.request?.approver === actor;
      return false;
    });
  }
  /** 로그인한 사용자(user: { userId, name })가 지금 할 일의 수: 내 확인 필요 + 등록을 마치지 않은 작업 + 검토할 작업 + 승인할 작업. 배지와 팝업이 쓴다 (묶음 7) */
  function getTodoCount(state, user) {
    const mine = { ...state, works: state.works.filter(w => w.ownerId === user.userId) };
    return model.getWorks(mine, '', 'attention').length + (state.pendingWorks || []).filter(w => w.ownerId === user.userId).length
      + getPendingWorks(state, 'review', user.name).length + getPendingWorks(state, 'approval', user.name).length;
  }

  // ── UC04 검토 ───────────────────────────────────────────────
  /** 검토 통과를 막는 이유 목록 (Review.isPassed가 거짓이 되는 이유) */
  function getReviewBlockers(version, payload) {
    const rule = model.getGateRule(model.getVersionLevel(version));
    const evaluations = payload.evaluations || [];
    const errors = [];
    if (evaluations.length !== rule.kinds.length || evaluations.some(e => !e || ![0, 1, 2].includes(e.score) || !core.isText(e.reason || '', 2000)))
      errors.push('모든 답변에 점수(0~2)와 근거를 입력해 주세요.');
    else {
      const total = evaluations.reduce((sum, e) => sum + e.score, 0);
      if (total < rule.minScore) errors.push(`통과하려면 ${rule.maxScore}점 중 ${rule.minScore}점 이상이어야 해요 (위험 ${model.LEVEL[rule.level]}).`);
      if (evaluations.some(e => e.critical)) errors.push('치명 오류가 있는 답변이 있으면 통과할 수 없어요. 수정을 요청해 주세요.');
    }
    if (!Array.isArray(payload.checks) || payload.checks.length !== model.CHECKLIST.length || payload.checks.some(c => c !== true))
      errors.push('체크리스트 4항목을 모두 확인해 주세요.');
    if (!core.isText(payload.memo || '', 2000)) errors.push('검토 메모를 2,000자 이내로 적어 주세요.');
    return errors;
  }
  function getRevisionBlockers(payload) {
    const errors = [];
    const items = payload.feedbackItems || [];
    if (!items.length || items.some(i => !core.isText(i.section || '', 100) || !core.isText(i.content || '', 1000))) errors.push('보완 요청 항목을 한 개 이상, 대상 구간과 내용을 함께 적어 주세요.');
    if (!/^\d{4}-\d{2}-\d{2}$/.test(payload.dueDate || '') || payload.dueDate < new Date().toISOString().slice(0, 10)) errors.push('보완 기한을 오늘 이후 날짜로 선택해 주세요.');
    if (!core.isText(payload.memo || '', 2000)) errors.push('검토 메모를 2,000자 이내로 적어 주세요.');
    return errors;
  }

  return { getPendingWorks, getTodoCount, getReviewBlockers, getRevisionBlockers };
});
