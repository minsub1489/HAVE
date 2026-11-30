/* HAVE 서버 상태 — 서버 응답으로 화면 상태(state)를 만든다. 2단계 기반(11/30). 담당: D(틀)
   화면을 그리는 코드는 1.1.0 그대로 state를 읽는다. 그래서 state의 모양도 1.1.0과 같다(읽어주세요.md의 "서버 상태" 표).
   슬라이스(작업 · 검토 · 승인 · 증명서 · 이력 · 알림)마다 담당자의 API 모듈이 로더를 등록하고, load()가 순서대로 부른다. */
(function (root, createServerState) {
  if (typeof module === 'object' && module.exports) module.exports = createServerState;
  else root.HaveServerState = createServerState();
})(globalThis, function createServerState() {
  'use strict';

  const loaders = [];

  /** 슬라이스 로더를 등록한다. order가 작은 것부터 부른다. load(state, user) → Promise. required면 실패가 load() 전체의 실패가 된다. */
  function addLoader(name, order, load, required = false) {
    loaders.push({ name, order, load, required });
    loaders.sort((a, b) => a.order - b.order);
  }

  /** 서버에서 아무것도 불러오지 않은 상태. 로그인 화면과 첫 그리기에 쓴다 */
  function createEmptyState() {
    return { schema: 2, server: true, works: [], pendingWorks: [], draft: null, users: [], notifications: [], demo: {}, loadErrors: [] };
  }

  /**
   * 로그인한 사용자(user: { userId, name, email })의 state를 만든다.
   * 필수 로더(작업)가 실패하면 그 오류를 던진다. 그 밖의 로더가 실패하면 state.loadErrors에 적고 계속한다(401은 던진다).
   */
  async function load(user) {
    const state = createEmptyState();
    for (const loader of loaders) {
      try {
        await loader.load(state, user);
      } catch (error) {
        if (loader.required || error?.status === 401) throw error;
        state.loadErrors.push({ name: loader.name, message: error?.message || String(error) });
      }
    }
    return state;
  }

  /** 모든 작업의 모든 버전에 run(version, work)을 함께 부른다(슬라이스 로더가 쓴다) */
  function forEachVersion(state, run) {
    return Promise.all(state.works.flatMap(work => work.versions.map(version => run(version, work))));
  }

  /** 없는 대상(404)은 null로 본다. 조회 API가 "아직 없음"을 404로 알릴 때 쓴다 */
  async function getOrNull(promise) {
    try {
      return await promise;
    } catch (error) {
      if (error?.status === 404) return null;
      throw error;
    }
  }

  return { addLoader, createEmptyState, load, forEachVersion, getOrNull, getLoaderNames: () => loaders.map(l => l.name) };
});
