'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const path = require('node:path');
const { createContext, runInContext } = require('node:vm');
const createApiClient = require('../scripts/api/api-client.js');

function openApis(fetch) {
  const storage = {
    async get(key) { return { [key]: { token: 'test.token', userId: 4 } }; }
  };
  const { HaveApi } = createApiClient({ chrome: { storage: { session: storage } }, fetch });
  const context = createContext({ HaveApi, URLSearchParams });
  for (const api of ['approval', 'certificate', 'history']) {
    runInContext(readFileSync(path.join(__dirname, '../scripts/api', api + '-api.js'), 'utf8'), context);
  }
  return context;
}

test('승인 명령은 인증과 UUID 헤더를 보내고 잘못된 키는 전송하지 않는다', async () => {
  const requests = [];
  const { HaveApprovalApi } = openApis(async (url, init) => {
    requests.push({ url, init });
    return Response.json({ state: 'APPROVED' });
  });
  const key = '0192bf6a-7a5d-719a-bf7e-bfc1a1de7ef0';
  assert.deepEqual(await HaveApprovalApi.approve(41, 5, key), { state: 'APPROVED' });
  assert.match(requests[0].url, /\/api\/approval-cases\/41\/approve$/);
  assert.equal(requests[0].init.headers.get('Authorization'), 'Bearer test.token');
  assert.equal(requests[0].init.headers.get('Idempotency-Key'), key);
  assert.deepEqual(JSON.parse(requests[0].init.body), { expectedRevision: 5 });
  await assert.rejects(HaveApprovalApi.reject(41, 5, '사유', '잘못된 키'), { code: 'INVALID_REQUEST' });
  assert.equal(requests.length, 1);
});

test('이력 필터를 검색 조건으로 보내고 PDF를 바이너리로 읽는다', async () => {
  const urls = [];
  const { HaveHistoryApi } = openApis(async url => {
    urls.push(new URL(url));
    return url.endsWith('/file') ? new Response('%PDF-1.7', { headers: { 'Content-Type': 'application/pdf' } })
      : Response.json([]);
  });
  assert.deepEqual(await HaveHistoryApi.getHistory(12, 2, 'approval'), []);
  assert.equal(urls[0].searchParams.get('versionNo'), '2');
  assert.equal(urls[0].searchParams.get('type'), 'approval');
  const blob = await HaveHistoryApi.getVersionFile(21);
  assert.equal(blob.type, 'application/pdf');
  assert.equal(await blob.text(), '%PDF-1.7');
});
