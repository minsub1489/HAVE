const assert = require('node:assert/strict');
const test = require('node:test');
const { createHash } = require('node:crypto');
const { getToken, getFileHash, verify, getVerdicts } = require('../../main/resources/static/verify/verify.js');

test('공유 토큰은 해시에서만 읽고 잘못 인코딩된 링크를 거절한다', () => {
  assert.equal(getToken('#one%2Btwo'), 'one+two');
  assert.equal(getToken('#'), null);
  assert.equal(getToken(''), null);
  assert.equal(getToken('?token=share-token'), null);
  assert.equal(getToken('#%E0%A4%A'), null);
  assert.equal(getToken('#%20'), null);
});

test('유효한 PDF 바이트로 SHA-256을 계산한다', async () => {
  const bytes = '%PDF-1.7\nHAVE test\n%%EOF';
  const pdf = new File([bytes], '승인 기록.PDF');
  assert.equal(await getFileHash(pdf), createHash('sha256').update(bytes).digest('hex'));
});

test('PDF 형식과 크기를 확인하고 보안 컨텍스트가 없으면 안내한다', async () => {
  await assert.rejects(getFileHash(new File(['text'], 'fake.pdf')), /파일 형식/);
  await assert.rejects(getFileHash(new File(['%PDF-'], 'note.txt')), /PDF 파일을 선택/);
  await assert.rejects(getFileHash({ name: 'large.pdf', size: 20 * 1024 * 1024 + 1 }), /20 MB/);
  await assert.rejects(getFileHash(new File(['%PDF-'], 'verify.pdf'), null), /HTTPS/);
});

test('공개 API에는 토큰과 해시만 보내고 쿠키와 리다이렉트를 허용하지 않는다', async () => {
  const example = { signature: 'PASS', effect: 'VALID', file: 'NOT_CHECKED', isLatest: true };
  const signal = new AbortController().signal;
  for (const fileHash of [null, 'a'.repeat(64)]) {
    const result = await verify({ token: 'share-token' }, fileHash, signal, async (path, options) => {
      assert.equal(path, '/api/public/verifications');
      assert.equal(options.method, 'POST');
      assert.equal(options.headers['Content-Type'], 'application/json');
      assert.deepEqual(JSON.parse(options.body), { token: 'share-token', fileHash });
      assert.equal(options.credentials, 'omit');
      assert.equal(options.redirect, 'error');
      assert.equal(options.cache, 'no-store');
      return Response.json(example);
    });
    assert.deepEqual(result, example);
  }
});

test('증명서 번호와 PDF 해시로 검증할 때 공유 토큰을 보내지 않는다', async () => {
  const serial = 'HAVE-2612-9F3A1C';
  const fileHash = 'a'.repeat(64);
  const signal = new AbortController().signal;
  await verify({ serial }, fileHash, signal, async (path, options) => {
    assert.equal(path, '/api/public/verifications');
    assert.deepEqual(JSON.parse(options.body), { serial, fileHash });
    return Response.json({ file: 'MATCH' });
  });
});

test('404는 대상 없음으로 받고 서버 오류나 잘못된 JSON은 실패로 처리한다', async () => {
  const signal = new AbortController().signal;
  assert.equal(await verify({ token: 'missing' }, null, signal, async () => new Response(null, { status: 404 })), null);
  await assert.rejects(verify({ token: 'sample' }, null, signal, async () => new Response(null, { status: 503 })));
  await assert.rejects(verify({ token: 'sample' }, null, signal, async () => Response.json([])), /응답 형식/);
});

test('승인 철회와 후속 버전이 있어도 서명과 파일 결과를 따로 반환한다', () => {
  assert.deepEqual(getVerdicts({
    signature: 'PASS', effect: 'REVOKED', file: 'MATCH', isLatest: false, latestVersionNo: 2
  }), {
    signature: ['서명 통과', 'success'],
    effect: ['승인 철회', 'danger'],
    file: ['파일 일치', 'success'],
    latest: ['후속 버전 v2 있음', 'warning']
  });

  const unavailable = getVerdicts({ signature: 'constructor', effect: 'VALID', file: 'DIFFERENT', isLatest: true });
  assert.equal(unavailable.signature[0], '확인 불가');
  assert.equal(unavailable.effect[0], '승인 유효');
  assert.equal(unavailable.file[0], '파일 불일치');
});
