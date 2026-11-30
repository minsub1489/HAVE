'use strict';
/* HAVE 팝업 — 지금 할 일, 알림, 측면 패널·전체 탭 열기
   묶음 7(1130): 서버 방식. 로그인한 사용자의 작업을 서버에서 불러온다. 로그인 전이면 로그인 안내를 보여 준다. */
const M = HaveModel;
const R = HaveReviewModel;
const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
let currentWindowId = null;
function openTab(hash = '#works') { chrome.runtime.sendMessage({ type: 'HAVE_OPEN_TAB', hash }, () => window.close()); }
function openSidePanel() {
  if (!chrome.sidePanel?.open || currentWindowId == null) { openTab('#works'); return; }
  chrome.sidePanel.open({ windowId: currentWindowId }).then(() => window.close()).catch(() => openTab('#works'));
}
function getNextHash(work) {
  const v = M.getLatestVersion(work);
  if (v.status === 'SUBMITTED' && !v.request && !v.canceledRequests.length) return '#new/' + work.id;   // 등록을 이어서 하기
  return `#work/${work.id}/${{ CHALLENGE_PENDING: 'challenge', REVISION_REQUIRED: 'revise', SUBMITTED: 'request' }[v.status] || 'overview'}`;
}
const setBadge = count => chrome.runtime.sendMessage({ type: 'HAVE_BADGE_UPDATE', count }).catch(() => {});
const showItem = (hash, title, meta, label, tone = '') => `<li><button type="button" class="item-btn" data-hash="${escapeHtml(hash)}"><div style="min-width:0"><div class="item-title">${escapeHtml(title)}</div><div class="item-meta">${escapeHtml(meta)}</div></div><span class="badge ${tone}">${escapeHtml(label)}</span></button></li>`;

function showPopup(state, user) {
  const mine = { ...state, works: state.works.filter(w => w.ownerId === user.userId) };
  const attention = M.getWorks(mine, '', 'attention');
  const counts = { all: mine.works.length, ongoing: M.getWorks(mine, '', 'ongoing').length, approved: M.getWorks(mine, '', 'approved').length };
  const reviews = R.getPendingWorks(state, 'review', user.name), approvals = R.getPendingWorks(state, 'approval', user.name);
  const pending = state.pendingWorks.filter(w => w.ownerId === user.userId);
  const unread = M.getUnreadCount(state, user.name), todo = R.getTodoCount(state, user);
  setBadge(todo);
  const getMeta = work => { const v = M.getLatestVersion(work); return `v${v.n}${v.request ? ' · 검토자 ' + v.request.reviewer : ''}`; };
  const items = [
    ...(state.draft && !state.draft.saved?.workId ? [showItem('#new', state.draft.title || '제목 없는 작업', '임시 저장된 작업 이어서 작성', '작성 중')] : []),
    ...pending.map(work => showItem('#new/' + work.id, work.title, '등록을 이어서 하기', M.STATUS.DRAFT.label)),
    ...attention.map(work => { const s = M.getStatus(M.getLatestVersion(work)); return showItem(getNextHash(work), work.title, getMeta(work), s.label, s.tone); }),
    ...reviews.map(work => { const s = M.getStatus(M.getLatestVersion(work)); return showItem(`#work/${work.id}/review`, work.title, `v${M.getLatestVersion(work).n} · 작성자 ${work.owner}`, s.label, s.tone); }),
    ...approvals.map(work => showItem(`#work/${work.id}/approval`, work.title, `v${M.getLatestVersion(work).n} · 작성자 ${work.owner}`, M.STATUS.APPROVAL_PENDING.label, M.STATUS.APPROVAL_PENDING.tone))
  ];
  document.getElementById('popup-app').innerHTML = `
    <div class="metrics-grid">
      <button type="button" class="metric-card" data-hash="#works"><div class="metric-label">전체 작업</div><div class="metric-val">${counts.all}<span>건</span></div></button>
      <button type="button" class="metric-card" data-hash="#attention"><div class="metric-label">내 확인 필요</div><div class="metric-val">${attention.length}<span>건</span></div></button>
      <button type="button" class="metric-card" data-hash="#works"><div class="metric-label">검토 진행 중</div><div class="metric-val">${counts.ongoing}<span>건</span></div></button>
      <button type="button" class="metric-card" data-hash="#notifications"><div class="metric-label">읽지 않은 알림</div><div class="metric-val">${unread}<span>건</span></div></button>
    </div>
    <section class="section-card" aria-label="지금 할 일"><div class="section-card-head"><span>지금 할 일</span><span>${todo}건</span></div>
      ${items.length ? `<ul class="item-list">${items.slice(0, 4).join('')}</ul>` : '<div class="empty-note">지금 확인이 필요한 작업이 없어요.</div>'}</section>
    <div class="actions-stack"><button type="button" class="btn primary" id="btn-new-work">+ 새 작업 등록</button>
      <div class="actions-row"><button type="button" class="btn" id="btn-full-tab">새 탭에서 열기</button><button type="button" class="btn" id="btn-side-panel">사이드 패널</button></div></div>
    <div class="quick-links"><button type="button" class="quick-link" data-hash="#certificates">증명서 ${counts.approved}</button><button type="button" class="quick-link" data-hash="#review-queue">검토 ${reviews.length}</button><button type="button" class="quick-link" data-hash="#approval-queue">승인 ${approvals.length}</button></div>
    <p class="popup-footer">HAVE 서버에 연결됨 · ${escapeHtml(user.name)}</p>`;
}

/** 로그인 전이거나 세션이 끝났을 때 */
function showLoginGuide() {
  setBadge(0);
  document.getElementById('popup-app').innerHTML = `<div class="empty-note">로그인하면 내 작업과 알림을 볼 수 있어요.</div>
    <div class="actions-stack"><button type="button" class="btn primary" id="btn-login">로그인</button><div class="actions-row"><button type="button" class="btn" id="btn-side-panel">사이드 패널</button></div></div>`;
}

document.addEventListener('click', event => {
  const target = event.target.closest('[data-hash]');
  if (target) { openTab(target.dataset.hash); return; }
  if (event.target.closest('#btn-open-tab') || event.target.closest('#btn-full-tab') || event.target.closest('#btn-login')) { openTab('#works'); return; }
  if (event.target.closest('#btn-new-work')) { openTab('#new'); return; }
  if (event.target.closest('#btn-side-panel')) openSidePanel();
});
async function initPopup() {
  try { if (chrome.windows?.getCurrent) currentWindowId = (await chrome.windows.getCurrent())?.id ?? null; } catch {}
  try {
    const user = await HaveAuthApi.getCurrentUser();
    if (!user) { showLoginGuide(); return; }
    showPopup(await HaveServerState.load(user), user);
  } catch (error) {
    if (error?.status === 401) { showLoginGuide(); return; }
    document.getElementById('popup-app').innerHTML = `<div class="error-box">${escapeHtml(error?.message || '작업을 불러오지 못했습니다.')}</div><button type="button" class="btn primary" id="btn-full-tab">전체 화면으로 열기</button>`;
  }
}
initPopup();
