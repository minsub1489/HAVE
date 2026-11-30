// 묶음 7 — 서비스 워커(background.js): 배지를 서버 데이터로 세고, 로그인 전이면 지우고, 서버가 꺼져 있으면 그대로 둔다
// 실행: node --test tests/background.test.js
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const ROOT = path.join(__dirname, '..');

/** background.js를 크롬 흉내 안에서 실행한다. session이 있으면 로그인한 상태, answer(path)는 서버 응답 */
async function startWorker({ session, answer }) {
  const badges = [], listeners = {};
  const storage = { get: async key => (session ? { [key]: session } : {}), set: async () => {}, remove: async () => { session = null; } };
  const context = vm.createContext({
    URL, URLSearchParams, Headers, Blob, FormData, Response, console, structuredClone, crypto,
    fetch: async url => answer(new URL(url).pathname),
    chrome: { storage: { session: storage }, action: { setBadgeBackgroundColor: async () => {}, setBadgeText: async ({ text }) => { badges.push(text); } },
      runtime: { getURL: x => x, onInstalled: { addListener: f => { listeners.installed = f; } }, onStartup: { addListener: f => { listeners.startup = f; } }, onMessage: { addListener: f => { listeners.message = f; } } }, tabs: {}, windows: {} },
    importScripts: (...files) => { for (const file of files) vm.runInContext(fs.readFileSync(path.join(ROOT, file), 'utf8'), context, { filename: file }); }
  });
  context.globalThis = context; context.self = context;
  vm.runInContext(fs.readFileSync(path.join(ROOT, 'background.js'), 'utf8'), context, { filename: 'background.js' });
  listeners.startup();
  for (let i = 0; i < 20; i++) await new Promise(resolve => setImmediate(resolve));
  return { badges, listeners };
}

const ANSWERS = {
  '/api/auth/me': { userId: 2, name: '김지은', email: 'jieun@have.test' },
  '/api/users': [],
  '/api/works': [{ workId: 7 }],
  '/api/works/7': { workId: 7, title: '보고서', owner: { userId: 1, name: '김하늘' }, myRoles: ['REVIEWER'], reviewer: { userId: 2, name: '김지은' }, approver: null,
    versions: [{ versionId: 21, workId: 7, versionNo: 1, status: 'REVIEW_PENDING', fileName: 'a.pdf', fileHash: 'a', createdAt: '', revision: 2, contributions: [], evidences: [], revisionRound: null }] },
  '/api/versions/21/review-request': { requestId: 31, state: 'REQUESTED', reviewer: { userId: 2, name: '김지은' }, risk: null, review: null },
  '/api/review-requests/31/challenges': []
};

test('로그인했으면 할 일 수를 배지에 적는다', async () => {
  const { badges } = await startWorker({ session: { token: 'signed.token', userId: 2 }, answer: pathname => Response.json(ANSWERS[pathname]) });
  assert.deepEqual(badges, ['1']);
});

test('로그인 전이거나 세션이 끝났으면 배지를 지운다', async () => {
  assert.deepEqual((await startWorker({ session: null, answer: () => { throw new Error('부르면 안 됨'); } })).badges, ['']);
  assert.deepEqual((await startWorker({ session: { token: 'signed.token', userId: 2 }, answer: () => Response.json({ code: 'UNAUTHENTICATED' }, { status: 401 }) })).badges, ['']);
});

test('서버에 연결하지 못하면 배지를 그대로 두고, 화면이 알려 준 수는 바로 적는다', async () => {
  const { badges, listeners } = await startWorker({ session: { token: 'signed.token', userId: 2 }, answer: () => { throw new Error('연결 실패'); } });
  assert.deepEqual(badges, []);
  const answered = await new Promise(resolve => { assert.equal(listeners.message({ type: 'HAVE_BADGE_UPDATE', count: 3 }, null, resolve), true); });
  assert.equal(answered.ok, true);
  assert.deepEqual(badges, ['3']);
});
