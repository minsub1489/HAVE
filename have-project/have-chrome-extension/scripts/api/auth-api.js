/* D10 로그인과 세션 확인. 담당: D */
(function (root, createAuthApi) {
  if (typeof module === 'object' && module.exports) {
    module.exports = createAuthApi;
  } else {
    root.HaveAuthApi = createAuthApi(root.HaveApi, root.HaveApiError, root.HaveServerState);
  }
})(globalThis, function createAuthApi(api, ApiError, serverState) {
  'use strict';

  function invalidResponse() {
    return new ApiError(0, 'INVALID_RESPONSE', '서버의 로그인 응답을 확인할 수 없어요.');
  }

  function sessionChanged() {
    return new ApiError(0, 'SESSION_CHANGED', '로그인 상태가 바뀌었어요. 다시 확인해 주세요.');
  }

  async function getUserForSession(token) {
    const user = await api.requestForSession('GET', '/api/auth/me', token);
    if (!Number.isSafeInteger(user?.userId) || user.userId < 1 ||
        typeof user.name !== 'string' || !user.name.trim() ||
        typeof user.email !== 'string' || !user.email.trim()) {
      throw invalidResponse();
    }
    if (!(await api.setSession({ token, userId: user.userId }, token))) throw sessionChanged();
    return user;
  }

  async function login({ email, password }) {
    const previous = await api.getSession();
    const response = await api.request('POST', '/api/auth/login', { body: { email, password } });
    const token = response?.token;
    if (typeof token !== 'string' || !token) throw invalidResponse();
    if (!(await api.setSession({ token }, previous?.token ?? null))) throw sessionChanged();

    try {
      return await getUserForSession(token);
    } catch (error) {
      await api.clearSession(token);
      throw error;
    }
  }

  async function getCurrentUser() {
    const session = await api.getSession();
    return session ? getUserForSession(session.token) : null;
  }

  async function logout() {
    const session = await api.getSession();
    if (!session) return;
    try {
      await api.requestForSession('POST', '/api/auth/logout', session.token);
    } finally {
      // 서버의 로그아웃은 무상태이므로 오프라인에서도 이 토큰을 제거한다.
      await api.clearSession(session.token);
    }
  }

  /** 검토자 · 최종 승인자를 고르는 목록 (docs/api.md 3.4). 본인은 빠져 있다. 2단계 기반 */
  function getUsers(keyword = '') {
    return api.request('GET', '/api/users' + api.getQuery({ keyword }));
  }

  // 서버 상태: 검토자 · 최종 승인자를 고를 사람들 (state.users, 묶음 1)
  serverState?.addLoader('users', 8, async state => { state.users = await getUsers(); });

  return { login, getCurrentUser, logout, getUsers };
});
