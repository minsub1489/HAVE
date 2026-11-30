/* HAVE — 서버에 연결된 최종 승인, 증명서, 이력 화면.
   묶음 4(1130): 제목 · 작업 요약 · 탭을 다른 작업 화면(app.js의 showRoute)과 같게 맞춤 */
'use strict';

let cPage = null;
let cPoll;
const cDecisions = new Map();

function isCServerRoute(hash) {
  return !!serverUser && (['#approval-queue', '#certificates', '#work-history'].includes(hash)
    || /^#work\/[1-9]\d*\/(approval|certificate|history)(?:\/[1-9]\d*)?$/.test(hash));
}

function clearCServerRoute() {
  clearTimeout(cPoll);
  cPage = null;
}

function showCServerRoute(hash, focus) {
  if (cPage?.hash !== hash || cPage?.user !== serverUser) {
    clearTimeout(cPoll);
    cPage = { hash, user: serverUser, versionNo: '', type: '', data: null, error: null };
    void readCPage(cPage, focus);
  }
  let content;
  if (cPage.error) {
    content = showNotice('기록을 불러올 수 없어요', escapeHtml(cPage.error), 'error')
      + '<button class="btn space-top" data-action="c-refresh">다시 불러오기</button>';
  } else if (!cPage.data) {
    content = '<p role="status" class="muted">서버 기록을 불러오는 중이에요.</p>';
  } else {
    content = showCPageData(cPage);
  }
  return showShell(showCHeading(hash) + content, getCPageTitle(hash));
}

function getCPageTitle(hash) {
  if (hash === '#approval-queue') return '승인할 작업';
  if (hash === '#certificates') return '승인 증명서';
  return { approval: '최종 승인', certificate: '증명서' }[hash.split('/')[2]] || '버전 · 이력';
}

/** 화면 위쪽: 목록이면 제목, 작업이면 제목 · 작업 요약 · 탭 */
function showCHeading(hash) {
  const title = getCPageTitle(hash), [, workId, section] = hash.split('/');
  if (hash === '#approval-queue') return showHeading(title, getCurrentUser() + ' 님에게 온 작업이에요.');
  if (hash === '#certificates') return showHeading(title, '어떤 파일 버전이 승인됐는지, 지금도 유효한지 확인하세요.', '', 'APPROVAL RECORDS');
  if (!section) return showHeading(title, '작업을 골라 버전별 기록과 활동 이력을 확인하세요.');
  const work = M.getWork(state, workId);
  const back = section === 'approval' ? showLink('#approval-queue', '대기 목록', 'btn') : showLink('#works', '목록으로', 'btn');
  return showHeading(title, work?.title || cPage.data?.work?.title || '', back)
    + (work ? showContext(work) + (section === 'approval' ? '' : showDetailTabs(work, section)) : '');
}

async function readCPage(page, focus = false) {
  const read = (page.read ?? 0) + 1;
  page.read = read;
  try {
    const data = await getCPageData(page);
    if (page !== cPage || route !== page.hash || page.user !== serverUser || page.read !== read) return;
    page.data = data;
    page.error = null;
    render(focus);
    clearTimeout(cPoll);
    if (data.certificate?.signingState === 'PENDING') {
      cPoll = setTimeout(() => {
        if (page === cPage && route === page.hash && page.user === serverUser && !roleSubmitting) void readCPage(page);
      }, 2200);
    }
  } catch (error) {
    if (page !== cPage || route !== page.hash || page.user !== serverUser || page.read !== read) return;
    page.error = error.message;
    render(focus);
  }
}

async function getCPageData(page) {
  const { hash, versionNo, type } = page;
  if (hash === '#approval-queue') return { works: await HaveApprovalApi.getWorks(true) };
  if (hash === '#certificates' || hash === '#work-history') {
    return { works: await HaveApprovalApi.getWorks() };
  }
  const [, workId, section, n] = hash.split('/');
  const work = await HaveApprovalApi.getWork(workId);
  if (section === 'history') {
    const [events, chain, latest] = await Promise.all([
      HaveHistoryApi.getHistory(workId, versionNo, type), HaveHistoryApi.isChainValid(workId),
      HaveHistoryApi.getLatestStatus(workId)
    ]);
    return { work, events, chain, latest };
  }
  const approved = work.versions.filter(version => version.status === 'APPROVED');
  const version = n ? work.versions.find(item => item.versionNo === Number(n))
    : (section === 'certificate' ? approved : work.versions).at(-1);
  if (!version) return { work };
  if (section === 'approval' && !['APPROVAL_PENDING', 'APPROVED', 'REVISION_REQUIRED'].includes(version.status)) {
    return { work, version };
  }
  let approvalCase;
  try {
    approvalCase = await HaveApprovalApi.getApprovalCase(version.versionId);
  } catch (error) {
    if (section !== 'approval' || version.status !== 'REVISION_REQUIRED' || error.status !== 404) throw error;
  }
  const certificate = section === 'certificate' && approvalCase?.certificateId
    ? await HaveCertificateApi.getCertificate(approvalCase.certificateId) : null;
  return { work, version, approvalCase, certificate };
}

function showCPageData(page) {
  const { hash, data } = page;
  if (data.works) return showCWorkList(hash, data.works);
  const section = hash.split('/')[2];
  return section === 'approval' ? showCApproval(data)
    : section === 'certificate' ? showCCertificate(data) : showCHistory(page);
}

function showCWorkList(hash, works) {
  const section = hash === '#approval-queue' ? 'approval' : hash === '#certificates' ? 'certificate' : 'history';
  if (section === 'approval') {
    // 1.1.0처럼 결정할 작업과 이미 승인한 버전을 나눈다
    const pending = showCWorkRows('approval', works, v => v.status === 'APPROVAL_PENDING'), done = showCWorkRows('approval', works, v => v.status === 'APPROVED');
    return (pending || '<section class="panel empty">' + showIcon('check') + '<h2>승인할 작업이 없어요</h2><p>' + escapeHtml(getCurrentUser()) + '에게 배정된 작업이 생기면 이곳에 나타나요.</p></section>')
      + (done ? '<h2 class="space-top">내가 승인한 버전 <span class="small muted">승인 철회</span></h2>' + done : '');
  }
  return showCWorkRows(section, works, section === 'certificate' ? v => v.status === 'APPROVED' : null)
    || '<section class="panel"><p class="panel-body muted">해당하는 작업이 없어요.</p></section>';
}

/** 목록의 줄. match가 null이면 작업마다 한 줄, 아니면 맞는 버전마다 한 줄 */
function showCWorkRows(section, works, match) {
  const rows = works.flatMap(work => {
    const versions = match ? work.versions.filter(match) : [null];
    return versions.map(version => {
      const url = '#work/' + work.workId + '/' + section + (version ? '/' + version.versionNo : '');
      const badges = version ? showBadge('v' + version.versionNo) + showStatusBadge(version) : '';
      return '<div class="panel-body row between wrap"><div class="row wrap"><strong>' + escapeHtml(work.title)
        + '</strong>' + badges + '</div>' + showLink(url, '보기' + showIcon('arrow'), 'btn') + '</div>';
    });
  });
  return rows.length ? '<section class="panel">' + rows.join('') + '</section>' : '';
}

function showCApproval({ work, version, approvalCase: item }) {
  if (!item) return showNotice('승인 건이 없어요', '검토가 통과되면 최종 승인할 수 있어요.', 'neutral');
  if (item.state === 'REJECTED') return showNotice('반려됨', escapeHtml(item.rejectionReason), 'warning');
  if (item.state === 'APPROVED') {
    const approval = item.approval;
    const revoked = approval.revocation;
    const canRevoke = approval.approver.userId === serverUser.userId && work.myRoles.includes('APPROVER') && !revoked;
    const certificate = showLink('#work/' + item.workId + '/certificate/' + item.versionNo, '증명서 보기', 'btn');
    const summary = '<section class="panel panel-body stack"><h2>승인 기록 · v' + item.versionNo + '</h2><p>'
      + escapeHtml(approval.approver.name) + ' · ' + getTimeText(approval.approvedAt) + '</p>'
      + (revoked ? showNotice('승인 철회', escapeHtml(revoked.reason) + ' · ' + getTimeText(revoked.revokedAt), 'warning') : '')
      + '<div>' + certificate + '</div></section>';
    const form = '<form class="panel panel-body space-top stack" data-c-decision="revoke" data-id="' + approval.approvalId
      + '"><h2>승인 철회</h2>' + cReasonField('철회 사유', true) + '<button class="btn">승인 철회</button></form>';
    return summary + (canRevoke ? form : '');
  }
  const canDecide = item.conditions.some(condition => condition.key === 'actor' && condition.ok);
  const canApprove = canDecide && item.conditions.every(condition => condition.ok);
  const conditions = item.conditions.map(condition => '<li>' + showBadge(condition.ok ? '충족' : '미충족',
    condition.ok ? 'success' : 'warning') + ' ' + escapeHtml(condition.label) + '</li>').join('');
  return '<form class="panel panel-body stack" data-c-decision="approval" data-id="' + item.caseId
    + '" data-revision="' + item.revision + '"><h2>최종 승인 조건 · v' + item.versionNo + '</h2><p>'
    + escapeHtml(version.fileName) + '</p><div><button type="button" class="btn" data-action="c-download-file" data-id="'
    + version.versionId + '" data-name="' + escapeHtml(version.fileName) + '">PDF 원문 받기</button></div>'
    + '<ul class="stack">' + conditions + '</ul>'
    + (canDecide ? cReasonField('반려 사유 (반려 시 필수)', false) : '')
    + '<div class="row wrap"><button class="btn primary" value="approve" ' + (canApprove ? '' : 'disabled')
    + '>최종 승인</button><button class="btn" value="reject" ' + (canDecide ? '' : 'disabled') + '>반려</button></div></form>';
}

function cReasonField(label, required) {
  return '<label class="field"><span>' + label + '</span><textarea name="reason" maxlength="2000" '
    + (required ? 'required' : '') + '></textarea></label>';
}

function showCCertificate({ work, certificate: cert }) {
  const versions = work.versions.filter(version => version.status === 'APPROVED');
  const picker = versions.length > 1 ? '<div class="row wrap">' + versions.map(version =>
    showLink('#work/' + work.workId + '/certificate/' + version.versionNo, 'v' + version.versionNo, 'btn')).join('') + '</div>' : '';
  if (!cert) return picker + showNotice('아직 발급된 증명서가 없어요', '최종 승인이 끝나면 증명서가 자동으로 발급돼요.', 'neutral');
  if (cert.signingState === 'PENDING') return picker + showNotice('증명서를 발급하는 중이에요', '발급 결과를 자동으로 확인해요.', 'neutral');
  if (cert.signingState === 'FAILED') return picker + showNotice('증명서 발급에 실패했어요', '발급 실패 ' + cert.retryCount + '회', 'error')
    + '<button class="btn primary space-top" data-action="c-retry">발급 다시 시도</button>';
  const effect = M.EFFECT[cert.effect];
  const details = [
    ['승인 대상', 'v' + cert.versionNo + ' · ' + cert.fileName],
    ['검토자', cert.reviewer?.name], ['최종 승인자', cert.approver?.name],
    ['승인 시각', getTimeText(cert.approvedAt)], ['발급 시각', getTimeText(cert.issuedAt)],
    ['최신 버전', cert.isLatest ? '이 버전이 최신이에요' : '후속 버전 v' + cert.latestVersionNo + ' 있음'],
    ['승인 파일의 SHA-256', cert.fileHash], ['증명서 내용 해시', cert.payloadHash]
  ].map(([k, v]) => '<dt>' + k + '</dt><dd>' + escapeHtml(v) + '</dd>').join('');
  return picker + '<article class="receipt panel panel-body stack"><div class="receipt-header row between"><h2>인간 승인 증명서</h2>'
    + showLogo('receipt-brand') + '</div><div class="row wrap">' + showBadge(effect.label, effect.tone) + showBadge('발급 완료', 'success')
    + '<span class="mono">' + escapeHtml(cert.serial) + '</span></div><h3>' + escapeHtml(cert.title) + '</h3><dl class="definition">'
    + details + '</dl>' + (cert.revocation ? showNotice('승인 철회', escapeHtml(cert.revocation.reason), 'warning') : '')
    + '<div class="row wrap"><button class="btn" data-action="c-download-cert">증명서 받기</button>'
    + '<button class="btn" data-action="print-certificate">인쇄 · PDF 저장</button></div></article>' + showCShareLinks(cert);
}

function showCShareLinks(cert) {
  const links = cert.shareLinks.map(link => '<li class="row between wrap"><span class="mono">#' + link.linkId + '</span>'
    + showBadge({ ACTIVE: '사용 중', EXPIRED: '만료', DISABLED: '중지' }[link.state], link.state === 'ACTIVE' ? 'success' : 'neutral')
    + '<span>' + (link.expiresAt ? getTimeText(link.expiresAt) : '만료 없음') + '</span>'
    + (link.state === 'ACTIVE' ? '<button class="btn text" data-action="c-disable-link" data-id="' + link.linkId + '">중지</button>' : '')
    + '</li>').join('');
  return '<section class="panel panel-body stack space-top"><h2>공유 링크</h2><p class="small muted">주소는 만든 직후에만 표시돼요.</p>'
    + '<p class="small muted">사용 중인 링크가 하나 이상 있으면 외부 검증자가 증명서 번호로도 검증 결과를 확인할 수 있어요.</p>'
    + '<form class="row wrap" id="c-link-form"><label class="field"><span>만료</span><select name="days">'
    + '<option value="7">7일 뒤</option><option value="30" selected>30일 뒤</option><option value="0">만료 없음</option>'
    + '</select></label><button class="btn primary">공유 링크 만들기</button></form>'
    + (links ? '<ul class="stack">' + links + '</ul>' : '<p class="small muted">아직 만든 링크가 없어요.</p>') + '</section>';
}

function showCHistory({ data: { work, events, chain, latest }, versionNo, type }) {
  const options = work.versions.map(version => '<option value="' + version.versionNo + '" '
    + (String(version.versionNo) === versionNo ? 'selected' : '') + '>v' + version.versionNo + '</option>').join('');
  const types = Object.entries({ work: '등록 · 이해 확인', review: '검토', approval: '승인 · 발급 · 철회', verify: '공개 검증' })
    .map(([key, label]) => '<option value="' + key + '" ' + (type === key ? 'selected' : '') + '>' + label + '</option>').join('');
  const versions = [...work.versions].reverse().map(v => '<section class="version-record stack"><div class="row wrap"><h3>v' + v.versionNo
    + '</h3>' + showStatusBadge(v) + '</div><p>' + escapeHtml(v.changeReason || work.versions.find(x => x.revisionRound?.submittedVersionId === v.versionId)?.revisionRound.changeNote || '최초 등록') + '</p><p class="small muted">'
    + escapeHtml(v.fileName) + ' · ' + getTimeText(v.createdAt) + '</p><button class="btn" data-action="c-download-file" data-id="'
    + v.versionId + '" data-name="' + escapeHtml(v.fileName) + '">PDF 원문 받기</button>'
    + (v.status === 'APPROVED' ? showLink('#work/' + work.workId + '/certificate/' + v.versionNo, '이 버전의 증명서', 'btn') : '')
    + '<details><summary>파일 해시 보기</summary><p class="mono">' + escapeHtml(v.fileHash) + '</p></details></section>').join('');
  const rows = events.map(e => '<li><b>' + escapeHtml(M.ACTIONS[e.action]?.[0] || e.action) + '</b><p>'
    + (e.versionNo ? 'v' + e.versionNo + ' · ' : '') + escapeHtml(e.actor?.name || (e.action === 'VERIFY' ? '외부 검증자 (익명)' : '시스템'))
    + '<br>' + getTimeText(e.occurredAt) + '</p>' + (e.reason ? '<p>' + escapeHtml(e.reason) + '</p>' : '')
    + '<p class="mono small muted">#' + escapeHtml(e.eventHash.slice(0, 16)) + '</p></li>').join('');
  return '<div class="split"><section class="panel panel-body stack"><h2>버전별 기록</h2>' + versions
    + '</section><section class="panel panel-body stack"><h2>활동 이력 · ' + latest.eventCount + '건</h2>'
    + (chain.valid ? showBadge('기록 해시 체인 정상', 'success') : showBadge('기록 해시 체인 불일치 · #' + chain.brokenEventId, 'danger'))
    + '<div class="row wrap history-controls"><label class="field"><span>버전</span><select id="c-history-version"><option value="">모든 버전</option>'
    + options + '</select></label><label class="field"><span>기록 유형</span><select id="c-history-type"><option value="">모든 유형</option>'
    + types + '</select></label></div>' + (rows ? '<ol class="timeline">' + rows + '</ol>' : '<p class="muted">해당하는 활동이 없어요.</p>')
    + '</section></div>';
}

function showCCreatedLink(url, qrCode) {
  const link = new URL(url);
  if (!['http:', 'https:'].includes(link.protocol) || !link.pathname.endsWith('/verify/index.html')) {
    throw new Error('공유 링크 주소를 확인할 수 없어요.');
  }
  const qr = typeof qrCode === 'string' && /^data:image\/png;base64,[A-Za-z0-9+/]+=*$/.test(qrCode) ? qrCode : null;
  const dialog = $('#dialog');
  dialog.className = '';
  dialog.innerHTML = '<div class="dialog-head"><h2>공유 링크를 만들었어요</h2></div><div class="dialog-body"><p>이 주소는 지금만 볼 수 있어요.</p>'
    + '<p class="mono" style="word-break:break-all">' + escapeHtml(link.href) + '</p>'
    + (qr ? '<img width="200" height="200" src="' + qr + '" alt="공개 검증 링크 QR">' : '') + '</div><div class="dialog-actions">'
    + (qr ? '<a class="btn" href="' + qr + '" download="HAVE-공개-검증-QR.png">QR 다운로드</a>' : '')
    + '<button class="btn" data-action="copy-text" data-text="' + escapeHtml(link.href) + '">복사</button><a class="btn primary" href="'
    + escapeHtml(link.href) + '" target="_blank" rel="noopener noreferrer">공개 검증 열기</a><button class="btn" data-action="close-dialog">닫기</button></div>';
  dialog.showModal();
}

async function runCCommand(operation, message) {
  if (roleSubmitting) return;
  const page = cPage;
  roleSubmitting = true;
  let result;
  try {
    result = await operation();
    dirty = false;
  } catch (error) {
    showToast(error.message);
    return;
  } finally {
    roleSubmitting = false;
  }
  if (page === cPage && route === page.hash && page.user === serverUser) {
    await reload();   // 메뉴의 건수와 작업 요약도 새로 그린다
    await readCPage(page);
    if (page === cPage && route === page.hash && page.user === serverUser) {
      if (message) showToast(message);
      return result;
    }
  }
}

addHandler('submit', event => event.target.matches('[data-c-decision]'), async event => {
  event.preventDefault();
  const form = event.target, action = form.dataset.cDecision === 'revoke' ? 'revoke' : event.submitter?.value;
  if (!['approve', 'reject', 'revoke'].includes(action) || roleSubmitting) return;
  const id = Number(form.dataset.id), revision = Number(form.dataset.revision);
  const reason = String(new FormData(form).get('reason') || '').trim();
  if (action !== 'approve' && !reason) return showToast('사유를 입력해 주세요.');
  const labels = { approve: '최종 승인', reject: '반려', revoke: '승인 철회' };
  if (!(await confirmDialog(labels[action] + '할까요?', cPage.data.work.title, labels[action], '취소'))) return;
  const cacheKey = JSON.stringify([serverUser.userId, action, id, revision, reason]);
  if (!cDecisions.has(cacheKey)) cDecisions.set(cacheKey, crypto.randomUUID());
  const key = cDecisions.get(cacheKey);
  await runCCommand(async () => {
    let result;
    if (action === 'approve') result = await HaveApprovalApi.approve(id, revision, key);
    else if (action === 'reject') result = await HaveApprovalApi.reject(id, revision, reason, key);
    else result = await HaveApprovalApi.revoke(id, reason, key);
    cDecisions.delete(cacheKey);
    return result;
  }, { approve: '최종 승인을 기록했어요. 증명서를 발급하는 중이에요.', reject: '반려를 기록했어요.', revoke: '승인을 철회했어요.' }[action]);
});

addHandler('input', event => !!event.target.closest('[data-c-decision]'), () => { dirty = true; });
addHandler('submit', event => event.target.id === 'c-link-form', async event => {
  event.preventDefault();
  const days = Number(new FormData(event.target).get('days'));
  const expiresAt = days ? new Date(Date.now() + days * 86400000).toISOString() : null;
  const result = await runCCommand(() => HaveCertificateApi.createShareLink(cPage.data.certificate.certificateId, expiresAt));
  if (result) showCCreatedLink(result.url, result.qrCode);
});
addHandler('change', event => ['c-history-version', 'c-history-type'].includes(event.target.id), async event => {
  cPage[event.target.id === 'c-history-version' ? 'versionNo' : 'type'] = event.target.value;
  await readCPage(cPage);
});
addAction('c-refresh', () => readCPage(cPage));
addAction('c-retry', () => runCCommand(() => HaveCertificateApi.retryIssue(cPage.data.certificate.certificateId),
  '발급을 다시 요청했어요.'));
addAction('c-disable-link', async button => {
  if (!(await confirmDialog('공유 링크를 중지할까요?', '이 링크로는 더 이상 승인 기록을 볼 수 없어요.', '중지', '취소'))) return;
  await runCCommand(() => HaveCertificateApi.disableShareLink(Number(button.dataset.id)), '공유 링크를 중지했어요.');
});
addAction('print-certificate', () => window.print());
addAction('c-download-cert', () => {
  const cert = cPage.data.certificate;
  download(JSON.stringify({ ...cert, shareLinks: undefined }, null, 2),
    'HAVE_증명서_v' + cert.versionNo + '.json', 'application/json');
});
addAction('c-download-file', async button => {
  const blob = await HaveHistoryApi.getVersionFile(Number(button.dataset.id));
  const url = URL.createObjectURL(blob), link = document.createElement('a');
  link.href = url;
  link.download = button.dataset.name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 5000);
});
