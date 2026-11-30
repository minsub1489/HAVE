/* HAVE API 모듈 — 02 Work (IWorkAPI, docs/api.md 4절). 담당: A
   원시 호출: 주소마다 함수 하나, 이름은 서버 오퍼레이션과 같다. 응답은 서버 JSON 그대로다.
   서버 상태: 작업 · 버전 슬라이스의 로더를 HaveServerState에 등록한다(1.1.0의 work · version 모양으로 바꾼다). */
(function (root, createWorkApi) {
  if (typeof module === 'object' && module.exports) module.exports = createWorkApi;
  else root.HaveWorkApi = createWorkApi(root.HaveApi, root.HaveServerState);
})(globalThis, function createWorkApi(api, serverState) {
  'use strict';

  // ── 원시 호출 ──
  const createWork = body => api.request('POST', '/api/works', { body });
  /** query: { role, status, keyword } (모두 선택) */
  const getWorks = (query = {}) => api.request('GET', '/api/works' + api.getQuery(query));
  const getWork = workId => api.request('GET', `/api/works/${workId}`);
  /** file: File · Blob, data: { fileHash, changeReason, aiDisclosure } */
  const uploadVersion = (workId, file, data = {}) => api.request('POST', `/api/works/${workId}/versions`, { form: { file, data } });
  const addContribution = (versionId, body) => api.request('POST', `/api/versions/${versionId}/contributions`, { body });
  /** data: { type, title, uri }, file는 SUPPORT_FILE일 때만 */
  const addEvidence = (versionId, data, file) => api.request('POST', `/api/versions/${versionId}/evidences`, { form: { data, file } });
  /** 2단계(A14). form: { file, data, evidenceFiles } — docs/api.md 4.7 */
  const resubmit = (workId, form) => api.request('POST', `/api/works/${workId}/resubmissions`, { form });
  /** → { blob, fileName } */
  const getVersionFile = versionId => api.request('GET', `/api/versions/${versionId}/file`, { binary: true });

  // ── 서버 상태: 작업 · 버전 슬라이스 ──
  function getDisclosureView(disclosure) {
    const tools = disclosure?.tools || [];
    const useTypes = [...new Set(tools.flatMap(tool => String(tool.usageMethod || '').split(/\s*,\s*/).filter(Boolean)))];
    return { aiUsed: !!disclosure && !disclosure.noAiUsed, tool: tools.map(tool => tool.toolName).join(', '), useTypes,
      scope: disclosure?.usageScope || '', tools };
  }

  function getRevisionView(round) {
    if (!round) return null;
    return { id: String(round.revisionId), revisionId: round.revisionId, source: round.source, state: round.state, dueDate: round.dueDate || '',
      changeNote: round.changeNote || '', response: round.response || '', responses: {}, submittedVersionId: round.submittedVersionId ?? null };
  }

  /** 서버의 Version(docs/api.md 2.2) → 1.1.0의 version. 다른 슬라이스의 자리는 비워 둔다(각 로더가 채운다) */
  function getVersionView(version) {
    return {
      id: String(version.versionId), versionId: version.versionId, workId: version.workId, n: version.versionNo, status: version.status,
      createdAt: version.createdAt, changeReason: version.changeReason || '', revision: version.revision,
      file: { name: version.fileName, size: null, hash: version.fileHash },
      disclosure: getDisclosureView(version.aiDisclosure),
      contributions: (version.contributions || []).map(c => ({ id: String(c.recordId), recordId: c.recordId, stage: c.stage, actorType: c.actorType,
        note: c.note, createdAt: c.createdAt })),
      evidence: (version.evidences || []).map(e => ({ id: String(e.evidenceId), evidenceId: e.evidenceId, type: e.type, title: e.title,
        uri: e.uri || '', fileName: '', fileHash: e.fileHash || '' })),
      revisionRound: getRevisionView(version.revisionRound),
      risk: null, riskHistory: [], request: null, canceledRequests: [], review: null,
      approvalCase: null, approval: null, certificate: null, revocation: null
    };
  }

  /** 서버의 작업 상세(docs/api.md 4.3) → 1.1.0의 work */
  function getWorkView(detail) {
    return {
      id: String(detail.workId), workId: detail.workId, title: detail.title, owner: detail.owner?.name || '', ownerId: detail.owner?.userId ?? null,
      myRoles: detail.myRoles || [], reviewer: detail.reviewer?.name || null, reviewerId: detail.reviewer?.userId ?? null,
      approver: detail.approver?.name || null, approverId: detail.approver?.userId ?? null,
      aiDisclosureDraft: detail.aiDisclosureDraft || null, demo: false,
      versions: (detail.versions || []).map(getVersionView), events: []
    };
  }

  /** 내가 구성원인 작업을 모두 불러온다. 버전이 아직 없는 작업(등록 도중에 멈춘 것)은 state.pendingWorks에 둔다 */
  async function loadWorks(state) {
    const list = await getWorks();
    const details = await Promise.all(list.map(item => getWork(item.workId)));
    for (const detail of details) {
      const work = getWorkView(detail);
      (work.versions.length ? state.works : state.pendingWorks).push(work);
    }
  }
  serverState?.addLoader('work', 10, loadWorks, true);

  return { createWork, getWorks, getWork, uploadVersion, addContribution, addEvidence, resubmit, getVersionFile,
    getWorkView, getVersionView, getDisclosureView, getRevisionView, loadWorks };
});
