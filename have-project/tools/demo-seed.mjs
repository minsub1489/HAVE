// HAVE 시연 시드 — 서버에 시연 작업 11건을 상태별로 만든다. 2단계 기반(11/30)의 6건에 묶음 8에서 5건(수정 요청 · 반려 · 새 버전 · 철회 · 재제출)을 더했다
//
//   1) 서버를 띄운다:  run-stub.bat (또는 cd have-server && gradlew.bat bootRun — stub 프로필은 끄면 데이터가 사라진다)
//   2) 다른 창에서:    cd have-project && node tools/demo-seed.mjs   (Node 20 이상)
//
// 옵션:  --base http://localhost:8080   서버 주소
//        --basic                        앞의 6건만
// 계정:  작성자 김하늘, 검토자 김지은, 최종 승인자 박서연 (비밀번호는 모두 have-demo-1128)
import { createClient, createFlow, createPdf, getOption } from './have-client.mjs';

const client = createClient(getOption('--base') || 'http://localhost:8080');
const flow = createFlow(client);
const getFileName = (title, n) => `${title.replaceAll(' ', '_')}_v${n}.pdf`;

/** v1을 그 상태까지 진행한다 */
async function createWork(title, until) {
  const STEPS = ['SUBMITTED', 'CHALLENGE_PENDING', 'REVIEW_PENDING', 'IN_REVIEW', 'APPROVAL_PENDING', 'APPROVED'];
  const reach = step => STEPS.indexOf(until) >= STEPS.indexOf(step);
  const work = await flow.createVersion(title);
  if (reach('CHALLENGE_PENDING')) work.requestId = await flow.requestReview(work.versionId);
  if (reach('REVIEW_PENDING')) await flow.answer(work.requestId);
  if (until === 'IN_REVIEW') await flow.startReview(work.requestId);
  if (reach('APPROVAL_PENDING')) await flow.passReview(work.requestId);
  if (reach('APPROVED')) {
    Object.assign(work, await flow.approve(work.versionId));
    work.signingState = (await flow.getIssued(work.certificateId)).signingState;
    work.verifyUrl = (await flow.share(work.certificateId)).url;
  }
  return { ...work, status: until };
}

/** 승인된 작업에 v2를 등록하고 그 상태까지 진행한다 */
async function addVersion(work, changeReason, until) {
  const version = await flow.uploadVersion(work.workId, createPdf(), getFileName(work.title, 2), changeReason);
  await client.call('author', 'POST', `/api/versions/${version.versionId}/contributions`, { body: { stage: 'REVISION', actorType: 'HUMAN', note: '지적받은 부분을 직접 고쳤어요.' } });
  const requestId = await flow.requestReview(version.versionId);
  await flow.answer(requestId);
  if (until === 'APPROVAL_PENDING') await flow.passReview(requestId);
  return { ...work, versionId: version.versionId, requestId, versionNo: 2, status: until };
}

const REVISION_ITEMS = [{ targetSection: '3절 운영 정책', content: 'AI가 작성한 문장과 직접 수정한 부분을 구분하고, 출처를 추가해 주세요.' },
  { targetSection: '부록 체크리스트', content: '검토자가 확인할 항목을 표로 정리해 주세요.' }];

const BASIC = [
  ['캠퍼스 서비스 사용자 조사 보고서', 'SUBMITTED'],
  ['AI 협업 서비스 요구사항 명세서', 'CHALLENGE_PENDING'],
  ['HAVE 프로젝트 기획서', 'REVIEW_PENDING'],
  ['AI 사용 가이드라인 및 운영 정책', 'IN_REVIEW'],
  ['HAVE 시스템 아키텍처 설계', 'APPROVAL_PENDING'],
  ['인공지능 윤리 에세이', 'APPROVED']
].map(([title, until]) => () => createWork(title, until));

// 2단계 API가 필요한 상태
const EXTENDED = [
  async () => {
    const work = await createWork('AI 튜터 서비스 제안서', 'REVIEW_PENDING');
    await flow.requestRevision(work.requestId, REVISION_ITEMS, '운영 정책 3절의 근거가 부족해 보완이 필요해요.');
    return { ...work, status: 'REVISION_REQUIRED' };
  },
  async () => {
    const work = await createWork('개인정보 영향 평가 초안', 'APPROVAL_PENDING');
    await flow.reject(work.versionId, '결론의 수치가 근거자료와 달라요. 2장의 표와 맞춰 주세요.');
    return { ...work, status: 'REJECTED' };
  },
  async () => addVersion(await createWork('데이터 분석 실습 보고서', 'APPROVED'), '일정표와 역할 분담을 최신 회의 결과로 고쳤어요.', 'APPROVAL_PENDING'),
  async () => {
    const work = await createWork('오픈소스 라이선스 조사', 'APPROVED');
    await flow.revoke(work.approvalId, '인용 출처 한 곳이 원문과 달라 승인을 철회해요.');
    return addVersion(work, '철회 사유였던 인용 출처를 원문과 맞게 고쳤어요.', 'REVIEW_PENDING');
  },
  async () => {
    const work = await createWork('요구공학 발표 자료', 'REVIEW_PENDING');
    const items = await flow.requestRevision(work.requestId, REVISION_ITEMS.slice(0, 1));
    const out = await flow.resubmit(work.workId, createPdf(), getFileName(work.title, 2), {
      responses: items.map(item => ({ feedbackItemId: item.feedbackItemId, applied: true, response: '출처 두 곳을 더하고 AI가 쓴 문장을 표시했어요.' })),
      basis: { aiDisclosure: { noAiUsed: false, usageScope: '발표 자료의 초안 작성에만 사용했어요.', tools: [{ toolName: 'Claude', modelName: 'Claude', usageMethod: '초안 작성', contribution: '' }] },
        evidences: [{ type: 'REFERENCE', title: '소프트웨어 요구공학 교재', uri: '3장' }] } });
    return { ...work, versionId: out.version.versionId, versionNo: 2, status: out.version.status };
  }
];

const LABELS = { SUBMITTED: '제출 완료(검토 요청 전)', CHALLENGE_PENDING: '이해 확인 대기', REVIEW_PENDING: '검토 대기', IN_REVIEW: '검토 중',
  APPROVAL_PENDING: '승인 대기', APPROVED: '승인 완료', REVISION_REQUIRED: '수정 요청', REJECTED: '반려(수정 요청)' };

try {
  await client.requireServer();
  console.log(`서버: ${client.base}`);
  for (const create of process.argv.includes('--basic') ? BASIC : [...BASIC, ...EXTENDED]) {
    const w = await create();
    console.log(`- [${LABELS[w.status]}${w.versionNo > 1 ? ` · v${w.versionNo}` : ''}] ${w.title}`);
    console.log(`    작성자 화면  #work/${w.workId}/overview` + (w.requestId ? `   검토자 화면 #work/${w.workId}/review   최종 승인자 화면 #work/${w.workId}/approval` : ''));
    if (w.certificateId) console.log(`    증명서       #work/${w.workId}/certificate/1  (발급 ${w.signingState})`);
    if (w.verifyUrl) console.log(`    공개 검증    ${w.verifyUrl}`);
  }
  console.log('\n확장 프로그램에서 로그인하세요. 작성자 haneul@have.test · 검토자 jieun@have.test · 최종 승인자 seoyeon@have.test (비밀번호 have-demo-1128)');
} catch (error) {
  console.error(error.message);
  process.exitCode = 1;
}
