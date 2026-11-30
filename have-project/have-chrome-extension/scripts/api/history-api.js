/* UC09 — 작업 이력 API */
'use strict';
globalThis.HaveHistoryApi = {
  getHistory(workId, versionNo, type) {
    const params = new URLSearchParams();
    if (versionNo) params.set('versionNo', versionNo);
    if (type) params.set('type', type);
    return HaveApi.request('GET', '/api/works/' + workId + '/history' + (params.size ? '?' + params : ''));
  },
  getLatestStatus: workId => HaveApi.request('GET', '/api/works/' + workId + '/status'),
  isChainValid: workId => HaveApi.request('GET', '/api/works/' + workId + '/history/chain'),
  getVersionFile: versionId => HaveApi.request('GET', '/api/versions/' + versionId + '/file', { responseType: 'blob' })
};
