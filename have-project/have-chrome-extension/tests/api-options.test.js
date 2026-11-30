// 2단계 기반 — HaveApi.request의 추가 옵션(headers · binary). 실행: node --test tests/api-options.test.js
const test = require('node:test');
const assert = require('node:assert/strict');
const createApiClient = require('../scripts/api/api-client.js');

function getClient(fetch) {
  const values = new Map([['have.session', { token: 'signed.token', userId: 4 }]]);
  const storage = {
    async get(key) { return { [key]: values.get(key) }; },
    async set(entries) { for (const [key, value] of Object.entries(entries)) values.set(key, value); },
    async remove(key) { values.delete(key); }
  };
  return createApiClient({ fetch, chrome: { storage: { session: storage } }, navigator: {}, document: {}, location: { hash: '#works', replace() {} } });
}

test('Idempotency-Key 헤더를 인증 헤더와 함께 보낸다', async () => {
  let sent;
  const { HaveApi } = getClient(async (url, init) => { sent = init; return Response.json({ caseId: 1 }); });
  const key = '7b1f6c1e-0c1d-4a3e-9d55-1f2e3a4b5c6d';

  await HaveApi.request('POST', '/api/approval-cases/1/approve', { body: { expectedRevision: 5 }, headers: { 'Idempotency-Key': key } });

  assert.equal(sent.headers.get('Idempotency-Key'), key);
  assert.equal(sent.headers.get('Authorization'), 'Bearer signed.token');
  assert.equal(sent.headers.get('Content-Type'), 'application/json');
});

test('허용하지 않은 헤더와 형식이 틀린 값은 보내지 않고 거절한다', async () => {
  let called = false;
  const { HaveApi, HaveApiError } = getClient(async () => { called = true; return Response.json({}); });

  for (const headers of [{ Authorization: 'Bearer x' }, { 'Idempotency-Key': 'a b' }, { 'Idempotency-Key': 7 }, 'x', []]) {
    await assert.rejects(HaveApi.request('POST', '/api/approvals/1/revoke', { body: {}, headers }),
      error => error instanceof HaveApiError && error.code === 'INVALID_REQUEST');
  }
  assert.equal(called, false);
});

test('binary 옵션은 파일 내용과 UTF-8 파일 이름을 돌려준다', async () => {
  const bytes = new TextEncoder().encode('%PDF-1.7 보고서');
  const { HaveApi } = getClient(async () => new Response(bytes, { status: 200, headers: {
    'Content-Type': 'application/pdf',
    'Content-Disposition': "attachment; filename*=UTF-8''HAVE%20%EC%84%A4%EA%B3%84%20%EB%B3%B4%EA%B3%A0%EC%84%9C.pdf"
  } }));

  const file = await HaveApi.request('GET', '/api/versions/21/file', { binary: true });

  assert.equal(file.fileName, 'HAVE 설계 보고서.pdf');
  assert.deepEqual(new Uint8Array(await file.blob.arrayBuffer()), bytes);
});

test('binary 요청이 실패하면 서버의 오류 문장을 던진다', async () => {
  const { HaveApi, HaveApiError } = getClient(async () => Response.json(
    { code: 'FORBIDDEN', message: '이 작업의 구성원만 파일을 열 수 있어요.', fields: null }, { status: 403 }));

  await assert.rejects(HaveApi.request('GET', '/api/versions/21/file', { binary: true }),
    error => error instanceof HaveApiError && error.status === 403 && error.message === '이 작업의 구성원만 파일을 열 수 있어요.');
});

test('같은 이름의 파일 여러 개는 파트를 나눠 보내고 null은 뺀다 (재제출의 evidenceFiles)', async () => {
  let sent;
  const { HaveApi } = getClient(async (url, init) => { sent = init; return Response.json({}); });
  await HaveApi.request('POST', '/api/works/1/resubmissions', { form: { file: new File(['%PDF-'], 'a.pdf'), data: { responses: [] },
    evidenceFiles: [new File(['1'], 'a.csv'), new File(['2'], 'b.csv')] } });
  assert.deepEqual(sent.body.getAll('evidenceFiles').map(f => f.name), ['a.csv', 'b.csv']);
  assert.equal(await sent.body.get('data').text(), '{"responses":[]}');
  await HaveApi.request('POST', '/api/works/1/resubmissions', { form: { file: new File(['%PDF-'], 'a.pdf'), data: {}, evidenceFiles: null } });
  assert.equal(sent.body.has('evidenceFiles'), false);
});
