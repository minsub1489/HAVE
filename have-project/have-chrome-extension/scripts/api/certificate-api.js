/* HAVE API 모듈 — 05 Certificate · 06 Verification (ICertificateAPI · IVerificationAPI, docs/api.md 7 · 8절). 담당: C
   원시 호출: 주소마다 함수 하나, 이름은 서버 오퍼레이션과 같다. 응답은 서버 JSON 그대로다.
   서버 상태: 증명서 슬라이스(증명서와 공유 링크)의 로더를 등록한다. */
(function (root, createCertificateApi) {
  if (typeof module === 'object' && module.exports) module.exports = createCertificateApi;
  else root.HaveCertificateApi = createCertificateApi(root.HaveApi, root.HaveServerState);
})(globalThis, function createCertificateApi(api, serverState) {
  'use strict';

  // ── 원시 호출 ──
  const getCertificate = certificateId => api.request('GET', `/api/certificates/${certificateId}`);
  /** 승인 ID로 찾는다(7.1의 추가 조회). 없으면 404 */
  const getCertificateByApproval = approvalId => api.request('GET', '/api/certificates' + api.getQuery({ approvalId }));
  /** UC07 발급 재시도 */
  const retryIssue = certificateId => api.request('POST', `/api/certificates/${certificateId}/retry-issue`);
  /** expiresAt: ISO 시각, 만료 없음은 null. 응답의 token · url은 이때 한 번만 온다(함수 모양은 C의 화면이 쓰는 그대로) */
  const createShareLink = (certificateId, expiresAt) => api.request('POST', `/api/certificates/${certificateId}/share-links`, { body: { expiresAt } });
  /** UC07 공유 링크 중지 */
  const disableShareLink = linkId => api.request('POST', `/api/share-links/${linkId}/disable`);
  /** 로그인 없이 부른다. body: { token, fileHash } */
  const verify = body => api.request('POST', '/api/public/verifications', { body });

  // ── 서버 상태: 증명서 슬라이스 ──
  /** 서버의 Certificate(docs/api.md 2.6) → 1.1.0의 certificate */
  function getCertificateView(certificate) {
    return { id: String(certificate.certificateId), certificateId: certificate.certificateId, serial: certificate.serial || '',
      signingState: certificate.signingState, payloadHash: certificate.payloadHash || '', issuedAt: certificate.issuedAt || null,
      keyId: certificate.keyId || '', attempts: (certificate.retryCount || 0) + 1, lastError: certificate.lastError || '',
      payload: { certificateId: certificate.certificateId, workId: certificate.workId, title: certificate.title, versionId: certificate.versionId,
        n: certificate.versionNo, fileName: certificate.fileName, fileHash: certificate.fileHash, approver: certificate.approver?.name || '',
        approvedAt: certificate.approvedAt, reviewer: certificate.reviewer?.name || '', serial: certificate.serial || '', keyId: certificate.keyId || '' },
      links: (certificate.shareLinks || []).map(link => ({ id: String(link.linkId), linkId: link.linkId, state: link.state,
        createdAt: link.createdAt || null, expiresAt: link.expiresAt || null, disabledAt: link.disabledAt || null })) };
  }

  async function loadCertificates(state) {
    await serverState.forEachVersion(state, async version => {
      if (!version.approval) return;
      const certificate = await serverState.getOrNull(getCertificateByApproval(version.approval.approvalId));
      if (certificate) version.certificate = getCertificateView(certificate);
    });
  }
  serverState?.addLoader('certificate', 40, loadCertificates);

  return { getCertificate, getCertificateByApproval, retryIssue, createShareLink, disableShareLink, verify, getCertificateView, loadCertificates };
});
