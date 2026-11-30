const test = require('node:test');
const assert = require('node:assert/strict');
const createApiClient = require('../scripts/api/api-client.js');
const createAuthApi = require('../scripts/api/auth-api.js');

const credentials = { email: 'author@have.test', password: 'test-password' };
const user = { userId: 1, name: '김하늘', email: credentials.email };
const session = { token: 'have.valid.token', userId: user.userId };
const replacement = { token: 'have.new.token', userId: 2 };
const loginResponse = () => Response.json({ token: session.token, expiresAt: '2026-11-30T17:00:00Z' });
const unauthorized = message => Response.json({ code: 'UNAUTHENTICATED', message }, { status: 401 });

function getFixture(fetch) {
  const storage = {};
  const redirects = [];
  let lastLock = Promise.resolve();
  const { HaveApi: api, HaveApiError } = createApiClient({
    fetch,
    chrome: { storage: { session: {
      async get(key) { return { [key]: structuredClone(storage[key]) }; },
      async set(entries) { Object.assign(storage, structuredClone(entries)); },
      async remove(key) { delete storage[key]; }
    } } },
    navigator: { locks: {
      request(_key, operation) {
        const nextLock = lastLock.then(operation);
        lastLock = nextLock.catch(() => {});
        return nextLock;
      }
    } },
    document: {},
    location: { hash: '#works', replace(hash) { this.hash = hash; redirects.push(hash); } }
  });
  return { api, auth: createAuthApi(api, HaveApiError), redirects, storage };
}

test('로그인 이후 토큰으로 me를 부르고 확인된 사용자 ID만 세션에 보관한다', async () => {
  const requests = [];
  let provisional;
  const { api, auth, storage } = getFixture(async (url, options) => {
    requests.push([options.method, new URL(url).pathname, options.headers.get('Authorization'), options.body]);
    if (options.method === 'POST') return loginResponse();
    provisional = await api.getSession();
    return Response.json(user);
  });

  assert.deepEqual(await auth.login(credentials), user);
  assert.deepEqual(requests, [
    ['POST', '/api/auth/login', null, JSON.stringify(credentials)],
    ['GET', '/api/auth/me', `Bearer ${session.token}`, undefined]
  ]);
  assert.deepEqual(provisional, { token: session.token, userId: null });
  assert.deepEqual(storage, { 'have.session': session });
});

test('자격 증명이 거절되면 me를 호출하거나 보관된 세션을 바꾸지 않는다', async () => {
  let calls = 0;
  const { api, auth, redirects } = getFixture(async () => {
    calls++;
    return unauthorized('이메일 또는 비밀번호가 맞지 않아요.');
  });
  await api.setSession(replacement);
  await assert.rejects(auth.login(credentials), { status: 401, message: '이메일 또는 비밀번호가 맞지 않아요.' });
  assert.equal(calls, 1);
  assert.deepEqual(await api.getSession(), replacement);
  assert.deepEqual(redirects, []);
});

test('토큰 없는 로그인 응답은 세션을 만들지 않는다', async () => {
  const { api, auth } = getFixture(async () => Response.json({}));
  await assert.rejects(auth.login(credentials), { code: 'INVALID_RESPONSE' });
  assert.equal(await api.getSession(), null);
});

test('로그인 직후 me가 401이면 미확인 토큰을 지우고 로그인 경로로 이동한다', async () => {
  const { api, auth, redirects } = getFixture(async (_url, options) => options.method === 'POST'
    ? loginResponse() : unauthorized('로그인이 필요해요.'));
  await assert.rejects(auth.login(credentials), { status: 401 });
  assert.equal(await api.getSession(), null);
  assert.deepEqual(redirects, ['#login']);
});

test('로그인 직후 me 응답 형식이 잘못되거나 연결이 끊기면 미확인 토큰을 지운다', async () => {
  const { api, auth } = getFixture(async (_url, options) => options.method === 'POST'
    ? loginResponse() : Response.json({ ...user, userId: '1' }));
  await assert.rejects(auth.login(credentials), { code: 'INVALID_RESPONSE' });
  assert.equal(await api.getSession(), null);

  const offline = getFixture(async (_url, options) => {
    if (options.method === 'POST') return loginResponse();
    throw new Error('offline');
  });
  await assert.rejects(offline.auth.login(credentials), { code: 'NETWORK_ERROR' });
  assert.equal(await offline.api.getSession(), null);
});

test('확장을 다시 열면 저장된 토큰으로 me를 확인하고 연결 실패 시 재시도할 수 있다', async () => {
  let online = false;
  let calls = 0;
  const { api, auth, redirects } = getFixture(async (url, options) => {
    calls++;
    assert.equal(new URL(url).pathname, '/api/auth/me');
    assert.equal(options.headers.get('Authorization'), `Bearer ${session.token}`);
    if (!online) throw new Error('offline');
    return Response.json(user);
  });
  assert.equal(await auth.getCurrentUser(), null);
  assert.equal(calls, 0);
  await api.setSession(session);
  await assert.rejects(auth.getCurrentUser(), { code: 'NETWORK_ERROR' });
  assert.deepEqual(await api.getSession(), session);
  online = true;
  assert.deepEqual(await auth.getCurrentUser(), user);
  assert.equal(calls, 2);
  assert.deepEqual(redirects, []);
});

test('다른 화면의 로그인 이후 도착한 me 성공 응답은 새 세션을 덮어쓸 수 없다', async () => {
  const { api, auth } = getFixture(async (_url, options) => {
    if (options.method === 'POST') return loginResponse();
    await api.setSession(replacement);
    return Response.json(user);
  });
  await assert.rejects(auth.login(credentials), { code: 'SESSION_CHANGED' });
  assert.deepEqual(await api.getSession(), replacement);
});

test('다른 화면의 로그인 이후 도착한 로그인 응답은 새 세션을 덮어쓸 수 없다', async () => {
  const { api, auth } = getFixture(async (_url, options) => {
    assert.equal(options.method, 'POST');
    await api.setSession(replacement);
    return loginResponse();
  });
  await assert.rejects(auth.login(credentials), { code: 'SESSION_CHANGED' });
  assert.deepEqual(await api.getSession(), replacement);
});

test('로그아웃은 그 세션의 토큰으로 요청하고 서버에 연결하지 못해도 로컬 토큰을 지운다', async () => {
  const { api, auth } = getFixture(async (url, options) => {
    assert.equal(new URL(url).pathname, '/api/auth/logout');
    assert.equal(options.method, 'POST');
    assert.equal(options.headers.get('Authorization'), `Bearer ${session.token}`);
    throw new Error('offline');
  });
  await api.setSession(session);
  await assert.rejects(auth.logout(), { code: 'NETWORK_ERROR' });
  assert.equal(await api.getSession(), null);
});
