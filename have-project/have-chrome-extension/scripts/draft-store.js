/* HAVE 등록 마법사의 임시 저장 — 서버에 초안 주소가 없어 브라우저(chrome.storage.local)에 사용자별로 둔다 (2단계 결정 15, 묶음 1)
   파일(결과물 PDF · 파일 근거)은 저장하지 않는다. 이어서 쓸 때 다시 고른다. */
(function (root, createDraftStore) {
  if (typeof module === 'object' && module.exports) module.exports = createDraftStore;
  else root.HaveDraftStore = createDraftStore(root.chrome?.storage?.local, root.HaveServerState);
})(globalThis, function createDraftStore(storage, serverState) {
  'use strict';

  const getKey = userId => `have.draft.${userId}`;

  /** 양식에서 저장할 것만 고른다. 이미 서버에 올린 파일 근거(evidenceId가 있음)는 다시 고를 필요가 없어 해시를 남긴다 */
  function getDraftBody(form, savedAt) {
    return {
      ...form, file: null, savedAt,
      evidence: (form.evidence || []).map(({ file, ...row }) =>
        row.type === 'SUPPORT_FILE' && !row.evidenceId ? { ...row, fileName: '', fileHash: '' } : row)
    };
  }

  async function getDraft(userId) {
    if (!storage) return null;
    const key = getKey(userId);
    return (await storage.get(key))[key] || null;
  }

  /** 저장한 초안을 돌려준다 */
  async function setDraft(userId, form, savedAt = new Date().toISOString()) {
    if (!storage) throw new Error('이 브라우저에는 임시 저장할 수 없어요.');
    const draft = getDraftBody(form, savedAt);
    await storage.set({ [getKey(userId)]: draft });
    return draft;
  }

  async function clearDraft(userId) {
    await storage?.remove(getKey(userId));
  }

  // 서버 상태를 다시 만들 때마다 state.draft를 채운다
  serverState?.addLoader('draft', 5, async (state, user) => { state.draft = await getDraft(user.userId); });

  return { getDraft, setDraft, clearDraft, getDraftBody };
});
