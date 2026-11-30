/* HAVE 화면 — 검토 (ReviewPanelView) — UC04
   담당: B
   묶음 3(1130): 검토 시작 · 임시 저장 · 통과 · 수정 요청을 서버에 연결
   app.js(1.1.0)에서 옮겨 온 코드다(1128). app.js의 상태 변수와 공통 도구를 그대로 쓰므로 app.html에서 app.js 다음에 불러온다. */
'use strict';

function setReviewFromPage() {
  const form = $('#role-review');
  if (form && reviewDraft) Object.assign(reviewDraft, V.getReviewInput(form, reviewDraft.evaluations.length));
}

/** 검토 양식의 처음 값. 서버에 임시 저장한 평가 · 체크 · 메모가 있으면 채운다(보완 항목과 기한은 서버에 임시 저장하지 않는다) */
function getReviewDraft(version) {
  const r = version.review;
  return { versionId: version.id, evaluations: version.request.challenges.map((_, i) => r?.evaluations?.[i] ? { ...r.evaluations[i] } : null),
    checks: M.CHECKLIST.map((_, i) => r?.checks?.[i] === true), memo: r?.memo || '', feedbackItems: [{ section: '', content: '' }], dueDate: core.getDateAfter(3) };
}

/** 화면의 검토 입력 → docs/api.md 5.10 · 5.11의 본문 */
function getReviewBody(draft, version) {
  return {
    evaluations: version.request.challenges.map((c, i) => ({ challengeId: c.challengeId, score: draft.evaluations[i]?.score ?? null, reason: draft.evaluations[i]?.reason || '', critical: !!draft.evaluations[i]?.critical })),
    checks: version.review.checkItems.map((item, i) => ({ itemId: item.itemId, checked: !!draft.checks[i] })),
    memo: draft.memo || ''
  };
}

/** → docs/api.md 5.12의 본문 */
function getRevisionBody(draft, version) {
  return { ...getReviewBody(draft, version), feedbackItems: draft.feedbackItems.map(i => ({ targetSection: i.section.trim(), content: i.content.trim() })), dueDate: draft.dueDate };
}

// ── 이벤트 처리 등록 (app.js의 addAction · addHandler · role.js의 addRoleDecision) ──
addRoleDecision('review', async (form, decision, work) => {
  setReviewFromPage();
  const v = M.getLatestVersion(work);
  const label = decision === 'PASS' ? '검토 통과' : '수정 요청';
  if (decision === 'REVISION_REQUIRED') { const b = R.getRevisionBlockers(reviewDraft); if (b.length) throw new Error(b.join(' ')); }
  if (!(await confirmDialog(label + '을 기록할까요?', `${work.title} · v${v.n} · ${reviewerActor}\n결정은 바꿀 수 없어요.`, label, '취소'))) return;
  const { requestId } = v.request, message = label + ' 기록을 저장했어요.';
  const body = decision === 'PASS' ? getReviewBody(reviewDraft, v) : getRevisionBody(reviewDraft, v);
  return { run: () => decision === 'PASS' ? HaveReviewApi.submitReview(requestId, body) : HaveReviewApi.requestRevision(requestId, body), message };
});
addAction('start-review', async (button, work, action) => {
  const { requestId } = M.getLatestVersion(work).request;
  const out = await runCommand(() => HaveReviewApi.startReview(requestId));
  if (out) { render(true); showToast(out.halted ? '파일 해시가 달라 검토를 중지했어요.' : '파일 해시가 일치해요. 검토를 시작했어요.'); }
});
addAction('save-review', async (button, work, action) => {
  setReviewFromPage();
  const v = M.getLatestVersion(work), body = getReviewBody(reviewDraft, v);
  await runCommand(() => HaveReviewApi.saveReviewDraft(v.request.requestId, body), { message: '검토 내용을 임시 저장했어요.', form: $('#role-review') });
});
addAction('add-feedback', async (button, work, action) => { setReviewFromPage(); reviewDraft.feedbackItems.push({ section: '', content: '' }); dirty = true; render(); });
addAction('remove-feedback', async (button, work, action) => { setReviewFromPage(); reviewDraft.feedbackItems.splice(Number(button.dataset.index), 1); dirty = true; render(); });
addHandler('input', event => { const review = event.target.closest('#role-review'); return !!(review && reviewDraft); }, event => {
  const review = event.target.closest('#role-review');
  setReviewFromPage(); dirty = true;
  const v = M.getLatestVersion(getCurrentWork()), rule = M.getGateRule(M.getVersionLevel(v));
  const blockers = R.getReviewBlockers(v, reviewDraft), list = review.querySelector('[data-review-blockers]');
  list.replaceChildren(...blockers.map(b => Object.assign(document.createElement('li'), { textContent: b }))); list.hidden = !blockers.length;
  review.querySelector('[data-review-pass]').disabled = !!blockers.length;
  review.querySelector('[data-check-count]').textContent = `${reviewDraft.checks.filter(Boolean).length} / 4`;
  review.querySelector('[data-review-score]').textContent = `${reviewDraft.evaluations.reduce((s, e) => s + (Number.isInteger(e?.score) ? e.score : 0), 0)} / ${rule.maxScore}점 · ${rule.minScore}점 이상 통과 (위험 ${M.LEVEL[rule.level]})`;
});
