/* HAVE 화면 — 검토 · 승인 화면의 공통 틀과 결정 제출 — 양식 그리기는 review-ui.js(HaveReviewUI)
   1130(2단계 기반): 서버 방식으로 바꿨다. "역할 시연" 선택을 없애고 로그인한 사용자의 것만 보여 준다. 결정은 runCommand로 서버에 보낸다.
   결정 처리는 review.js · approval.js가 addRoleDecision으로 등록한다.
   담당: B · C 공동
   app.js(1.1.0)에서 옮겨 온 코드다(1128, 동작은 그대로). app.js의 상태 변수와 공통 도구를 그대로 쓰므로 app.html에서 app.js 다음에 불러온다. */
'use strict';

function showRoleScreen(mode, work, n) {
  const isReview = mode === 'review', actor = isReview ? reviewerActor : approverActor;
  const label = isReview ? '검토할 작업' : '승인할 작업', queue = isReview ? '#review-queue' : '#approval-queue';
  const picker = '';
  const intro = work ? showHeading(isReview ? '작업 검토' : '최종 승인', work.title, showLink(queue, '대기 목록', 'btn')) : showHeading(label, `${actor} 님에게 온 작업이에요.`);
  let content;
  if (!work) content = V.showQueue(state, mode, actor, viewHelpers);
  else {
    const version = n ? M.getVersion(work, n) : M.getLatestVersion(work);
    if (isReview && version.status === 'IN_REVIEW' && (!reviewDraft || reviewDraft.versionId !== version.id)) {
      reviewDraft = { versionId: version.id, evaluations: version.request.challenges.map(() => null), checks: M.CHECKLIST.map(() => false), memo: '', feedbackItems: [{ section: '', content: '' }], dueDate: core.getDateAfter(3) };
    }
    // 승인 조건은 서버가 계산한 값이다(approval-api.js의 로더가 approvalCase.conditions에 둔다)
    const conditions = !isReview && version.status === 'APPROVAL_PENDING' ? (version.approvalCase?.conditions || null) : null;
    content = V.showDetail(state, work, mode, actor, { n, reviewDraft, conditions }, viewHelpers);
  }
  return showShell(`<div class="review-demo">${intro}${picker}${work ? showContext(work) : ''}${content}</div>`, label);
}

/** 1.1.0의 "역할 시연" 전환 자리. 서버 방식에서는 로그인한 사용자가 곧 역할이라 할 일이 없다(다른 파일이 부르므로 이름만 남긴다). */
function setActorFromRoute() {}

// ── 역할 결정 (검토 · 승인 · 반려 · 철회) ──────────────────────────
// 결정별 처리는 review.js(검토)와 approval.js(승인 · 반려 · 철회)가 addRoleDecision으로 등록한다.
// 처리기는 { run, message }를 돌려준다. run은 서버 API를 부르는 함수이고, 여기서 runCommand로 실행한 뒤 화면을 다시 불러온다.
//   예) addRoleDecision('review', async (form, decision, work) => ({ run: () => HaveReviewApi.submitReview(requestId, body), message: '검토를 통과시켰어요.' }));
//   done(선택): 성공해서 화면을 다시 불러온 뒤에 부를 함수(예: 증명서 발급 상태를 다시 조회하기 시작)
// 사용자가 확인 창에서 취소했거나 입력 오류를 직접 보여 줬으면 아무것도 돌려주지 않는다.
// 1.1.0의 { next, message }(브라우저에서 계산한 다음 상태)를 돌려주는 처리기는 아직 서버에 연결되지 않은 것으로 본다.
const roleDecisions = {};
function addRoleDecision(mode, run) { roleDecisions[mode] = run; }
async function runRoleDecision(event) {
  if (roleSubmitting || saving) return;
  const form = event.target, mode = form.dataset.roleMode, decision = event.submitter?.value, work = getCurrentWork();
  roleSubmitting = true;
  try {
    const out = await roleDecisions[mode]?.(form, decision, work);
    if (!out) return;
    if (typeof out.run !== 'function') { V.showError(form, '이 결정은 아직 서버에 연결되지 않았어요.'); return; }
    if (await runCommand(out.run, { message: out.message, form })) { reviewDraft = null; out.done?.(); }
  } catch (error) { V.showError(form, error.message); }
  finally { roleSubmitting = false; }
}

// ── 이벤트 처리 등록 (app.js의 addAction · addHandler) ──
addHandler('submit', event => { const form = event.target; return !!(form.matches('[data-role-mode]')); }, async event => { const form = event.target; event.preventDefault(); await runRoleDecision(event); return; });
