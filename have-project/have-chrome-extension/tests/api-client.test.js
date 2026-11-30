const test = require('node:test');
const assert = require('node:assert/strict');
const { File } = require('node:buffer');
const createApiClient = require('../scripts/api/api-client.js');

const signedIn = { token: 'signed.token', userId: 3 };
const unauthorized = () => Response.json({ code: 'UNAUTHENTICATED', message: '로그인이 필요해요.', fields: {} }, { status: 401 });

function createStorage() {
  const values = new Map();
  return {
    async get(key) { return { [key]: values.get(key) }; },
    async set(entries) { for (const [key, value] of Object.entries(entries)) values.set(key, structuredClone(value)); },
    async remove(key) { values.delete(key); }
  };
}

function createLocks() {
  let previous = Promise.resolve();
  return {
    request(_name, callback) {
      const next = previous.then(callback);
      previous = next.catch(() => {});
      return next;
    }
  };
}

function getClient(fetch, { storage = createStorage(), locks = createLocks(), worker = false } = {}) {
  const redirects = [];
  const location = {
    hash: '#works',
    replace(next) { this.hash = next; redirects.push(next); }
  };
  const { HaveApi, HaveApiError } = createApiClient({
    fetch,
    chrome: { storage: { session: storage } },
    navigator: { locks },
    document: worker ? undefined : {},
    location
  });
  return { api: HaveApi, HaveApiError, redirects };
}

function getDeferred() {
  let resolve;
  const promise = new Promise(done => { resolve = done; });
  return { promise, resolve };
}

test('측면 패널과 워커가 세션을 공유하고 로그인 직후의 미확인 사용자 ID를 허용한다', async () => {
  const storage = createStorage();
  const locks = createLocks();
  const page = getClient(undefined, { storage, locks });
  const worker = getClient(undefined, { storage, locks, worker: true });

  assert.equal(await page.api.getSession(), null);
  await page.api.setSession({ token: signedIn.token });
  assert.deepEqual(await worker.api.getSession(), { token: signedIn.token, userId: null });
  await page.api.setSession({ ...signedIn, password: 'unstored' });
  assert.deepEqual(await worker.api.getSession(), signedIn);
  await assert.rejects(page.api.setSession({ token: 'bad\r\ntoken', userId: 3 }), { code: 'INVALID_SESSION' });
  assert.deepEqual(await worker.api.getSession(), signedIn);
  await worker.api.clearSession();
  assert.equal(await page.api.getSession(), null);
});

test('JSON 요청에 Bearer 헤더를 붙이고 응답과 204를 계약대로 반환한다', async () => {
  const requests = [];
  const { api } = getClient(async (url, options) => {
    requests.push({ url, ...options });
    return requests.length === 1 ? Response.json({ workId: 12 }, { status: 201 }) : new Response(null, { status: 204 });
  });
  await api.setSession(signedIn);

  assert.deepEqual(await api.request('post', '/api/works?sample=1', { body: { title: '검토 자료' } }), { workId: 12 });
  assert.equal(requests[0].url, 'http://localhost:8080/api/works?sample=1');
  assert.equal(requests[0].method, 'POST');
  assert.equal(requests[0].headers.get('Authorization'), 'Bearer signed.token');
  assert.equal(requests[0].headers.get('Content-Type'), 'application/json');
  assert.deepEqual(JSON.parse(requests[0].body), { title: '검토 자료' });
  assert.equal(requests[0].redirect, 'error');
  assert.equal(requests[0].credentials, 'omit');
  assert.equal(await api.request('POST', '/api/auth/logout'), null);
  assert.equal(requests[1].headers.get('Content-Type'), null);
});

test('multipart에 파일·바이너리·application/json 파트를 구분하고 경계는 Fetch에 맡긴다', async () => {
  const pdf = new File(['%PDF-1.7\n'], '테스트.pdf', { type: 'application/pdf' });
  const { api } = getClient(async (url, options) => {
    assert.equal(options.headers.get('Content-Type'), null);
    const request = new Request(url, options);
    assert.match(request.headers.get('Content-Type'), /^multipart\/form-data; boundary=.+/);
    const form = await request.formData();
    assert.equal(form.get('file').name, '테스트.pdf');
    assert.equal(form.get('file').type, 'application/pdf');
    assert.equal(await form.get('file').text(), '%PDF-1.7\n');
    assert.equal(form.get('evidence').type, 'application/octet-stream');
    assert.deepEqual([...new Uint8Array(await form.get('evidence').arrayBuffer())], [1, 0, 2]);
    assert.equal(form.get('data').type, 'application/json');
    assert.deepEqual(JSON.parse(await form.get('data').text()), { changeReason: '새 버전' });
    assert.equal(form.has('optional'), false);
    return Response.json({ versionId: 21 }, { status: 201 });
  });
  await api.setSession(signedIn);

  assert.deepEqual(await api.request('POST', '/api/works/12/versions', { form: {
    file: pdf,
    evidence: new Blob([new Uint8Array([1, 0, 2])], { type: 'application/octet-stream' }),
    data: { changeReason: '새 버전' },
    optional: null
  } }), { versionId: 21 });
});

test('서버의 필드 오류와 권한 오류를 전달하고 세션을 유지한다', async () => {
  const { api, HaveApiError, redirects } = getClient(async (_url, options) => options.method === 'POST'
    ? Response.json({ code: 'VALIDATION_ERROR', message: '입력을 확인해 주세요.', fields: { title: '작업명을 입력해 주세요.' } }, { status: 400 })
    : Response.json({ code: 'FORBIDDEN', message: '권한이 없어요.', fields: {} }, { status: 403 }));
  await api.setSession(signedIn);

  await assert.rejects(api.request('POST', '/api/works', { body: {} }), error => {
    assert.ok(error instanceof HaveApiError);
    assert.equal(error.status, 400);
    assert.equal(error.code, 'VALIDATION_ERROR');
    assert.equal(error.message, '입력을 확인해 주세요.');
    assert.deepEqual(error.fields, { title: '작업명을 입력해 주세요.' });
    return true;
  });
  await assert.rejects(api.request('GET', '/api/works/123'), { status: 403, code: 'FORBIDDEN' });
  assert.deepEqual(await api.getSession(), signedIn);
  assert.deepEqual(redirects, []);
});

test('보호 API의 401은 일치하는 세션을 지우고 페이지를 로그인 경로로 보낸다', async () => {
  const page = getClient(async () => unauthorized());
  await page.api.setSession(signedIn);
  await assert.rejects(page.api.request('GET', '/api/auth/me'), { status: 401, code: 'UNAUTHENTICATED' });
  assert.equal(await page.api.getSession(), null);
  assert.deepEqual(page.redirects, ['#login']);

  const worker = getClient(async () => unauthorized(), { worker: true });
  await worker.api.setSession(signedIn);
  await assert.rejects(worker.api.request('GET', '/api/notifications'), { status: 401 });
  assert.equal(await worker.api.getSession(), null);
  assert.deepEqual(worker.redirects, []);
});

test('뒤늦은 401은 다른 세션을 지우거나 로그인으로 이동시키지 않는다', async () => {
  const sent = getDeferred();
  const result = getDeferred();
  const { api, redirects } = getClient(async () => { sent.resolve(); return result.promise; });
  await api.setSession(signedIn);
  const failure = assert.rejects(api.request('GET', '/api/auth/me'), { status: 401 });
  await sent.promise;
  await api.setSession({ token: 'new.token', userId: 4 });
  result.resolve(unauthorized());
  await failure;

  assert.deepEqual(await api.getSession(), { token: 'new.token', userId: 4 });
  assert.deepEqual(redirects, []);
});

test('세션 제거와 새 로그인 저장이 겹쳐도 두 컨텍스트의 변경을 순서대로 반영한다', async () => {
  const storage = createStorage();
  const locks = createLocks();
  const removing = getDeferred();
  const resumeRemove = getDeferred();
  const remove = storage.remove;
  storage.remove = async key => {
    removing.resolve();
    await resumeRemove.promise;
    return remove(key);
  };
  const worker = getClient(async () => unauthorized(), { storage, locks, worker: true });
  const page = getClient(undefined, { storage, locks });
  await page.api.setSession(signedIn);

  const failure = assert.rejects(worker.api.request('GET', '/api/notifications'), { status: 401 });
  await removing.promise;
  const login = page.api.setSession({ token: 'new.token', userId: 4 });
  resumeRemove.resolve();
  await Promise.all([failure, login]);
  assert.deepEqual(await page.api.getSession(), { token: 'new.token', userId: 4 });
});

test('공개 API에 세션 토큰을 보내지 않고 로그인 실패 메시지를 유지한다', async () => {
  const { api, redirects } = getClient(async (url, options) => {
    assert.equal(options.headers.get('Authorization'), null);
    if (url.endsWith('/api/health')) return Response.json({ status: 'UP' });
    if (url.endsWith('/api/public/verifications')) return Response.json({ effect: 'VALID' });
    return Response.json({ code: 'UNAUTHENTICATED', message: '이메일 또는 비밀번호가 맞지 않아요.' }, { status: 401 });
  });
  await api.setSession(signedIn);

  assert.deepEqual(await api.request('GET', '/api/health'), { status: 'UP' });
  assert.deepEqual(await api.request('POST', '/api/public/verifications', { body: { token: 'share-token' } }), { effect: 'VALID' });
  await assert.rejects(api.request('POST', '/api/auth/login', { body: { email: 'author@example.test', password: 'wrong' } }), {
    status: 401, message: '이메일 또는 비밀번호가 맞지 않아요.'
  });
  assert.deepEqual(await api.getSession(), signedIn);
  assert.deepEqual(redirects, []);
});

test('네트워크 오류와 잘못된 응답을 구분하고 오류 페이지 원문은 돌려주지 않는다', async () => {
  const actions = [
    () => { throw new TypeError('connection refused'); },
    () => new Response('<html>proxy error</html>', { status: 502 }),
    () => new Response('{', { status: 200 })
  ];
  const { api } = getClient(async () => actions.shift()());
  await api.setSession(signedIn);

  await assert.rejects(api.request('GET', '/api/works'), { status: 0, code: 'NETWORK_ERROR' });
  await assert.rejects(api.request('GET', '/api/works'), { status: 502, code: 'HTTP_ERROR', message: '서버에서 요청을 처리하지 못했어요.' });
  await assert.rejects(api.request('GET', '/api/works'), { status: 200, code: 'INVALID_RESPONSE' });
  assert.deepEqual(await api.getSession(), signedIn);
});

test('서버 밖 주소와 모호한 본문은 네트워크에 보내지 않는다', async () => {
  const { api } = getClient(async () => { throw new Error('unexpected fetch'); });
  await api.setSession(signedIn);
  for (const path of ['https://example.test/api/me', '//example.test/api/me', '/api/%2e%2e/elsewhere', '/api/works#token']) {
    await assert.rejects(api.request('GET', path), { code: 'INVALID_REQUEST' });
  }
  await assert.rejects(api.request('POST', '/api/works', { body: {}, form: {} }), { code: 'INVALID_REQUEST' });
  await assert.rejects(api.request('POST', '/api/works', { form: { file: 'name.pdf' } }), { code: 'INVALID_REQUEST' });
  const circular = {};
  circular.self = circular;
  await assert.rejects(api.request('POST', '/api/works', { body: circular }), { code: 'INVALID_REQUEST' });
});
