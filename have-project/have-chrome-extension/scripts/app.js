/* HAVE 사용자 화면 (1123) — 사이드 패널·전체 탭 공통.
   팀원의 확장 프로그램(11-23) 화면 구성과 스타일을 유지하고, 1118 산출물의 규칙과 빠진 기능(검토 시작·철회·알림·요청 취소·공유 링크·이력 해시)을 넣었다.
   1128: 화면별 그리기와 이벤트 처리를 screens/*.js로 옮겼다(동작은 그대로). 이 파일에는 화면 틀, 라우팅, 저장, 공통 도구, 이벤트 배분만 남는다.
   1130(2단계 기반): 로컬 저장(IndexedDB)과 "역할 시연"을 걷어 내고 서버 방식으로 바꿨다. state는 HaveServerState.load()가 서버 응답으로 만든다(모양은 1.1.0 그대로).
        화면 파일은 reload()로 다시 불러오고 runCommand()로 서버 명령을 보낸다. 쓰는 법은 읽어주세요.md의 "서버 연동".
   담당: D (화면 틀). 화면을 고칠 때는 screens/의 해당 파일을 고친다. */
'use strict';
const core = HaveCore;
const M = HaveModel;
const R = HaveReviewModel;
const V = HaveReviewUI;
const REG = HaveRegistration;
const $ = selector => document.querySelector(selector);
const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const paths = {
  shield: '<path d="m12 2 8 4v6c0 5-8 10-8 10S4 17 4 12V6z"/><path d="m8 12 3 3 5-6"/>',
  grid: '<rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
  file: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6M8 13h8M8 17h5"/>',
  plus: '<path d="M12 5v14M5 12h14"/>', arrow: '<path d="M5 12h14m-5-5 5 5-5 5"/>',
  chevron: '<path d="m9 5 7 7-7 7"/>', search: '<circle cx="10.5" cy="10.5" r="6.5"/><path d="m16 16 5 5"/>',
  check: '<path d="m5 12 4 4 10-10"/>', upload: '<path d="M12 16V3m-5 5 5-5 5 5M4 16v5h16v-5"/>',
  download: '<path d="M12 3v13m-5-5 5 5 5-5M4 16v5h16v-5"/>', info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7h.01"/>',
  menu: '<path d="M4 6h16M4 12h16M4 18h16"/>', close: '<path d="m6 6 12 12M18 6 6 18"/>',
  book: '<path d="M12 5v16M12 5C8 2 4 3 2 4v15c4-2 7-1 10 2 3-3 6-4 10-2V4c-2-1-6-2-10 1Z"/>',
  link: '<path d="m10 13 4-4M8 16l-2 2a4 4 0 0 1-6-6l4-4a4 4 0 0 1 6 0m4 0 2-2a4 4 0 0 1 6 6l-4 4a4 4 0 0 1-6 0" transform="translate(1 -1)"/>',
  edit: '<path d="m16 3 5 5-12 12-6 1 1-6ZM14 5l5 5"/>', award: '<circle cx="12" cy="8" r="5"/><path d="m8 12-2 10 6-3 6 3-2-10"/>',
  refresh: '<path d="M20 7a9 9 0 0 0-15-2L2 8m0-6v6h6M4 17a9 9 0 0 0 15 2l3-3m0 6v-6h-6"/>',
  external: '<path d="M14 3h7v7M10 14 21 3M21 14v5a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5"/>',
  bell: '<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10 21a2 2 0 0 0 4 0"/>'
};
const showIcon = name => `<svg class="icon" viewBox="0 0 24 24" aria-hidden="true">${paths[name] || paths.file}</svg>`;

let state = HaveServerState.createEmptyState(), route = location.hash || '#works', query = '', filter = 'all', sort = 'newest';
let editor = null, editorStep = 0, editorErrors = {}, dirty = false, saving = false, storageError = '', savedAt = '';
let questionIndex = 0, answerDraft = null, comparison = null, compareRequest = 0, toastTimer, fileChecking = false, conflictSnapshot = null;
// 검토자 · 최종 승인자 · 알림을 보는 사람은 모두 로그인한 사용자다(reload가 맞춘다). 1.1.0의 "역할 시연" 변수 이름을 그대로 둔다.
let reviewerActor = '', approverActor = '', notifUser = '', roleSubmitting = false;
let commandError = null;   // 마지막 runCommand의 오류(HaveApiError). 성공하면 null
let reviewDraft = null, revisionDraft = null, requestDraft = null;
const conditionsCache = new Map(), chainCache = new Map();
let verifyView = null, verifiedRoutes = new Set();

const getTimeText = value => value ? new Intl.DateTimeFormat('ko-KR', { year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false, timeZone: 'Asia/Seoul' }).format(new Date(value)).replace(/\. /g, '.').replace(/\.$/, '') + ' KST' : '';
const getChangedAt = work => work.events.at(-1)?.at || M.getLatestVersion(work).createdAt;
const getSizeText = bytes => !Number.isFinite(bytes) ? '—' : bytes < 1024 * 1024 ? (bytes / 1024).toFixed(1) + ' KB' : (bytes / (1024 * 1024)).toFixed(1) + ' MB';
const showBadge = (label, tone = 'neutral') => `<span class="badge ${tone}">${escapeHtml(label)}</span>`;
const showStatusBadge = version => { const s = M.getStatus(version); return showBadge(s.label, s.tone); };
const showLink = (hash, text, className = '', extra = '') => `<a href="${escapeHtml(hash)}" data-route="${escapeHtml(hash)}" class="${className}" ${extra}>${text}</a>`;
const getWorkRoute = (work, tab = 'overview') => `#work/${work.id}/${tab}`;
const showLogo = className => `<img class="${className}" src="icons/icon-128.png" alt="">`;
const showBrand = () => `<a class="brand" href="#works" data-route="#works" aria-label="HAVE 내 작업">${showLogo('brand-mark')}<span class="brand-name">HAVE</span></a>`;
const isRoleRoute = hash => /(?:^#(?:review-queue|approval-queue)$|\/(?:review|approval)(?:\/\d+)?$)/.test(hash);
const isAuthorWork = hash => hash.startsWith('#work/') && !isRoleRoute(hash);
/** 등록 마법사의 주소. '#new'는 새 작업, '#new/<작업 ID>'는 등록 이어서 하기 · 새 버전 등록 (묶음 1) */
const isEditorRoute = hash => hash === '#new' || hash.startsWith('#new/');
const getCurrentWork = () => M.getWork(state, route.split('/')[1]);
const getRoleActor = () => route.includes('approval') ? approverActor : reviewerActor;
const getCurrentUser = () => serverUser?.name || '';

function showToast(message) { $('#toast').textContent = message; $('#toast').classList.add('show'); clearTimeout(toastTimer); toastTimer = setTimeout(() => $('#toast').classList.remove('show'), 4500); }
function announce(message) { $('#announcer').textContent = message; }
function showHeading(title, description, action = '', eyebrow = '') { return `<div class="heading"><div>${eyebrow ? `<div class="eyebrow">${eyebrow}</div>` : ''}<h1 tabindex="-1">${escapeHtml(title)}</h1><p>${escapeHtml(description)}</p></div>${action}</div>`; }
function showNotice(title, text, tone = '', extra = '') { return `<div class="notice ${tone}">${showIcon('info')}<div><strong>${escapeHtml(title)}</strong>${text}${extra}</div></div>`; }
function showField(name, label, value, o = {}) {
  const e = (o.errors || {})[name];
  const attributes = `id="${name}" name="${name}" ${o.required === false ? '' : 'required'} ${e ? `aria-invalid="true" aria-describedby="${name}-error"` : ''} ${o.readonly ? 'readonly' : ''}`;
  return `<label class="field" for="${name}"><span>${label}${o.required === false ? ' <small class="reg-optional">선택</small>' : ' <small class="required">필수</small>'}</span>${o.multiline
    ? `<textarea ${attributes} maxlength="${o.max || 2000}" placeholder="${escapeHtml(o.placeholder || '')}">${escapeHtml(value || '')}</textarea>`
    : `<input type="text" ${attributes} value="${escapeHtml(value || '')}" maxlength="${o.max || 100}" placeholder="${escapeHtml(o.placeholder || '')}">`}${o.hint ? `<small class="muted" style="display:block;margin-top:8px">${escapeHtml(o.hint)}</small>` : ''}${e ? `<small id="${name}-error" class="field-error" role="alert" style="color:var(--color-danger);display:block;margin-top:8px">${escapeHtml(e)}</small>` : ''}</label>`;
}
function showContributions(version) {
  const c = version.contributions.map(x => `<li><b>${escapeHtml(M.STAGES[x.stage])} · ${escapeHtml(M.ACTOR_TYPES[x.actorType])}</b> ${escapeHtml(x.note)}</li>`).join('');
  const e = version.evidence.map(x => `<li><b>${escapeHtml(M.EVIDENCE_TYPES[x.type])}</b> ${escapeHtml(x.title)}${x.uri ? ` · <span class="mono small">${escapeHtml(x.uri)}</span>` : ''}${x.fileHash ? ` · <span class="mono small">${escapeHtml(x.fileHash.slice(0, 12))}…</span>` : ''}</li>`).join('');
  return `<div class="stack"><div><div class="detail-label">기여 기록</div><ul class="plain-list">${c}</ul></div>${e ? `<div><div class="detail-label">근거자료</div><ul class="plain-list">${e}</ul></div>` : ''}</div>`;
}
const viewHelpers = { escapeHtml, showIcon, showLink, showNotice, showBadge, getTimeText, getWorkRoute, showContributions };
function showFootnote() { return `<footer class="footnote">${showIcon('info')}<span>HAVE 서버에 연결됨 · 로그인한 계정의 작업을 보여 줍니다.</span></footer>`; }

// ── 배지·동기화 ───────────────────────────────────────────────
function setExtensionBadge() {
  if (!state?.works || !globalThis.chrome?.runtime?.sendMessage) return;
  try { chrome.runtime.sendMessage({ type: 'HAVE_BADGE_UPDATE', count: M.getWorks(getMyState(), '', 'attention').length }).catch(() => {}); } catch {}
}
function openCurrentRouteInTab() {
  const hash = route || '#works';
  if (globalThis.chrome?.runtime?.sendMessage) chrome.runtime.sendMessage({ type: 'HAVE_OPEN_TAB', hash }).catch(() => {});
  else window.open(location.href.split('#')[0] + hash, '_blank', 'noopener');
}

// ── 공통 틀 ──────────────────────────────────────────────────
/** 내가 작성자인 작업만 담은 state. "내 작업" · "내 확인 필요"가 쓴다(state.works에는 내가 검토자 · 최종 승인자인 작업도 들어 있다). */
function getMyState() {
  return { ...state, works: state.works.filter(w => w.ownerId === serverUser?.userId) };
}
function showNav() {
  const mine = getMyState();
  const attention = M.getWorks(mine, '', 'attention').length;
  const reviewCount = R.getPendingWorks(state, 'review', reviewerActor).length;
  const approvalCount = R.getPendingWorks(state, 'approval', approverActor).length;
  const unread = M.getUnreadCount(state, notifUser);
  return `<nav class="navigation" aria-label="주 메뉴">${[
    ['#works', 'grid', '내 작업', mine.works.length], ['#attention', 'clock', '내 확인 필요', attention], ['#notifications', 'bell', '알림', unread], ['#certificates', 'award', '승인 증명서', '']
  ].map(([hash, glyph, label, count]) => showNavLink(hash, glyph, label, count, route === hash || (hash === '#works' && isAuthorWork(route)))).join('')}<div class="nav-group-label">검토 · 승인</div>
  ${showNavLink('#review-queue', 'edit', '검토할 작업', reviewCount, route === '#review-queue' || /\/review$/.test(route))}
  ${showNavLink('#approval-queue', 'shield', '승인할 작업', approvalCount, route === '#approval-queue' || /\/approval(\/\d+)?$/.test(route))}</nav>`;
}
function showNavLink(hash, glyph, label, count, current) {
  return showLink(hash, `${showIcon(glyph)}${label}${count === '' ? '' : `<span class="count">${count}</span>`}`, `nav-link ${current ? 'active' : ''}`, current ? 'aria-current="page"' : '');
}
function showMobileDock() {
  return `<nav class="mobile-dock" aria-label="작업 메뉴">
    ${showLink('#works', showIcon('grid') + '내 작업', 'dock-link', route === '#works' || isAuthorWork(route) ? 'aria-current="page"' : '')}
    ${showLink('#notifications', showIcon('bell') + '알림', 'dock-link', route === '#notifications' ? 'aria-current="page"' : '')}
    ${showLink('#certificates', showIcon('award') + '증명서', 'dock-link', route === '#certificates' ? 'aria-current="page"' : '')}
    <button type="button" class="dock-link" data-action="menu" aria-haspopup="dialog">${showIcon('menu')}메뉴</button></nav>`;
}
function showShell(body, label = '내 작업') {
  const user = getCurrentUser();
  const role = isRoleRoute(route) ? (route.includes('approval') ? '최종 승인자' : '검토자') : serverUser?.email || '';
  const loadAlert = state.loadErrors?.length ? `일부 정보를 불러오지 못했어요 (${state.loadErrors.map(e => e.name).join(' · ')}). ${state.loadErrors[0].message}` : '';
  return `<div class="shell"><aside class="sidebar">${showBrand()}<div style="margin-top:48px"><div class="side-label">작업 공간</div>${showNav()}</div><div class="sidebar-bottom"><button class="side-guide" data-action="guide">${showIcon('book')}HAVE 사용 가이드${showIcon('chevron')}</button><div class="side-footer">HAVE · EXTENSION 1.2</div></div></aside>
  <div class="content-shell"><header class="topbar"><button class="btn icon-only mobile-menu" data-action="menu" aria-label="주 메뉴 열기" aria-haspopup="dialog">${showIcon('menu')}</button><div class="breadcrumb"><span>HAVE</span>${showIcon('chevron')}<strong>${escapeHtml(label)}</strong></div>
  <div class="top-actions"><button type="button" class="btn icon-only ext-popout-btn" data-action="open-tab" title="새 탭에서 크게 보기" aria-label="새 탭에서 크게 보기">${showIcon('external')}</button><button type="button" class="btn icon-only" data-action="reload" title="서버에서 다시 불러오기" aria-label="서버에서 다시 불러오기">${showIcon('refresh')}</button><span class="demo-tag">SERVER</span><div class="profile"><span class="avatar">${escapeHtml(user[0] || '?')}</span><span>${escapeHtml(user)}<small>${role}</small></span></div></div></header>
  ${showServerAccount()}${storageError || loadAlert ? `<div role="alert" class="storage-alert">${escapeHtml(storageError || loadAlert)} <button class="btn" data-action="reload">다시 불러오기</button></div>` : ''}<main id="main" class="main">${body}${showFootnote()}</main></div>${showMobileDock()}</div>`;
}

// ── 화면 그리기 ───────────────────────────────────────────────
function render(focus = false) {
  if (!state) return;
  try { showRoute(focus); }
  catch (error) {
    // 한 화면의 오류가 전체를 비우지 않게 한다. 어느 화면에서 났는지 볼 수 있도록 문장을 그대로 보여 준다.
    console.error(error);
    $('#app').innerHTML = showShell(showHeading('화면을 그리지 못했어요', route) + showNotice('오류', escapeHtml(error.message), 'error', '<div class="space-top"><button class="btn" data-action="reload">다시 불러오기</button></div>'));
  }
}
function showRoute(focus) {
  const parts = route.split('/');
  if (!isCServerRoute(route)) clearCServerRoute();
  if (route === '#login') {
    if (!focus && $('#login-form')) return;
    $('#app').innerHTML = showLogin();
  } else if (route.startsWith('#verify/')) $('#app').innerHTML = showVerify(parts[1]);
  else if (isCServerRoute(route)) $('#app').innerHTML = showCServerRoute(route, focus);
  else if (isEditorRoute(route)) $('#app').innerHTML = showShell(showEditor(), '작업 등록');
  else if (route === '#certificates') $('#app').innerHTML = showShell(showCertificates(), '승인 증명서');
  else if (route === '#notifications') $('#app').innerHTML = showShell(showNotifications(), '알림');
  else if (route === '#review-queue' || route === '#approval-queue') $('#app').innerHTML = showRoleScreen(route === '#review-queue' ? 'review' : 'approval');
  else if (route.startsWith('#work/')) {
    const work = getCurrentWork(), tab = parts[2] || 'overview';
    if (!work) $('#app').innerHTML = showShell(showHeading('작업을 찾을 수 없어요', '내 작업 목록에서 다시 선택해 주세요.') + showLink('#works', '내 작업으로', 'btn'));
    else if (tab === 'review' || tab === 'approval') $('#app').innerHTML = showRoleScreen(tab, work, parts[3]);
    else {
      const labels = { overview: '작업 상세', challenge: '이해 확인', certificate: '증명서', history: '버전 · 이력', revise: '수정본 재제출', request: '검토 다시 요청' };
      const content = { challenge: () => showChallenge(work), certificate: () => showCertificate(work, parts[3]), history: () => showHistory(work), revise: () => showRevise(work), request: () => showRequestAgain(work) }[tab]?.() ?? showOverview(work);
      const tabs = ['overview', 'challenge', 'certificate', 'history'].includes(tab) ? showDetailTabs(work, tab) : '';
      $('#app').innerHTML = showShell(showHeading(labels[tab] || '작업 상세', work.title, showLink(tab === 'revise' || tab === 'request' ? getWorkRoute(work) : '#works', tab === 'revise' || tab === 'request' ? '작업으로' : '목록으로', 'btn')) + showContext(work) + tabs + content, labels[tab]);
    }
  } else $('#app').innerHTML = showShell(showWorkList(), route === '#attention' ? '내 확인 필요' : '내 작업');
  document.title = 'HAVE · ' + ($('#app h1')?.textContent || '내 작업');
  if (focus) { $('#main h1')?.focus(); window.scrollTo(0, 0); }
}

async function confirmDialog(title, text, confirmLabel = '이동하기', cancelLabel = '계속 작성') {
  const dialog = $('#dialog'), previous = document.activeElement;
  dialog.className = ''; dialog.returnValue = '';
  dialog.innerHTML = `<form method="dialog"><div class="dialog-head"><h2 id="dialog-title">${escapeHtml(title)}</h2><button class="btn icon-only" value="cancel" aria-label="닫기">${showIcon('close')}</button></div><div class="dialog-body"><p style="white-space:pre-line">${escapeHtml(text)}</p></div><div class="dialog-actions"><button class="btn" value="cancel" autofocus>${escapeHtml(cancelLabel)}</button><button class="btn primary" value="confirm">${escapeHtml(confirmLabel)}</button></div></form>`;
  dialog.showModal();
  return new Promise(resolve => dialog.addEventListener('close', () => { previous?.isConnected && previous.focus(); resolve(dialog.returnValue === 'confirm'); }, { once: true }));
}
async function promptDialog(title, text, label, confirmLabel) {
  const dialog = $('#dialog'), previous = document.activeElement;
  dialog.className = ''; dialog.returnValue = '';
  dialog.innerHTML = `<form method="dialog"><div class="dialog-head"><h2 id="dialog-title">${escapeHtml(title)}</h2><button class="btn icon-only" value="cancel" aria-label="닫기">${showIcon('close')}</button></div><div class="dialog-body"><p>${escapeHtml(text)}</p><label class="field"><span>${escapeHtml(label)}</span><textarea id="prompt-value" maxlength="500"></textarea></label></div><div class="dialog-actions"><button class="btn" value="cancel">취소</button><button class="btn primary" value="confirm">${escapeHtml(confirmLabel)}</button></div></form>`;
  dialog.showModal(); $('#prompt-value').focus();
  return new Promise(resolve => dialog.addEventListener('close', () => { const v = $('#prompt-value')?.value || ''; previous?.isConnected && previous.focus(); resolve(dialog.returnValue === 'confirm' ? v : null); }, { once: true }));
}
async function go(hash, skipGuard = false) {
  if (saving || fileChecking || roleSubmitting) { showToast('처리가 끝난 뒤 이동해 주세요.'); return; }
  if (dirty && !skipGuard && !(await confirmDialog('저장하지 않은 내용이 있어요', '이동하면 마지막 저장 이후의 입력은 사라져요. 계속 이동할까요?'))) return;
  dirty = false; storageError = ''; savedAt = ''; compareRequest++; comparison = null; conflictSnapshot = null; editorErrors = {};
  if (hash !== route || !isEditorRoute(hash)) { editor = null; editorStep = 0; }
  answerDraft = null; questionIndex = 0; reviewDraft = null; revisionDraft = null; requestDraft = null; verifyView = null;
  route = hash;
  if (hash === '#attention') filter = 'attention'; else if (hash === '#works') filter = 'all';
  history.pushState(null, '', hash);
  // 화면을 옮길 때마다 서버에서 다시 불러온다(다른 사람이 그사이 바꾼 상태를 보기 위해). 로그인 전이면 그리기만 한다.
  if (serverUser && hash !== '#login') await reload(true); else render(true);
}

// ── 서버 연동 (2단계 기반) ─────────────────────────────────────
/** 서버에서 state를 다시 만들고 화면을 다시 그린다. 실패하면 이전 state를 두고 오류를 알린다. */
async function reload(focus = false) {
  if (!serverUser) { render(focus); return false; }
  const user = serverUser;
  try {
    const next = await HaveServerState.load(user);
    if (serverUser !== user) return false;      // 불러오는 사이에 로그아웃 · 계정 전환
    state = next; storageError = '';
    reviewerActor = approverActor = notifUser = user.name;
  } catch (error) {
    if (error?.status === 401) return false;    // HaveApi가 로그인 화면으로 보낸다
    storageError = `서버에서 불러오지 못했어요. ${error?.message || ''}`;
    announce(storageError);
  }
  render(focus); setExtensionBadge();
  return !storageError;
}

/**
 * 서버 명령을 보내고 화면을 다시 불러온다. 화면 파일의 버튼 · 양식 처리가 쓴다.
 *   run: API를 부르는 함수(Promise). 예) () => HaveReviewApi.cancelRequest(requestId, { reason })
 *   message: 성공했을 때 보여 줄 토스트, form: 오류를 보여 줄 양식(그 안의 .review-error · .form-error 자리. 없으면 토스트)
 * 성공하면 run()의 결과(없으면 true)를 돌려준다. 실패하면 false이고 commandError에 HaveApiError(status · code · message · fields)가 남는다.
 * 409 · 404(그사이 상태가 바뀜)면 최신 상태를 다시 그린 뒤 문장을 토스트로 보여 준다.
 */
async function runCommand(run, { message = '', form = null } = {}) {
  if (saving) return false;
  saving = true; commandError = null; announce('처리하는 중');
  let result;
  try { result = await run(); }
  catch (error) {
    saving = false; commandError = error;
    const text = error?.message || '요청을 처리하지 못했어요.';
    if (error?.status === 401) return false;
    if (error?.status === 409 || error?.status === 404) { await reload(); showToast(text); }
    else {
      const box = form?.querySelector('.review-error, .form-error');
      if (box) { box.textContent = text; box.hidden = false; box.focus?.(); } else showToast(text);
    }
    announce(text);
    return false;
  }
  saving = false; dirty = false;
  await reload();
  if (message) showToast(message);
  announce(message || '처리 완료');
  return result ?? true;
}

/** 1.1.0의 로컬 저장 자리. 서버 방식에서는 쓰지 않는다 — 아직 서버에 연결하지 않은 버튼이 부르면 알려 주기만 한다. */
async function persist() {
  const text = '이 기능은 아직 서버에 연결되지 않았어요.';
  showToast(text); announce(text);
  return false;
}

function showGuide(menu = false) {
  const dialog = $('#dialog'), previous = document.activeElement;
  dialog.className = menu ? 'menu-dialog' : '';
  dialog.innerHTML = `<div class="dialog-head"><h2 id="dialog-title">${menu ? 'HAVE 메뉴' : 'HAVE 사용 가이드'}</h2><button class="btn icon-only" data-action="close-dialog" aria-label="닫기">${showIcon('close')}</button></div><div class="dialog-body">${menu ? showNav() + `<button class="btn" data-action="open-tab">${showIcon('external')}새 탭에서 크게 보기</button>` : `<ol>
    <li><b>작업 등록</b>PDF → AI 사용 신고 → 기여 기록·근거자료 → 위험 분석 → 검토 요청(검토자·최종 승인자 지정) 순서로 입력해요.</li>
    <li><b>이해 확인</b>위험 등급에 따라 1~3문항이 배정돼요. 답변과 확신 정도를 입력하고 제출해요. 검토 시작 전에는 요청을 취소할 수 있어요.</li>
    <li><b>검토</b>검토자는 ‘검토 시작’으로 파일 해시를 대조한 뒤 점수·근거·체크리스트·보완 요청을 입력해요.</li>
    <li><b>수정본 재제출</b>피드백마다 반영 여부와 답변을 적고 새 파일을 올리면 다음 버전이 바로 검토 대기가 돼요.</li>
    <li><b>최종 승인 · 반려 · 철회</b>최종 승인자가 승인하면 증명서가 자동 발급돼요. 승인 뒤에도 철회할 수 있어요.</li>
    <li><b>공유와 검증</b>증명서 탭에서 공유 링크를 만들면, 받은 사람이 승인 효력과 파일 일치를 확인해요.</li></ol>`}</div>`;
  dialog.showModal(); dialog.addEventListener('close', () => previous?.isConnected && previous.focus(), { once: true });
}
function download(data, name, type = 'application/pdf') {
  const url = URL.createObjectURL(new Blob([data], { type })), a = document.createElement('a');
  a.href = url; a.download = name; a.click(); setTimeout(() => URL.revokeObjectURL(url), 5000);
}
/** 결과물 PDF를 서버에서 받아 새 탭에 연다 (docs/api.md 4.8, 묶음 1) */
async function openPdf(version) {
  announce('파일을 불러오는 중');
  const { blob } = await HaveWorkApi.getVersionFile(version.versionId);
  const url = URL.createObjectURL(new Blob([blob], { type: 'application/pdf' }));
  const a = document.createElement('a'); a.href = url; a.target = '_blank'; a.rel = 'noopener noreferrer'; a.click();
  setTimeout(() => URL.revokeObjectURL(url), 60000);
}
async function copy(text) {
  try { await navigator.clipboard.writeText(text); showToast('복사했어요.'); }
  catch { showToast('복사하지 못했어요. 주소를 직접 선택해 복사해 주세요.'); }
}
async function readPdf(file) {
  if (file.size > core.MAX_PDF_BYTES) throw new Error('20 MB 이하의 PDF를 선택해 주세요.');
  return M.prepareFile(file.name, new Uint8Array(await file.arrayBuffer()));
}

// ── 이벤트 배분 ───────────────────────────────────────────────
// 화면별 처리는 screens/*.js가 addAction · addHandler로 등록한다. 여기서는 등록된 순서대로 불러 주기만 한다.
// match는 반드시 동기 함수다. 일치하지 않는 처리기에서는 await하지 않으므로, 일치한 처리기의 event.preventDefault()가 제때 불린다.
const handlers = { click: [], action: [], input: [], change: [], drop: [], submit: [] };
/** 화면 파일이 이벤트 처리기를 등록한다. match(event)가 참이면 run(event)를 부른다. */
function addHandler(type, match, run) { handlers[type].push({ match, run }); }
/** data-action 버튼의 처리기를 등록한다. names는 이름 하나 또는 배열. run(button, work, action) */
function addAction(names, run) { const list = [].concat(names); handlers.action.push({ match: action => list.includes(action), run }); }
/** 접두사로 시작하는 data-action의 처리기를 등록한다. */
function addActionPrefix(prefix, run) { handlers.action.push({ match: action => action.startsWith(prefix), run }); }

// 틀에 속한 공통 버튼
addAction(['guide', 'menu'], async (button, work, action) => { showGuide(action === 'menu'); });
addAction('close-dialog', async (button, work, action) => { $('#dialog').close(); });
addAction('open-tab', async (button, work, action) => { if ($('#dialog').open) $('#dialog').close(); openCurrentRouteInTab(); });
addAction('copy-text', async (button, work, action) => { await copy(button.dataset.text); });
addAction('reload', async (button, work, action) => { if ($('#dialog').open) $('#dialog').close(); if (await reload()) showToast('서버에서 다시 불러왔어요.'); });

document.addEventListener('click', async event => {
  if (event.target.closest('.skip-link')) { event.preventDefault(); $('#main')?.setAttribute('tabindex', '-1'); $('#main')?.focus(); return; }
  const routeLink = event.target.closest('[data-route]'), button = event.target.closest('[data-action]');
  if (routeLink) { event.preventDefault(); if (roleSubmitting) return; if ($('#dialog').open) $('#dialog').close(); await go(routeLink.dataset.route); return; }
  for (const h of handlers.click) if (h.match(event)) { await h.run(event); return; }
  if (!button || button.disabled) return;
  const action = button.dataset.action, work = getCurrentWork();
  try {
    for (const h of handlers.action) if (h.match(action)) await h.run(button, work, action);
  } catch (error) { showToast(error.message); }
});

document.addEventListener('input', event => { for (const h of handlers.input) if (h.match(event)) h.run(event); });

document.addEventListener('change', async event => { for (const h of handlers.change) if (h.match(event)) await h.run(event); });
document.addEventListener('dragover', event => { if (event.target.closest('.upload-drop, .proof-drop')) event.preventDefault(); });
document.addEventListener('drop', async event => { for (const h of handlers.drop) if (h.match(event)) await h.run(event); });

document.addEventListener('submit', async event => { for (const h of handlers.submit) if (h.match(event)) { await h.run(event); return; } });
document.addEventListener('keydown', event => {
  const tab = event.target.closest('[role="tab"]');
  if (!tab || !['ArrowRight', 'ArrowLeft', 'Home', 'End'].includes(event.key)) return;
  const tabs = [...tab.closest('[role="tablist"]').querySelectorAll('[role="tab"]')], index = tabs.indexOf(tab);
  const next = event.key === 'Home' ? 0 : event.key === 'End' ? tabs.length - 1 : (index + (event.key === 'ArrowRight' ? 1 : -1) + tabs.length) % tabs.length;
  event.preventDefault(); tabs[next].click();
});
window.addEventListener('beforeunload', event => { if (dirty || saving || fileChecking) { event.preventDefault(); event.returnValue = ''; } });
window.addEventListener('popstate', async () => {
  const next = location.hash || '#works';
  if (next === route) return;
  if (next === '#login') {
    showLoginRoute('로그인이 필요해요.');
    return;
  }
  history.replaceState(null, '', route);
  await go(next);
});

async function init() {
  try {
    if (!crypto.subtle) throw new Error('파일 해시 계산을 위해 Chrome에서 다시 열어 주세요.');
    await restoreLogin();
    if (route === '#attention') filter = 'attention';
    if (serverUser) await reload(); else render();
  } catch (error) {
    $('#app').innerHTML = `<main id="main" class="loading-screen"><h1>작업을 불러올 수 없어요</h1><p>${escapeHtml(error.message)}</p><button class="btn primary" id="retry-load">다시 불러오기</button></main>`;
    $('#retry-load').onclick = () => location.reload();
  }
}
