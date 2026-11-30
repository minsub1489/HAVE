/* HAVE 화면 — 알림 (NotificationView) — UC09
   담당: D
   묶음 7(1130): 로그인한 사용자의 알림만 보여 주고 읽음 처리를 서버에 연결. "시연 계정" 선택을 없앰
   app.js(1.1.0)에서 옮겨 온 코드다(1128). app.js의 상태 변수와 공통 도구를 그대로 쓰므로 app.html에서 app.js 다음에 불러온다. */
'use strict';

function showNotifications() {
  const list = M.getNotifications(state, notifUser);
  return showHeading('알림', '검토 요청, 수정 요청, 승인, 철회 같은 일을 받는 사람에게 알려요.', `<button class="btn" data-action="read-all" ${M.getUnreadCount(state, notifUser) ? '' : 'disabled'}>모두 읽음</button>`) +
    `<section class="panel">${list.length ? `<ul class="notif-list">${list.map(n => `<li data-unread="${!n.readAt}"><button type="button" data-action="read-notification" data-id="${escapeHtml(n.id)}"><span class="notif-dot" aria-hidden="true"></span><span class="grow"><span class="notif-text">${escapeHtml(M.getNotificationText(state, n))}</span><small class="muted">${getTimeText(n.createdAt)}${n.readAt ? '' : ' · 읽지 않음'}</small></span>${showIcon('chevron')}</button></li>`).join('')}</ul>` : `<div class="empty">${showIcon('bell')}<h2>알림이 없어요</h2></div>`}</section>`;
}

// ── 이벤트 처리 등록 (app.js의 addAction · addHandler) ──
/** 알림을 눌렀을 때 갈 화면. 역할은 계정이 아니라 그 작업에서의 역할(myRoles)로 정한다 */
function getNotificationRoute(n, work) {
  const latest = M.getVersion(work, n.n) === M.getLatestVersion(work), isMine = role => work.myRoles.includes(role);
  if (isMine('REVIEWER') && latest && ['REVIEW_REQUESTED', 'ANSWERS_SUBMITTED', 'RESUBMITTED'].includes(n.type)) return getWorkRoute(work, 'review');
  if (isMine('APPROVER') && latest && n.type === 'REVIEW_PASSED') return getWorkRoute(work, 'approval');
  if (n.type === 'CERTIFICATE_ISSUED') return getWorkRoute(work, 'certificate') + '/' + n.n;
  return getWorkRoute(work);
}
addAction('read-notification', async button => {
  const n = state.notifications.find(x => x.id === button.dataset.id);
  if (!n) return;
  const target = M.getWork(state, n.workId);
  if (!n.readAt && !(await runCommand(() => HaveNotificationApi.setRead(n.notificationId)))) return;
  if (target) await go(getNotificationRoute(n, target), true);   // 구성원에서 빠진 작업이면 읽음 처리만 한다
});
addAction('read-all', async () => {
  const unread = M.getNotifications(state, notifUser).filter(n => !n.readAt);
  await runCommand(async () => { for (const n of unread) await HaveNotificationApi.setRead(n.notificationId); }, { message: '알림을 모두 읽음으로 바꿨어요.' });
});
