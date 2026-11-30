/* HAVE API 모듈 — 07 알림 (INotificationQuery, docs/api.md 10절). 담당: D
   원시 호출: 주소마다 함수 하나. 서버 상태: 알림 슬라이스의 로더를 등록한다. */
(function (root, createNotificationApi) {
  if (typeof module === 'object' && module.exports) module.exports = createNotificationApi;
  else root.HaveNotificationApi = createNotificationApi(root.HaveApi, root.HaveServerState);
})(globalThis, function createNotificationApi(api, serverState) {
  'use strict';

  // ── 원시 호출 ──
  const getNotifications = (unread = false) => api.request('GET', '/api/notifications' + api.getQuery({ unread: unread ? 'true' : '' }));
  const setRead = notificationId => api.request('POST', `/api/notifications/${notificationId}/read`);

  // ── 서버 상태: 알림 슬라이스 ──
  /**
   * 서버의 알림(10.1) → 1.1.0의 notification. 서버는 versionId만 주므로 작업과 버전 번호는 state.works에서 찾는다.
   * 내 작업 목록에 없는 버전이면 workId가 null이고, 화면은 1.1.0처럼 "삭제된 작업"으로 보여 준다.
   */
  function getNotificationView(item, state, user) {
    let workId = null, n = null;
    for (const work of state.works) {
      const version = work.versions.find(v => v.versionId === item.versionId);
      if (version) { workId = work.id; n = version.n; break; }
    }
    return { id: String(item.notificationId), notificationId: item.notificationId, to: user.name, type: item.type, versionId: item.versionId,
      workId, n, createdAt: item.createdAt, readAt: item.readAt || null };
  }

  async function loadNotifications(state, user) {
    state.notifications = (await getNotifications()).map(item => getNotificationView(item, state, user));
  }
  serverState?.addLoader('notification', 60, loadNotifications);

  return { getNotifications, setRead, getNotificationView, loadNotifications };
});
