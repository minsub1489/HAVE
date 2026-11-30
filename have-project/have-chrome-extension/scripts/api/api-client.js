(function (root, createApiClient) {
  if (typeof module === 'object' && module.exports) {
    module.exports = createApiClient;
  } else {
    const { HaveApi, HaveApiError } = createApiClient(root);
    root.HaveApi = HaveApi;
    root.HaveApiError = HaveApiError;
  }
})(globalThis, function createApiClient(root) {
  'use strict';

  const SERVER_ORIGIN = 'http://localhost:8080';
  const SESSION_KEY = 'have.session';

  class HaveApiError extends Error {
    constructor(status, code, message, fields = {}) {
      super(message);
      this.name = 'HaveApiError';
      this.status = status;
      this.code = code;
      this.fields = fields;
    }
  }

  function getValidSession(value) {
    if (typeof value?.token !== 'string' || !/^[A-Za-z0-9._~+\/-]+=*$/.test(value.token)) return null;
    const userId = value.userId ?? null;
    if (userId !== null && (!Number.isSafeInteger(userId) || userId < 1)) return null;
    return { token: value.token, userId };
  }

  class SessionStore {
    constructor(storage, locks) {
      this.storage = storage;
      this.locks = locks;
    }

    async getSession() {
      if (!this.storage) return null;
      const values = await this.storage.get(SESSION_KEY);
      return getValidSession(values[SESSION_KEY]);
    }

    async setSession(session, expectedToken) {
      const valid = getValidSession(session);
      if (!valid) throw new HaveApiError(0, 'INVALID_SESSION', '로그인 정보를 확인해 주세요.');
      if (!this.storage) throw new HaveApiError(0, 'SESSION_STORAGE_ERROR', '로그인 정보를 저장할 수 없어요.');
      return this.withLock(async () => {
        if (expectedToken !== undefined && ((await this.getSession())?.token ?? null) !== expectedToken) return false;
        await this.storage.set({ [SESSION_KEY]: valid });
        return true;
      });
    }

    async clearSession() {
      await this.withLock(() => this.storage?.remove(SESSION_KEY));
    }

    clearSessionIfCurrent(token) {
      // 측면 패널과 서비스 워커가 같은 저장소를 쓰므로 비교와 제거를 하나의 잠금으로 묶는다.
      return this.withLock(async () => {
        const current = await this.getSession();
        if ((current?.token ?? null) !== token) return false;
        await this.storage?.remove(SESSION_KEY);
        return true;
      });
    }

    async withLock(operation) {
      return this.locks ? this.locks.request(SESSION_KEY, operation) : operation();
    }
  }

  const sessions = new SessionStore(root.chrome?.storage?.session, root.navigator?.locks);

  function getApiUrl(path) {
    if (typeof path === 'string' && path.startsWith('/api/')) {
      const url = new URL(path, SERVER_ORIGIN);
      if (url.origin === SERVER_ORIGIN && url.pathname.startsWith('/api/') && !url.hash) return url;
    }
    throw new HaveApiError(0, 'INVALID_REQUEST', '요청 주소를 확인해 주세요.');
  }

  function isPublic(method, path) {
    if (method === 'GET') return path === '/api/health';
    return method === 'POST' && (path === '/api/auth/login' || path === '/api/public/verifications');
  }

  function getJson(value) {
    try {
      const json = JSON.stringify(value);
      if (json !== undefined) return json;
    } catch {
      // 직렬화에 실패한 입력의 내용은 오류 응답에 포함하지 않는다.
    }
    throw new HaveApiError(0, 'INVALID_REQUEST', '요청 데이터를 JSON으로 변환할 수 없어요.');
  }

  function getRequestBody(body, form, headers) {
    if (form === undefined) {
      if (body === undefined) return undefined;
      headers.set('Content-Type', 'application/json');
      return getJson(body);
    }
    if (body !== undefined || !form || typeof form !== 'object' || Array.isArray(form)) {
      throw new HaveApiError(0, 'INVALID_REQUEST', '업로드 요청 형식을 확인해 주세요.');
    }

    const multipart = new FormData();
    for (const [name, value] of Object.entries(form)) {
      if (value == null) continue;
      if (value instanceof Blob) {
        multipart.append(name, value);
      } else if (Array.isArray(value) && value.length && value.every(item => item instanceof Blob)) {
        // 같은 이름의 파일 여러 개 (재제출의 evidenceFiles)
        for (const item of value) multipart.append(name, item);
      } else if (typeof value === 'object') {
        multipart.append(name, new Blob([getJson(value)], { type: 'application/json' }));
      } else {
        throw new HaveApiError(0, 'INVALID_REQUEST', '업로드 항목은 파일 또는 JSON 객체여야 해요.');
      }
    }
    // Fetch가 multipart 경계와 Content-Type을 넣는다.
    return multipart;
  }

  function getHttpError(status, payload) {
    const unauthorized = status === 401;
    const code = payload?.code || (unauthorized ? 'UNAUTHENTICATED' : 'HTTP_ERROR');
    const message = payload?.message || (unauthorized ? '로그인이 필요해요.' : '서버에서 요청을 처리하지 못했어요.');
    const fields = payload?.fields && typeof payload.fields === 'object' && !Array.isArray(payload.fields)
      ? payload.fields : {};
    return new HaveApiError(status, String(code), String(message), fields);
  }

  // 2단계 기반: 화면이 더할 수 있는 요청 헤더. 인증 · 본문 형식 헤더는 여기서만 정한다.
  const EXTRA_HEADERS = new Map([['idempotency-key', 'Idempotency-Key']]);

  function setExtraHeaders(headers, extra) {
    if (extra === undefined) return;
    if (!extra || typeof extra !== 'object' || Array.isArray(extra)) {
      throw new HaveApiError(0, 'INVALID_REQUEST', '요청 헤더를 확인해 주세요.');
    }
    for (const [name, value] of Object.entries(extra)) {
      const known = EXTRA_HEADERS.get(String(name).toLowerCase());
      if (!known || typeof value !== 'string' || !/^[A-Za-z0-9._~-]{1,100}$/.test(value)) {
        throw new HaveApiError(0, 'INVALID_REQUEST', '요청 헤더를 확인해 주세요.');
      }
      headers.set(known, value);
    }
  }

  /** Content-Disposition의 filename*=UTF-8''… 또는 filename="…"에서 파일 이름을 읽는다. 없으면 빈 문자열 */
  function getFileName(disposition) {
    const encoded = /filename\*=UTF-8''([^;]+)/i.exec(disposition || '');
    if (encoded) {
      try { return decodeURIComponent(encoded[1].trim()); } catch { return ''; }
    }
    const plain = /filename="?([^";]+)"?/i.exec(disposition || '');
    return plain ? plain[1].trim() : '';
  }

  /**
   * 옵션: body(JSON) · form(multipart) · headers(추가 헤더, Idempotency-Key만) · binary(true면 { blob, fileName })
   *       · idempotencyKey(UUID, POST만 — 헤더로 보냄) · responseType('blob'이면 Blob 그대로). 뒤의 둘은 C(PR #6)의 화면이 쓴다.
   */
  async function request(method, path, { body, form, headers: extraHeaders, binary = false, idempotencyKey, responseType } = {}, expectedToken) {
    const url = getApiUrl(path);
    if (typeof method !== 'string' || !method) {
      throw new HaveApiError(0, 'INVALID_REQUEST', '요청 메서드를 확인해 주세요.');
    }
    const verb = method.toUpperCase();
    const publicRequest = isPublic(verb, url.pathname);
    const headers = new Headers({ Accept: binary ? 'application/pdf, application/octet-stream, application/json' : 'application/json' });
    setExtraHeaders(headers, extraHeaders);
    const requestBody = getRequestBody(body, form, headers);
    if (idempotencyKey !== undefined) {
      if (verb !== 'POST' || typeof idempotencyKey !== 'string'
          || !/^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(idempotencyKey)) {
        throw new HaveApiError(0, 'INVALID_REQUEST', '요청 키를 확인해 주세요.');
      }
      headers.set('Idempotency-Key', idempotencyKey);
    }
    let session;
    try {
      session = publicRequest ? null : await sessions.getSession();
    } catch {
      throw new HaveApiError(0, 'SESSION_STORAGE_ERROR', '로그인 정보를 확인할 수 없어요.');
    }
    if (expectedToken !== undefined && session?.token !== expectedToken) {
      throw new HaveApiError(0, 'SESSION_CHANGED', '로그인 상태가 바뀌었어요. 다시 확인해 주세요.');
    }
    if (session) headers.set('Authorization', `Bearer ${session.token}`);

    let response;
    try {
      response = await root.fetch(url.href, { method: verb, headers, body: requestBody, credentials: 'omit', redirect: 'error' });
    } catch {
      throw new HaveApiError(0, 'NETWORK_ERROR', '서버에 연결할 수 없어요.');
    }
    if (response.status === 204) return null;
    if (binary && response.ok) {
      try {
        return { blob: await response.blob(), fileName: getFileName(response.headers.get('Content-Disposition')) };
      } catch {
        throw new HaveApiError(response.status, 'INVALID_RESPONSE', '서버 응답을 읽을 수 없어요.');
      }
    }
    if (response.ok && responseType === 'blob') return response.blob();

    let payload = null;
    try {
      const text = await response.text();
      if (text) payload = JSON.parse(text);
    } catch {
      if (response.ok) throw new HaveApiError(response.status, 'INVALID_RESPONSE', '서버 응답을 읽을 수 없어요.');
    }
    if (response.ok) return payload;

    const error = getHttpError(response.status, payload);
    if (response.status === 401 && !publicRequest) {
      try {
        const cleared = await sessions.clearSessionIfCurrent(session?.token ?? null);
        if (cleared && root.document && root.location?.hash !== '#login') root.location?.replace('#login');
      } catch (failure) {
        // 세션 정리에 실패해도 서버가 보낸 HTTP 오류를 호출자가 받을 수 있게 한다.
        Object.defineProperty(error, 'cause', { value: failure, configurable: true });
      }
    }
    throw error;
  }

  /** { role: 'AUTHOR', status: '' } → '?role=AUTHOR'. 비어 있는 값은 뺀다 (2단계 기반) */
  function getQuery(params = {}) {
    const query = new URLSearchParams();
    for (const [name, value] of Object.entries(params)) {
      if (value !== undefined && value !== null && value !== '') query.set(name, String(value));
    }
    const text = query.toString();
    return text ? `?${text}` : '';
  }

  return {
    HaveApi: {
      request: (method, path, options) => request(method, path, options),
      getQuery,
      requestForSession: (method, path, token) => request(method, path, undefined, token),
      getSession: () => sessions.getSession(),
      setSession: (session, expectedToken) => sessions.setSession(session, expectedToken),
      clearSession: expectedToken => expectedToken === undefined
        ? sessions.clearSession() : sessions.clearSessionIfCurrent(expectedToken)
    },
    HaveApiError
  };
});
