/* UC08 공개 검증 페이지 (D18). 담당: D */
'use strict';

(function (root) {
  const NOT_FOUND = '승인 기록을 찾을 수 없어요';
  const UNAVAILABLE = ['확인 불가', 'neutral'];
  const CHECKING = ['확인 중', 'neutral'];
  const PDF_LIMIT = 20 * 1024 * 1024;
  const FILE_HINT = '전달받은 PDF를 선택하면 승인 기록의 파일과 비교해요.';
  const formatTime = new Intl.DateTimeFormat('ko-KR', {
    dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Seoul'
  });

  function getToken(hash) {
    if (!hash.startsWith('#')) return null;
    try {
      const token = decodeURIComponent(hash.slice(1));
      return token && !/\s/u.test(token) ? token : null;
    } catch {
      return null;
    }
  }

  async function getFileHash(file, subtle = root.crypto?.subtle) {
    if (!/\.pdf$/i.test(file.name)) throw new Error('PDF 파일을 선택해 주세요.');
    if (file.size > PDF_LIMIT) throw new Error('20 MB 이하의 PDF를 선택해 주세요.');
    if (!subtle) throw new Error('보안 연결(HTTPS)에서 페이지를 열고 다시 시도해 주세요.');
    const bytes = new Uint8Array(await file.arrayBuffer());
    if (new TextDecoder().decode(bytes.subarray(0, 5)) !== '%PDF-') {
      throw new Error('PDF 파일 형식을 확인해 주세요.');
    }
    const hash = new Uint8Array(await subtle.digest('SHA-256', bytes));
    return Array.from(hash, value => value.toString(16).padStart(2, '0')).join('');
  }

  async function verify(identifier, fileHash, signal, fetch = root.fetch) {
    const response = await fetch('/api/public/verifications', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: JSON.stringify({ ...identifier, fileHash }),
      cache: 'no-store',
      credentials: 'omit',
      redirect: 'error',
      signal: AbortSignal.any([signal, AbortSignal.timeout(12000)])
    });
    if (response.status === 404) return null;
    if (!response.ok) throw new Error('검증 요청에 실패했습니다.');
    const result = await response.json();
    if (!result || typeof result !== 'object' || Array.isArray(result)) throw new Error('검증 응답 형식이 올바르지 않습니다.');
    return result;
  }

  function getVerdicts(result) {
    const signature = { PASS: ['서명 통과', 'success'], FAIL: ['서명 실패', 'danger'] };
    const effect = { VALID: ['승인 유효', 'success'], REVOKED: ['승인 철회', 'danger'] };
    const file = { MATCH: ['파일 일치', 'success'], DIFFERENT: ['파일 불일치', 'danger'], NOT_CHECKED: ['파일 미확인', 'neutral'] };
    const latest = result.isLatest === true ? ['최신 버전', 'neutral']
      : result.isLatest === false && Number.isSafeInteger(result.latestVersionNo) && result.latestVersionNo > 0
        ? [`후속 버전 v${result.latestVersionNo} 있음`, 'warning'] : UNAVAILABLE;
    return {
      signature: Object.hasOwn(signature, result.signature) ? signature[result.signature] : UNAVAILABLE,
      effect: Object.hasOwn(effect, result.effect) ? effect[result.effect] : UNAVAILABLE,
      file: Object.hasOwn(file, result.file) ? file[result.file] : UNAVAILABLE,
      latest
    };
  }

  function getTime(value) {
    const time = typeof value === 'string' ? Date.parse(value) : NaN;
    return Number.isFinite(time) ? formatTime.format(time) + ' KST' : '';
  }

  function startPage() {
    const get = id => root.document.getElementById(id);
    const setText = (id, value) => { get(id).textContent = value ?? ''; };
    const resultPanel = get('result');
    const comparison = get('comparison');
    const fileInput = get('compare-file');
    const retry = get('retry');
    const serialInput = get('serial-input');
    let identifier = null, fileHash = null, fileName = '', request;

    function showVerdict(id, [label, tone]) {
      setText(id, label);
      get(id).dataset.tone = tone;
    }

    function showDetail(id, value) {
      setText(id, value);
      const detail = get(id);
      detail.previousElementSibling.hidden = detail.hidden = !value;
    }

    function showRecord(result) {
      const version = Number.isSafeInteger(result?.versionNo) && result.versionNo > 0 ? `v${result.versionNo}` : '';
      setText('record-title', result?.title || '검증 결과');
      setText('version', version);
      get('version').hidden = !version;
      showDetail('approved-file', result?.fileName ? [version, result.fileName].join(' · ') : '');
      showDetail('approver', result?.approver);
      showDetail('approved-at', getTime(result?.approvedAt));
      setText('serial', result?.serial);
      setText('verified-at', getTime(result?.verifiedAt));
      setText('approved-hash', result?.fileHash);
      get('hash-details').hidden = !result?.fileHash;
      get('hash-details').open = false;
      get('record').hidden = !result;
      const revocation = result?.effect === 'REVOKED'
        ? [getTime(result.revokedAt), result.revocationReason].filter(Boolean).join(' · ') : '';
      setText('effect-detail', revocation);
      get('effect-detail').hidden = !revocation;
    }

    function showAll(verdict) {
      for (const id of ['effect', 'latest', 'signature', 'file']) showVerdict(id, verdict);
    }

    async function refresh(file) {
      request?.abort();
      request = new AbortController();
      const { signal } = request;
      retry.hidden = true;
      resultPanel.setAttribute('aria-busy', 'true');
      fileInput.disabled = true;

      try {
        if (file) {
          showVerdict('file', ['비교 중', 'neutral']);
          setText('file-feedback', '파일의 SHA-256을 계산하고 있어요.');
          try {
            const hash = await getFileHash(file);
            if (signal.aborted) return;
            fileHash = hash;
            fileName = file.name;
          } catch (error) {
            if (signal.aborted) return;
            fileHash = null;
            fileName = '';
            showVerdict('file', UNAVAILABLE);
            setText('file-feedback', error.message);
            return;
          }
        }

        setText('status', '승인 기록을 확인하는 중이에요.');
        const result = await verify(identifier, fileHash, signal);
        if (signal.aborted) return;
        if (!result) {
          showRecord(null);
          resultPanel.hidden = true;
          comparison.hidden = true;
          setText('status', NOT_FOUND);
          return;
        }
        showRecord(result);
        resultPanel.hidden = false;
        const verdicts = getVerdicts(result);
        for (const [id, verdict] of Object.entries(verdicts)) showVerdict(id, verdict);
        comparison.hidden = false;
        setText('status', '승인 기록을 확인했어요.');
        setText('file-feedback', fileName ? `${verdicts.file[0]} · ${fileName}` : FILE_HINT);
      } catch {
        if (signal.aborted) return;
        showRecord(null);
        showAll(UNAVAILABLE);
        resultPanel.hidden = false;
        setText('status', '서버에서 승인 기록을 확인할 수 없어요. 잠시 뒤 다시 시도해 주세요.');
        setText('file-feedback', fileName ? `확인 불가 · ${fileName}` : FILE_HINT);
        retry.hidden = false;
      } finally {
        if (!signal.aborted) {
          resultPanel.setAttribute('aria-busy', 'false');
          fileInput.disabled = comparison.hidden;
        }
      }
    }

    function openLookup(nextIdentifier, emptyMessage = '') {
      request?.abort();
      identifier = nextIdentifier;
      fileHash = null;
      fileName = '';
      fileInput.value = '';
      comparison.hidden = true;
      retry.hidden = true;
      showRecord(null);
      resultPanel.hidden = !identifier;
      if (!identifier) {
        resultPanel.setAttribute('aria-busy', 'false');
        setText('status', emptyMessage);
        return;
      }
      showAll(CHECKING);
      refresh();
    }

    function openLink() {
      const token = getToken(root.location.hash);
      openLookup(token ? { token } : null, root.location.hash ? NOT_FOUND : '');
    }

    serialInput.addEventListener('input', () => serialInput.setCustomValidity(''));
    get('serial-form').addEventListener('submit', event => {
      event.preventDefault();
      const serial = serialInput.value.trim().toUpperCase();
      if (!/^HAVE-[0-9]{2}(0[1-9]|1[0-2])-[0-9A-F]{6}$/.test(serial)) {
        serialInput.setCustomValidity('증명서 번호를 HAVE-2612-9F3A1C 형식으로 입력해 주세요.');
        serialInput.reportValidity();
        return;
      }
      serialInput.value = serial;
      openLookup({ serial });
    });

    fileInput.addEventListener('change', () => {
      const file = fileInput.files[0];
      fileInput.value = '';
      if (file) refresh(file);
    });
    retry.addEventListener('click', () => refresh());
    root.addEventListener('hashchange', openLink);
    openLink();
  }

  if (typeof module === 'object' && module.exports) {
    module.exports = { getToken, getFileHash, verify, getVerdicts };
  } else {
    startPage();
  }
})(globalThis);
