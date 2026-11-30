/* HAVE 화면 — 검토 화면의 공통 틀과 결정 제출 — 양식 그리기는 review-ui.js(HaveReviewUI)
   1130(2단계 기반): 서버 방식으로 바꿨다. "역할 시연" 선택을 없애고 로그인한 사용자의 것만 보여 준다. 결정은 runCommand로 서버에 보낸다.
   묶음 10(1130): 최종 승인 · 철회는 c-remote.js에 있어 여기서 뺐다. 검토 결정은 review.js가 addRoleDecision으로 등록한다.
   담당: B · C 공동
   app.js의 상태 변수와 공통 도구를 그대로 쓰므로 app.html에서 app.js 다음에 불러온다. */
'use strict';

/** 검토할 작업 목록(work가 없을 때)과 작업 검토 화면 */
function showRoleScreen(work, n) {
  const intro = work ? showHeading('작업 검토', work.title, showLink('#review-queue', '대기 목록', 'btn')) : showHeading('검토할 작업', `${reviewerActor} 님에게 온 작업이에요.`);
  let content;
  if (!work) content = V.showQueue(state, reviewerActor, viewHelpers);
  else {
    const version = n ? M.getVersion(work, n) : M.getLatestVersion(work);
    if (version?.status === 'IN_REVIEW' && (!reviewDraft || reviewDraft.versionId !== version.id)) {
      reviewDraft = getReviewDraft(version);
    }
    content = V.showDetail(version, reviewerActor, { work, reviewDraft }, viewHelpers);
  }
  return showShell(`<div class="review-demo">${intro}${work ? showContext(work) : ''}${content}</div>`, '검토할 작업');
}

// ── 역할 결정 ──────────────────────────────────────────────────
// 결정별 처리는 review.js가 addRoleDecision으로 등록한다.
// 처리기는 { run, message }를 돌려준다. run은 서버 API를 부르는 함수이고, 여기서 runCommand로 실행한 뒤 화면을 다시 불러온다.
//   예) addRoleDecision('review', async (form, decision, work) => ({ run: () => HaveReviewApi.submitReview(requestId, body), message: '검토를 통과시켰어요.' }));
// 사용자가 확인 창에서 취소했거나 입력 오류를 직접 보여 줬으면 아무것도 돌려주지 않는다.
const roleDecisions = {};
function addRoleDecision(mode, run) { roleDecisions[mode] = run; }
async function runRoleDecision(event) {
  if (roleSubmitting || saving) return;
  const form = event.target, mode = form.dataset.roleMode, decision = event.submitter?.value, work = getCurrentWork();
  roleSubmitting = true;
  try {
    const out = await roleDecisions[mode]?.(form, decision, work);
    if (!out) return;
    if (await runCommand(out.run, { message: out.message, form })) reviewDraft = null;
    else if (Object.keys(commandError?.fields || {}).length > 1 && form.isConnected) V.showError(form, Object.values(commandError.fields).join(' '));   // 모자란 조건을 모두 보여 준다
  } catch (error) { V.showError(form, error.message); }
  finally { roleSubmitting = false; }
}

// ── 이벤트 처리 등록 (app.js의 addAction · addHandler) ──
addHandler('submit', event => { const form = event.target; return !!(form.matches('[data-role-mode]')); }, async event => { const form = event.target; event.preventDefault(); await runRoleDecision(event); return; });
