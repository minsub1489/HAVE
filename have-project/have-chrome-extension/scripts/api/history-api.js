/* HAVE API 모듈 — 07 이력 조회 (IHistoryQuery, docs/api.md 9절). 담당: D
   원시 호출의 함수 모양은 C의 화면 screens/c-remote.js가 쓰는 그대로다.
   서버 상태(묶음 7): 이력 슬라이스의 로더가 work.events를 1.1.0 모양({ id, n, action, actor, at, note, eventHash }, 시간 순)으로 채운다.
   작업 목록의 "최근 변경 시각", 작업 상세의 "최근 활동", 취소한 요청의 사유가 이것을 쓴다. */
(function (root, createHistoryApi) {
  if (typeof module === 'object' && module.exports) module.exports = createHistoryApi;
  else root.HaveHistoryApi = createHistoryApi(root.HaveApi, root.HaveServerState);
})(globalThis, function createHistoryApi(api, serverState) {
  'use strict';

  /** versionNo · type은 선택. type은 work · review · approval · verify */
  function getHistory(workId, versionNo, type) {
    const params = new URLSearchParams();
    if (versionNo) params.set('versionNo', versionNo);
    if (type) params.set('type', type);
    return api.request('GET', `/api/works/${workId}/history` + (params.size ? '?' + params : ''));
  }
  const getLatestStatus = workId => api.request('GET', `/api/works/${workId}/status`);
  /** → { valid, eventCount, brokenEventId } */
  const isChainValid = workId => api.request('GET', `/api/works/${workId}/history/chain`);
  /** 결과물 PDF(Blob). C의 이력 화면이 쓴다. 파일 이름까지 필요하면 HaveWorkApi.getVersionFile */
  const getVersionFile = versionId => api.request('GET', `/api/versions/${versionId}/file`, { responseType: 'blob' });

  // ── 서버 상태: 이력 슬라이스 ──
  /** 서버의 이력 한 건(9.1) → 1.1.0의 event */
  const getEventView = event => ({ id: String(event.eventId), eventId: event.eventId, n: event.versionNo ?? null, action: event.action,
    actor: event.actor?.name || '', at: event.occurredAt, note: event.reason || '', eventHash: event.eventHash || '' });

  async function loadHistory(state) {
    await Promise.all(state.works.map(async work => {
      work.events = (await getHistory(work.workId)).map(getEventView).reverse();   // 서버는 시간 역순
      for (const version of work.versions) {
        // 취소 사유는 REVIEW_REQUEST에 열이 없어 이력에만 있다(docs/api.md 5.4)
        const canceled = version.canceledRequests.at(-1);
        if (canceled && !canceled.cancelReason) canceled.cancelReason = work.events.findLast(e => e.action === 'CANCEL_REQUEST' && e.n === version.n)?.note || '';
      }
    }));
  }
  serverState?.addLoader('history', 50, loadHistory);

  return { getHistory, getLatestStatus, isChainValid, getVersionFile, getEventView, loadHistory };
});
