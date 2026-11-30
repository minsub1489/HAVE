/* HAVE API 모듈 — 04 Approval (IApprovalAPI, docs/api.md 6절). 담당: C
   원시 호출: 주소마다 함수 하나, 이름은 서버 오퍼레이션과 같다. 응답은 서버 JSON 그대로다.
   서버 상태: 승인 슬라이스(승인 건과 조건 · 승인 · 철회)의 로더를 등록한다. */
(function (root, createApprovalApi) {
  if (typeof module === 'object' && module.exports) module.exports = createApprovalApi;
  else root.HaveApprovalApi = createApprovalApi(root.HaveApi, root.HaveServerState);
})(globalThis, function createApprovalApi(api, serverState) {
  'use strict';

  /** 멱등 키 헤더. 대화 상자를 열 때 crypto.randomUUID()로 만들고, 같은 요청을 다시 보낼 때 같은 키를 쓴다 */
  const getKeyHeader = key => ({ 'Idempotency-Key': key });

  // ── 원시 호출 ──
  const getApprovalCase = versionId => api.request('GET', `/api/versions/${versionId}/approval-case`);
  /** body: { expectedRevision } */
  const approve = (caseId, body, key) => api.request('POST', `/api/approval-cases/${caseId}/approve`, { body, headers: getKeyHeader(key) });
  /** 2단계(C14). body: { expectedRevision, reason } */
  const reject = (caseId, body, key) => api.request('POST', `/api/approval-cases/${caseId}/reject`, { body, headers: getKeyHeader(key) });
  /** 2단계(C15). body: { reason } */
  const revoke = (approvalId, body, key) => api.request('POST', `/api/approvals/${approvalId}/revoke`, { body, headers: getKeyHeader(key) });

  // ── 서버 상태: 승인 슬라이스 ──
  const DECIDED = ['APPROVAL_PENDING', 'APPROVED', 'REVISION_REQUIRED'];

  /** 서버의 ApprovalCase(docs/api.md 2.5) → 1.1.0의 approvalCase · approval · revocation */
  function setApprovalView(version, approvalCase) {
    const approval = approvalCase.approval || null;
    const approverName = approval?.approver?.name || version.request?.approver || '';
    version.approvalCase = { id: String(approvalCase.caseId), caseId: approvalCase.caseId, state: approvalCase.state, decidedAt: approvalCase.decidedAt || null,
      rejectionReason: approvalCase.rejectionReason || null, actor: approverName, revision: approvalCase.revision,
      conditions: approvalCase.conditions || [], certificateId: approvalCase.certificateId ?? null };
    version.approval = approval ? { id: String(approval.approvalId), approvalId: approval.approvalId, approver: approverName,
      approverId: approval.approver?.userId ?? null, approvedAt: approval.approvedAt, effect: approval.effect } : null;
    const revocation = approval?.revocation || null;
    version.revocation = revocation ? { ...revocation, id: String(revocation.revocationId ?? ''), actor: approverName,
      reason: revocation.reason || '', revokedAt: revocation.revokedAt || null } : null;
  }

  /** 검토를 통과한 적이 있는 버전의 승인 건을 불러온다. 통과한 적이 없으면 서버가 404를 준다 */
  async function loadApprovals(state) {
    await serverState.forEachVersion(state, async version => {
      if (!DECIDED.includes(version.status)) return;
      const approvalCase = await serverState.getOrNull(getApprovalCase(version.versionId));
      if (approvalCase) setApprovalView(version, approvalCase);
    });
  }
  serverState?.addLoader('approval', 30, loadApprovals);

  return { getApprovalCase, approve, reject, revoke, setApprovalView, loadApprovals };
});
