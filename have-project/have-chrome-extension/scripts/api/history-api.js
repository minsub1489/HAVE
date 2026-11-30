/* HAVE API 모듈 — 07 이력 조회 (IHistoryQuery, docs/api.md 9절). 담당: D
   원시 호출만 들어 있다. 서버의 이력 조회(C17)는 2단계에 만들어지므로 기반 커밋에는 이력 슬라이스의 로더가 없고 work.events는 빈 배열이다.
   C18에서 로더를 더한다: HaveServerState.addLoader('history', 50, …)로 work.events를 1.1.0 모양
   ({ id, n, action, actor, at, note, prevHash, eventHash }, 시간 순)으로 채운다. */
(function (root, createHistoryApi) {
  if (typeof module === 'object' && module.exports) module.exports = createHistoryApi;
  else root.HaveHistoryApi = createHistoryApi(root.HaveApi, root.HaveServerState);
})(globalThis, function createHistoryApi(api) {
  'use strict';

  /** query: { versionNo, type } (모두 선택). type은 work · review · approval · verify */
  const getHistory = (workId, query = {}) => api.request('GET', `/api/works/${workId}/history` + api.getQuery(query));
  const getLatestStatus = workId => api.request('GET', `/api/works/${workId}/status`);
  /** → { valid, eventCount, brokenEventId } */
  const isChainValid = workId => api.request('GET', `/api/works/${workId}/history/chain`);

  return { getHistory, getLatestStatus, isChainValid };
});
