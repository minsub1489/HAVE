// HAVE 시연 시드 — 서버에 시연 작업 6건을 상태별로 만든다. 2단계 기반(11/30). 묶음 8(D16)에서 넓힌다
//
//   1) 서버를 띄운다:  cd have-server && gradlew.bat bootRun        (stub 프로필은 끄면 데이터가 사라진다)
//   2) 다른 창에서:    cd have-project && node tools/demo-seed.mjs   (Node 18 이상)
//
// 옵션:  --base http://localhost:8080   서버 주소
// 계정:  작성자 김하늘, 검토자 김지은, 최종 승인자 박서연 (비밀번호는 모두 have-demo-1128)
// 1단계 서버의 정상 흐름으로 만들 수 있는 상태까지만 만든다. 수정 요청 · 반려 · 철회처럼 2단계 API가 필요한 작업은 그 API를 만든 뒤(묶음 8) 더한다.
import { createHash, randomUUID } from 'node:crypto';

const args = process.argv.slice(2);
const BASE = args.includes('--base') ? args[args.indexOf('--base') + 1] : 'http://localhost:8080';
const PASSWORD = 'have-demo-1128';
const USERS = { author: 'haneul@have.test', reviewer: 'jieun@have.test', approver: 'seoyeon@have.test' };
const IDS = { reviewer: 2, approver: 4 };
const STEPS = ['SUBMITTED', 'CHALLENGE_PENDING', 'REVIEW_PENDING', 'IN_REVIEW', 'APPROVAL_PENDING', 'APPROVED'];
const WORKS = [
  ['캠퍼스 서비스 사용자 조사 보고서', 'SUBMITTED'],
  ['AI 협업 서비스 요구사항 명세서', 'CHALLENGE_PENDING'],
  ['HAVE 프로젝트 기획서', 'REVIEW_PENDING'],
  ['AI 사용 가이드라인 및 운영 정책', 'IN_REVIEW'],
  ['HAVE 시스템 아키텍처 설계', 'APPROVAL_PENDING'],
  ['인공지능 윤리 에세이', 'APPROVED']
];

const tokens = {};

async function call(method, path, { token, body, form } = {}) {
  const headers = {};
  let payload;
  if (token) headers.Authorization = `Bearer ${token}`;
  if (form) payload = form;
  else if (body !== undefined) { headers['Content-Type'] = 'application/json'; payload = JSON.stringify(body); }
  let response;
  try {
    response = await fetch(BASE + path, { method, headers, body: payload });
  } catch {
    throw new Error(`서버에 연결할 수 없어요: ${BASE} (먼저 gradlew.bat bootRun으로 서버를 띄워 주세요)`);
  }
  const text = await response.text();
  const json = text ? JSON.parse(text) : null;
  if (!response.ok) throw new Error(`${method} ${path} → ${response.status} ${json?.message || text}`);
  return json;
}

async function getToken(role) {
  if (!tokens[role]) tokens[role] = (await call('POST', '/api/auth/login', { body: { email: USERS[role], password: PASSWORD } })).token;
  return tokens[role];
}

/** 한 쪽짜리 작은 PDF. 제목과 태그가 다르면 해시가 다르다 */
function createPdf(title, tag) {
  const text = `HAVE demo ${tag}`;
  const stream = `BT /F1 18 Tf 72 720 Td (${text}) Tj ET`;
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

function getForm(parts) {
  const form = new FormData();
  for (const [name, value, fileName] of parts) {
    if (value instanceof Blob) form.append(name, value, fileName);
    else form.append(name, new Blob([JSON.stringify(value)], { type: 'application/json' }));
  }
  return form;
}

async function createWork(title, until) {
  const author = await getToken('author');
  const reach = step => STEPS.indexOf(until) >= STEPS.indexOf(step);
  const pdf = createPdf(title, randomUUID());
  const fileHash = createHash('sha256').update(pdf).digest('hex');

  const work = await call('POST', '/api/works', { token: author, body: { title, aiDisclosureDraft: { noAiUsed: false,
    usageScope: '목차와 초안 작성, 문장 교정에 사용했어요.', tools: [{ toolName: 'ChatGPT', modelName: 'ChatGPT', usageMethod: '초안 작성, 교정·번역', contribution: '' }] } } });
  const version = await call('POST', `/api/works/${work.workId}/versions`, { token: author,
    form: getForm([['file', new Blob([pdf], { type: 'application/pdf' }), `${title.replaceAll(' ', '_')}_v1.pdf`], ['data', { fileHash }]]) });
  await call('POST', `/api/versions/${version.versionId}/contributions`, { token: author, body: { stage: 'DRAFT', actorType: 'AI', note: '목차와 1차 초안을 생성했어요.' } });
  await call('POST', `/api/versions/${version.versionId}/contributions`, { token: author, body: { stage: 'REVISION', actorType: 'HUMAN', note: '근거를 확인하고 문장을 직접 고쳤어요.' } });
  await call('POST', `/api/versions/${version.versionId}/evidences`, { token: author,
    form: getForm([['data', { type: 'WEB_SOURCE', title: 'Chrome 확장 프로그램 공식 문서', uri: 'https://developer.chrome.com/docs/extensions' }]]) });
  const result = { title, status: 'SUBMITTED', workId: work.workId, versionId: version.versionId, fileHash };
  if (!reach('CHALLENGE_PENDING')) return result;

  await call('POST', `/api/versions/${version.versionId}/risk-assessments`, { token: author, body: { aiUsageScore: 2, importanceScore: 2, evidenceGapScore: 1,
    pastFailureScore: 0, rationale: '핵심 장의 초안을 AI가 작성했고, 팀 제출 문서라 중요도가 높아요.' } });
  const due = new Date(Date.now() + 3 * 24 * 60 * 60 * 1000 + 9 * 60 * 60 * 1000).toISOString().slice(0, 10);
  const request = await call('POST', `/api/versions/${version.versionId}/review-requests`, { token: author,
    body: { reviewerId: IDS.reviewer, approverId: IDS.approver, message: '3장 근거를 중심으로 봐 주세요.', dueDate: due } });
  Object.assign(result, { status: 'CHALLENGE_PENDING', requestId: request.requestId });
  if (!reach('REVIEW_PENDING')) return result;

  const challenges = await call('GET', `/api/review-requests/${request.requestId}/challenges`, { token: author });
  await call('POST', `/api/review-requests/${request.requestId}/answers/submit`, { token: author, body: { answers: challenges.map(c => ({ challengeId: c.challengeId,
    answer: '버전 ID는 승인 대상을 식별하고, SHA-256은 파일 바이트가 같은지 비교해요. 그래서 승인은 그 버전의 파일에만 연결돼요.', confidence: 'HIGH' })) } });
  result.status = 'REVIEW_PENDING';
  if (!reach('IN_REVIEW')) return result;

  const reviewer = await getToken('reviewer');
  const started = await call('POST', `/api/review-requests/${request.requestId}/review/start`, { token: reviewer });
  result.status = 'IN_REVIEW';
  if (!reach('APPROVAL_PENDING')) return result;

  await call('POST', `/api/review-requests/${request.requestId}/review/submit`, { token: reviewer, body: {
    evaluations: challenges.map(c => ({ challengeId: c.challengeId, score: 2, reason: '핵심 주장과 근거를 정확히 설명했어요.', critical: false })),
    checks: started.request.review.checks.map(c => ({ itemId: c.itemId, checked: true })), memo: '신고 범위와 본문이 일치하고 인용 출처를 확인했어요.' } });
  result.status = 'APPROVAL_PENDING';
  if (!reach('APPROVED')) return result;

  const approver = await getToken('approver');
  const approvalCase = await call('GET', `/api/versions/${version.versionId}/approval-case`, { token: approver });
  const approved = await fetch(`${BASE}/api/approval-cases/${approvalCase.caseId}/approve`, { method: 'POST',
    headers: { Authorization: `Bearer ${approver}`, 'Content-Type': 'application/json', 'Idempotency-Key': randomUUID() },
    body: JSON.stringify({ expectedRevision: approvalCase.revision }) }).then(r => r.json());
  Object.assign(result, { status: 'APPROVED', approvalId: approved.approval.approvalId, certificateId: approved.certificateId });
  for (let i = 0; i < 15; i++) {
    const certificate = await call('GET', `/api/certificates/${approved.certificateId}`, { token: author });
    if (certificate.signingState !== 'PENDING') { result.signingState = certificate.signingState; break; }
    await new Promise(resolve => setTimeout(resolve, 1000));
  }
  if (result.signingState === 'READY') {
    const link = await call('POST', `/api/certificates/${approved.certificateId}/share-links`, { token: author, body: { expiresAt: null } });
    result.verifyUrl = link.url;
  }
  return result;
}

const LABELS = { SUBMITTED: '제출 완료', CHALLENGE_PENDING: '이해 확인 대기', REVIEW_PENDING: '검토 대기', IN_REVIEW: '검토 중',
  APPROVAL_PENDING: '승인 대기', APPROVED: '승인 완료' };

try {
  console.log(`서버: ${BASE}`);
  for (const [title, until] of WORKS) {
    const w = await createWork(title, until);
    console.log(`- [${LABELS[w.status]}] ${w.title}`);
    console.log(`    작성자 화면  #work/${w.workId}/overview` + (w.requestId ? `   이해 확인 #work/${w.workId}/challenge` : ''));
    if (w.requestId) console.log(`    검토자 화면  #work/${w.workId}/review      최종 승인자 화면 #work/${w.workId}/approval`);
    if (w.certificateId) console.log(`    증명서       #work/${w.workId}/certificate  (발급 ${w.signingState || '대기'})`);
    if (w.verifyUrl) console.log(`    공개 검증    ${w.verifyUrl}`);
  }
  console.log('\n확장 프로그램에서 로그인하세요. 작성자 haneul@have.test · 검토자 jieun@have.test · 최종 승인자 seoyeon@have.test (비밀번호 have-demo-1128)');
} catch (error) {
  console.error(error.message);
  process.exit(1);
}
