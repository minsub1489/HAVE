/* UC06 · UC10 — 최종 승인 API */
'use strict';
globalThis.HaveApprovalApi = {
  getWorks: (approverOnly = false) => HaveApi.request('GET', '/api/works' + (approverOnly ? '?role=APPROVER' : '')),
  getWork: workId => HaveApi.request('GET', '/api/works/' + workId),
  getApprovalCase: versionId => HaveApi.request('GET', '/api/versions/' + versionId + '/approval-case'),
  approve: (caseId, expectedRevision, idempotencyKey) =>
    HaveApi.request('POST', '/api/approval-cases/' + caseId + '/approve', { body: { expectedRevision }, idempotencyKey }),
  reject: (caseId, expectedRevision, reason, idempotencyKey) =>
    HaveApi.request('POST', '/api/approval-cases/' + caseId + '/reject', { body: { expectedRevision, reason }, idempotencyKey }),
  revoke: (approvalId, reason, idempotencyKey) =>
    HaveApi.request('POST', '/api/approvals/' + approvalId + '/revoke', { body: { reason }, idempotencyKey })
};
