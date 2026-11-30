/* UC07 — 증명서 API */
'use strict';
globalThis.HaveCertificateApi = {
  getCertificate: certId => HaveApi.request('GET', '/api/certificates/' + certId),
  retryIssue: certId => HaveApi.request('POST', '/api/certificates/' + certId + '/retry-issue'),
  createShareLink: (certId, expiresAt) =>
    HaveApi.request('POST', '/api/certificates/' + certId + '/share-links', { body: { expiresAt } }),
  disableShareLink: linkId => HaveApi.request('POST', '/api/share-links/' + linkId + '/disable')
};
