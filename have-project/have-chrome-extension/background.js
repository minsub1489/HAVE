'use strict';
importScripts('scripts/core.js', 'scripts/model.js', 'scripts/review-model.js', 'scripts/api/api-client.js', 'scripts/api/server-state.js',
  'scripts/api/auth-api.js', 'scripts/api/work-api.js', 'scripts/api/review-api.js');
/* HAVE 서비스 워커 — 확장 프로그램 아이콘의 배지(지금 할 일의 수)와 전체 탭 열기
   묶음 7(1130): 배지를 서버 데이터로 센다. 화면과 팝업은 불러올 때마다 HAVE_BADGE_UPDATE로 알려 준다. */

/** 로그인한 사용자의 할 일 수. 로그인 전이면 0, 서버에 연결하지 못하면 null(배지를 그대로 둔다) */
async function getTodoCount() {
  try {
    const user = await HaveAuthApi.getCurrentUser();
    return user ? HaveReviewModel.getTodoCount(await HaveServerState.load(user), user) : 0;
  } catch (error) {
    return error?.status === 401 ? 0 : null;
  }
}
async function setBadge(count) {
  const n = Number(count);
  await chrome.action.setBadgeBackgroundColor({ color: '#0F766E' });
  await chrome.action.setBadgeText({ text: Number.isFinite(n) && n > 0 ? String(n) : '' });
}
async function refreshBadge() { const count = await getTodoCount(); if (count !== null) await setBadge(count); }
async function openAppTab(hash = '#works') {
  const targetUrl = chrome.runtime.getURL('app.html') + (hash.startsWith('#') ? hash : '#' + hash);
  const baseUrl = chrome.runtime.getURL('app.html');
  if (typeof chrome.runtime.getContexts === 'function') {
    const contexts = await chrome.runtime.getContexts({ contextTypes: ['TAB'] });
    const existing = contexts.find(ctx => typeof ctx.documentUrl === 'string' && ctx.documentUrl.startsWith(baseUrl) && ctx.tabId > 0);
    if (existing) {
      await chrome.tabs.update(existing.tabId, { url: targetUrl, active: true });
      if (existing.windowId > 0) await chrome.windows.update(existing.windowId, { focused: true });
      return;
    }
  }
  await chrome.tabs.create({ url: targetUrl });
}
chrome.runtime.onInstalled.addListener(() => { refreshBadge(); });
chrome.runtime.onStartup.addListener(() => { refreshBadge(); });
chrome.runtime.onMessage.addListener((message, _sender, sendResponse) => {
  if (!message || typeof message !== 'object') return false;
  if (message.type === 'HAVE_BADGE_UPDATE') { setBadge(message.count).then(() => sendResponse({ ok: true })).catch(() => sendResponse({ ok: false })); return true; }
  if (message.type === 'HAVE_OPEN_TAB') {
    openAppTab(message.hash || '#works').then(() => sendResponse({ ok: true })).catch(err => sendResponse({ ok: false, error: err?.message || '탭을 열 수 없습니다.' }));
    return true;
  }
  return false;
});
