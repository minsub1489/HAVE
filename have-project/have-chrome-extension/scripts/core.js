/* HAVE 공통 도구 — 파일 해시, 날짜, 입력 길이, Base64.
   1123: 옛 HumanProof 시연 코드(domain.js)에서 실제로 쓰던 부분만 남기고 이름을 HaveCore로 바꿨다.
   묶음 10(1130): 로컬 규칙만 쓰던 것(정규화 JSON · ID 만들기)을 지웠다. */
(function (root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.HaveCore = api;
})(globalThis, function () {
  'use strict';
  const MAX_PDF_BYTES = 20 * 1024 * 1024;

  /** 바이트의 SHA-256 (16진수 64자) */
  async function getSha256(bytes) {
    const buffer = await crypto.subtle.digest('SHA-256', bytes);
    return Array.from(new Uint8Array(buffer), byte => byte.toString(16).padStart(2, '0')).join('');
  }

  function getDateAfter(days, from = new Date()) {
    const date = new Date(from.getTime() + days * 86400000);
    return date.toISOString().slice(0, 10);
  }

  const isText = (value, max, required = true) => typeof value === 'string' && value.length <= max && (!required || value.trim().length > 0);

  function getBase64(bytes) {
    let result = '';
    for (let i = 0; i < bytes.length; i += 8192) result += String.fromCharCode(...bytes.subarray(i, i + 8192));
    return btoa(result);
  }

  return { MAX_PDF_BYTES, getSha256, getDateAfter, isText, getBase64 };
});
