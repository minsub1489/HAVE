// HAVE 도구의 공통 부분 — 시연 계정으로 로그인해 REST를 부른다. demo-seed.mjs와 scenario-check.mjs가 함께 쓴다 (2단계 묶음 8)
import { createHash, randomUUID } from 'node:crypto';

const PASSWORD = 'have-demo-1128';
export const USERS = { author: 'haneul@have.test', reviewer: 'jieun@have.test', approver: 'seoyeon@have.test', outsider: 'dohyun@have.test' };
export const IDS = { author: 1, reviewer: 2, approver: 4 };

/** 서버 주소 하나에 묶인 클라이언트. role은 USERS의 키, null이면 로그인하지 않고 부른다 */
export function createClient(base) {
  const tokens = {};

  async function getToken(role) {
    if (!tokens[role]) {
      const response = await fetch(base + '/api/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email: USERS[role], password: PASSWORD }) });
      if (!response.ok) throw new Error(`로그인 실패(${USERS[role]}): ${response.status}`);
      tokens[role] = (await response.json()).token;
    }
    return tokens[role];
  }

  /** → { status, body, headers }. 실패해도 던지지 않는다. body는 JSON이면 객체, 아니면 바이트 */
  async function send(role, method, path, { body, form, headers = {} } = {}) {
    const all = { ...headers };
    if (role) all.Authorization = `Bearer ${await getToken(role)}`;
    let payload = form;
    if (!form && body !== undefined) { all['Content-Type'] = 'application/json'; payload = JSON.stringify(body); }
    const response = await fetch(base + path, { method, headers: all, body: payload });
    const bytes = Buffer.from(await response.arrayBuffer());
    const isJson = (response.headers.get('content-type') || '').includes('json');
    return { status: response.status, body: isJson ? JSON.parse(bytes.toString('utf8')) : bytes, headers: response.headers };
  }

  /** 성공해야 하는 요청. 실패하면 서버의 문장과 함께 던진다 */
  async function call(role, method, path, options) {
    const response = await send(role, method, path, options);
    if (response.status >= 400) throw new Error(`${method} ${path} → ${response.status} ${response.body?.message || ''}`);
    return response.body;
  }

  /** 서버가 떠 있는지. 아니면 안내하고 끝낸다 */
  async function requireServer() {
    try { await fetch(base + '/api/health'); } catch {
      console.error(`서버에 연결할 수 없어요: ${base} (먼저 run-stub.bat이나 gradlew.bat bootRun으로 서버를 띄워 주세요)`);
      process.exit(1);
    }
  }

  return { base, send, call, requireServer };
}

/** 명령줄 옵션의 값. 없으면 null */
export function getOption(name) {
  const args = process.argv.slice(2);
  return args.includes(name) ? args[args.indexOf(name) + 1] : null;
}

export const getSha256 = bytes => createHash('sha256').update(bytes).digest('hex');
/** 오늘(한국 시간)에서 days일 뒤의 날짜 */
export const getDate = days => new Date(Date.now() + (days * 24 + 9) * 60 * 60 * 1000).toISOString().slice(0, 10);
export const getKey = () => ({ 'Idempotency-Key': randomUUID() });

/** 한 쪽짜리 작은 PDF. tag가 다르면 해시가 다르다 */
export function createPdf(tag = randomUUID()) {
  const stream = `BT /F1 18 Tf 72 720 Td (HAVE demo ${tag}) Tj ET`;
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>',
    `<< /Length ${stream.length} >>\nstream\n${stream}\nendstream`,
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>'
  ];
  let pdf = '%PDF-1.4\n';
  const offsets = [];
  objects.forEach((object, i) => { offsets.push(pdf.length); pdf += `${i + 1} 0 obj\n${object}\nendobj\n`; });
  const start = pdf.length;
  pdf += `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n` + offsets.map(o => String(o).padStart(10, '0') + ' 00000 n \n').join('');
  pdf += `trailer\n<< /Size ${objects.length + 1} /Root 1 0 R /Info << /Title (${tag}) >> >>\nstartxref\n${start}\n%%EOF\n`;
  return Buffer.from(pdf, 'latin1');
}

/** multipart 본문. parts: [[이름, 바이트 또는 JSON으로 보낼 값, 파일 이름(바이트일 때)]] */
export function getForm(parts) {
  const form = new FormData();
  for (const [name, value, fileName] of parts) {
    const blob = value instanceof Uint8Array ? new Blob([value]) : new Blob([JSON.stringify(value)], { type: 'application/json' });
    form.append(name, blob, ...(fileName ? [fileName] : []));
  }
  return form;
}

/** 업무 흐름 — 시연 작업과 점검용 작업을 원하는 상태까지 만든다 */
export const DISCLOSURE = { noAiUsed: false, usageScope: '목차와 초안 작성, 문장 교정에 사용했어요.', tools: [{ toolName: 'ChatGPT', modelName: 'ChatGPT', usageMethod: '초안 작성, 교정·번역', contribution: '' }] };
export const RISK = { aiUsageScore: 2, importanceScore: 2, evidenceGapScore: 1, pastFailureScore: 0, rationale: '핵심 장의 초안을 AI가 작성했고, 팀 제출 문서라 중요도가 높아요.' };
export const ANSWER = '버전 ID는 승인 대상을 식별하고, SHA-256은 파일 바이트가 같은지 비교해요. 그래서 승인은 그 버전의 파일에만 연결돼요.';
export const getRequestBody = () => ({ reviewerId: IDS.reviewer, approverId: IDS.approver, message: '3장 근거를 중심으로 봐 주세요.', dueDate: getDate(3) });

export function createFlow({ call }) {
  const answer = async requestId => {
    const challenges = await call('author', 'GET', `/api/review-requests/${requestId}/challenges`);
    await call('author', 'POST', `/api/review-requests/${requestId}/answers/submit`, { body: { answers: challenges.map(c => ({ challengeId: c.challengeId, answer: ANSWER, confidence: 'HIGH' })) } });
    return challenges;
  };
  /** 검토를 시작하고, 통과에 필요한 본문을 돌려준다 */
  const startReview = async requestId => {
    const started = await call('reviewer', 'POST', `/api/review-requests/${requestId}/review/start`);
    const challenges = await call('reviewer', 'GET', `/api/review-requests/${requestId}/challenges`);
    return { evaluations: challenges.map(c => ({ challengeId: c.challengeId, score: 2, reason: '핵심 주장과 근거를 정확히 설명했어요.', critical: false })),
      checks: started.request.review.checks.map(c => ({ itemId: c.itemId, checked: true })), memo: '신고 범위와 본문이 일치하고 인용 출처를 확인했어요.' };
  };
  const passReview = async requestId => call('reviewer', 'POST', `/api/review-requests/${requestId}/review/submit`, { body: await startReview(requestId) });
  const requestReview = async versionId => {
    await call('author', 'POST', `/api/versions/${versionId}/risk-assessments`, { body: RISK });
    return (await call('author', 'POST', `/api/versions/${versionId}/review-requests`, { body: getRequestBody() })).requestId;
  };
  const getCase = versionId => call('approver', 'GET', `/api/versions/${versionId}/approval-case`);
  const approve = async versionId => {
    const item = await getCase(versionId);
    const approved = await call('approver', 'POST', `/api/approval-cases/${item.caseId}/approve`, { body: { expectedRevision: item.revision }, headers: getKey() });
    return { approvalId: approved.approval.approvalId, certificateId: approved.certificateId };
  };
  const reject = async (versionId, reason) => {
    const item = await getCase(versionId);
    return call('approver', 'POST', `/api/approval-cases/${item.caseId}/reject`, { body: { expectedRevision: item.revision, reason }, headers: getKey() });
  };
  const revoke = (approvalId, reason) => call('approver', 'POST', `/api/approvals/${approvalId}/revoke`, { body: { reason }, headers: getKey() });
  /** 서명 작업자가 발급을 끝낼 때까지 기다린 증명서 */
  const getIssued = async certificateId => {
    for (let i = 0; i < 30; i++) {
      const certificate = await call('author', 'GET', `/api/certificates/${certificateId}`);
      if (certificate.signingState !== 'PENDING') return certificate;
      await new Promise(resolve => setTimeout(resolve, 500));
    }
    throw new Error('증명서가 발급되지 않았어요(15초).');
  };
  const share = (certificateId, expiresAt = null) => call('author', 'POST', `/api/certificates/${certificateId}/share-links`, { body: { expiresAt } });
  const uploadVersion = (workId, pdf, fileName, changeReason = null) => call('author', 'POST', `/api/works/${workId}/versions`, {
    form: getForm([['file', pdf, fileName], ['data', { fileHash: getSha256(pdf), changeReason }]]) });
  /** 작업과 v1을 만든다. 기여 두 건과 주소 근거 하나 */
  const createVersion = async (title, pdf = createPdf()) => {
    const work = await call('author', 'POST', '/api/works', { body: { title, aiDisclosureDraft: DISCLOSURE } });
    const version = await uploadVersion(work.workId, pdf, `${title.replaceAll(' ', '_')}_v1.pdf`);
    await call('author', 'POST', `/api/versions/${version.versionId}/contributions`, { body: { stage: 'DRAFT', actorType: 'AI', note: '목차와 1차 초안을 생성했어요.' } });
    await call('author', 'POST', `/api/versions/${version.versionId}/contributions`, { body: { stage: 'REVISION', actorType: 'HUMAN', note: '근거를 확인하고 문장을 직접 고쳤어요.' } });
    await call('author', 'POST', `/api/versions/${version.versionId}/evidences`, {
      form: getForm([['data', { type: 'WEB_SOURCE', title: 'Chrome 확장 프로그램 공식 문서', uri: 'https://developer.chrome.com/docs/extensions' }]]) });
    return { title, workId: work.workId, versionId: version.versionId, versionNo: 1, pdf };
  };
  const requestRevision = async (requestId, feedbackItems, memo = '3장을 보완해 주세요.') => {
    const review = await startReview(requestId);
    const requested = await call('reviewer', 'POST', `/api/review-requests/${requestId}/review/revision-request`, {
      body: { ...review, evaluations: review.evaluations.map(e => ({ ...e, score: 1, reason: '근거 설명이 부족해요.' })), checks: [], memo, feedbackItems, dueDate: getDate(3) } });
    return requested.review.feedback.items;
  };
  const resubmit = (workId, pdf, fileName, data) => call('author', 'POST', `/api/works/${workId}/resubmissions`, {
    form: getForm([['file', pdf, fileName], ['data', { fileHash: getSha256(pdf), changeNote: '요청하신 부분을 보완했어요.', response: '', responses: [], basis: null, ...data }]]) });

  return { answer, startReview, passReview, requestReview, approve, reject, revoke, getIssued, share, uploadVersion, createVersion, requestRevision, resubmit };
}
