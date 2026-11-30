/* HAVE API 모듈 — 07 이력 조회 (IHistoryQuery, docs/api.md 9절). 담당: D
   원시 호출만 들어 있다(함수 모양은 C의 화면 screens/c-remote.js가 쓰는 그대로). 이력 슬라이스의 로더는 아직 없어 work.events는 빈 배열이다.
   1.1.0 이력 탭을 쓰게 되면 HaveServerState.addLoader('history', 50, …)로 work.events를 1.1.0 모양
   ({ id, n, action, actor, at, note, prevHash, eventHash }, 시간 순)으로 채운다. */
(function (root, createHistoryApi) {
  if (typeof module === 'object' && module.exports) module.exports = createHistoryApi;
  else root.HaveHistoryApi = createHistoryApi(root.HaveApi, root.HaveServerState);
})(globalThis, function createHistoryApi(api) {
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

  return { getHistory, getLatestStatus, isChainValid, getVersionFile };
});
