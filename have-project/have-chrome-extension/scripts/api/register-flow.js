/* HAVE 등록 순서 — 등록 마법사의 제출을 서버 호출로 잇는다 (UC01 · UC02 · UC03, A11, 묶음 1)
   createWork → uploadVersion → addContribution(여러 번) → addEvidence(여러 번) → assessRisk → requestReview
   저장된 것은 양식에 적어 둔다: form.saved { workId, versionId, baseVersionNo, riskKey, requested }, 기여 기록의 recordId, 근거자료의 evidenceId.
   중간에 실패하면 같은 양식으로 다시 부른다. 서버에 저장된 것을 먼저 확인하고(응답만 잃은 경우 포함) 남은 단계부터 이어서 한다. */
(function (root, createRegisterFlow) {
  if (typeof module === 'object' && module.exports) module.exports = createRegisterFlow;
  else root.HaveRegisterFlow = createRegisterFlow(root.HaveWorkApi, root.HaveReviewApi);
})(globalThis, function createRegisterFlow(workApi, reviewApi) {
  'use strict';

  /** 단계 이름. 화면(registration.js)의 단계 번호는 page */
  const STEPS = Object.freeze({
    WORK: { label: '작업 생성', page: 0 }, VERSION: { label: '결과물 등록', page: 0 }, CONTRIBUTION: { label: '기여 기록', page: 2 },
    EVIDENCE: { label: '근거자료', page: 2 }, RISK: { label: '위험 분석', page: 3 }, REQUEST: { label: '검토 요청', page: 4 }
  });

  const getTrimmed = value => (value || '').trim();
  const createSaved = (values = {}) => ({ workId: null, versionId: null, baseVersionNo: 0, riskKey: '', requested: false, ...values });

  // ── 양식(1.1.0 모양) → 요청 본문(docs/api.md 4절 · 5절) ──
  /** AI 사용 신고. 도구 칸의 값은 toolName과 modelName에 같이, 사용 방식은 쉼표로 이어 담는다(design-changes 열린 항목 4) */
  function getDisclosureBody(form) {
    if (form.aiUsed === false) return { noAiUsed: true, usageScope: '', tools: [] };
    const tool = getTrimmed(form.tool);
    return { noAiUsed: false, usageScope: getTrimmed(form.scope),
      tools: [{ toolName: tool, modelName: tool, usageMethod: (form.useTypes || []).join(', '), contribution: '' }] };
  }

  function getRiskBody(form) {
    const [ai, importance, gap, failure] = form.riskScores;
    return { aiUsageScore: form.aiUsed === false ? 0 : ai, importanceScore: importance, evidenceGapScore: gap, pastFailureScore: failure,
      rationale: getTrimmed(form.rationale) };
  }

  const getRequestBody = form => ({ reviewerId: form.reviewerId, approverId: form.approverId, message: getTrimmed(form.message), dueDate: form.dueDate });

  const getContributionBody = row => ({ stage: row.stage, actorType: row.actorType, note: getTrimmed(row.note) });

  const getEvidenceBody = row => ({ type: row.type, title: getTrimmed(row.title), uri: row.type === 'SUPPORT_FILE' ? null : getTrimmed(row.uri) });

  /** 화면이 읽어 둔 파일({ name, data: base64 })을 보낼 File로 만든다 */
  function getPdfFile(file) {
    const bytes = Uint8Array.from(atob(file.data), c => c.charCodeAt(0));
    return new File([bytes], file.name, { type: 'application/pdf' });
  }

  // ── 서버에 저장된 것 맞춰 보기 ──
  /** 서버의 줄마다 같은 내용의 양식 줄을 찾아 ID를 적는다. 짝이 없는 서버의 줄을 돌려준다 */
  function setMatchedIds(rows, items, idName, isSame) {
    const rest = (items || []).filter(item => !rows.some(row => row[idName] === item[idName]));
    for (const row of rows) {
      if (row[idName]) continue;
      const index = rest.findIndex(item => isSame(row, item));
      if (index >= 0) row[idName] = rest.splice(index, 1)[0][idName];
    }
    return rest;
  }

  /** 버전(서버 응답이나 state의 version)에 이미 저장된 기여 기록 · 근거자료를 양식에 표시한다. 양식에 없는 줄은 { contributions, evidence }로 돌려준다 */
  function setSavedRows(form, version) {
    return {
      contributions: setMatchedIds(form.contributions, version.contributions, 'recordId', (row, item) =>
        row.stage === item.stage && row.actorType === item.actorType && getTrimmed(row.note) === getTrimmed(item.note)),
      evidence: setMatchedIds(form.evidence, version.evidences || version.evidence, 'evidenceId', (row, item) =>
        row.type === item.type && getTrimmed(row.title) === getTrimmed(item.title) &&
        (row.type === 'SUPPORT_FILE' ? row.fileHash === item.fileHash : getTrimmed(row.uri) === getTrimmed(item.uri)))
    };
  }

  /** 다시 시도하기 전에 서버를 본다. 응답을 받지 못했지만 저장된 버전 · 줄 · 검토 요청을 두 번 만들지 않기 위해서다 */
  async function setSavedFromServer(form) {
    const saved = form.saved;
    const detail = await workApi.getWork(saved.workId);
    const version = saved.versionId
      ? detail.versions.find(v => v.versionId === saved.versionId)
      : detail.versions.find(v => v.versionNo > saved.baseVersionNo && v.fileHash === form.file?.hash);
    if (!version) return;
    saved.versionId = version.versionId;
    setSavedRows(form, version);
    if (version.status !== 'SUBMITTED') saved.requested = true;
  }

  // ── 등록 ──
  /**
   * 등록을 끝까지 진행한다. onStep(단계, 순번)은 단계를 시작할 때마다 부른다. → { workId, versionId }
   * 실패하면 오류에 registerStep { key, index }를 적어 던진다. 그때까지 저장된 것은 form에 남는다.
   */
  async function registerWork(form, onStep = () => {}) {
    const saved = form.saved = form.saved || createSaved();
    let step = { key: 'WORK', index: 0 };
    const start = (key, index = 0) => { step = { key, index }; onStep(key, index); };
    try {
      if (saved.workId) await setSavedFromServer(form);
      if (!saved.workId) {
        start('WORK');
        saved.workId = (await workApi.createWork({ title: getTrimmed(form.title), aiDisclosureDraft: getDisclosureBody(form) })).workId;
      }
      if (!saved.versionId) {
        start('VERSION');
        // 신고는 버전을 등록할 때 고정된다. 이어서 하기 · 새 버전에서 고쳤을 수 있으므로 늘 함께 보낸다(docs/api.md 4.4)
        saved.versionId = (await workApi.uploadVersion(saved.workId, getPdfFile(form.file), { fileHash: form.file.hash,
          changeReason: form.isVersion ? getTrimmed(form.changeReason) : null, aiDisclosure: getDisclosureBody(form) })).versionId;
      }
      if (saved.requested) return { workId: saved.workId, versionId: saved.versionId };
      for (const [i, row] of form.contributions.entries()) {
        if (row.recordId) continue;
        start('CONTRIBUTION', i);
        row.recordId = (await workApi.addContribution(saved.versionId, getContributionBody(row))).recordId;
      }
      for (const [i, row] of form.evidence.entries()) {
        if (row.evidenceId) continue;
        start('EVIDENCE', i);
        row.evidenceId = (await workApi.addEvidence(saved.versionId, getEvidenceBody(row), row.type === 'SUPPORT_FILE' ? row.file : undefined)).evidenceId;
      }
      const risk = getRiskBody(form), riskKey = JSON.stringify(risk);
      if (saved.riskKey !== riskKey) {
        start('RISK');
        await reviewApi.assessRisk(saved.versionId, risk);
        saved.riskKey = riskKey;
      }
      start('REQUEST');
      await reviewApi.requestReview(saved.versionId, getRequestBody(form));
      saved.requested = true;
      return { workId: saved.workId, versionId: saved.versionId };
    } catch (error) {
      if (error.status === 409 && step.key === 'REQUEST' && await isRequested(form)) return { workId: saved.workId, versionId: saved.versionId };
      error.registerStep = step;
      throw error;
    }
  }

  /** 검토 요청이 409로 거절됐을 때 이미 요청돼 있는지. 브라우저가 끊긴 요청을 스스로 다시 보내면 첫 요청은 저장되고 둘째가 거절된다 */
  async function isRequested(form) {
    try { await setSavedFromServer(form); } catch { return false; }
    return form.saved.requested;
  }

  /** 검토 요청을 취소한 버전에서 위험 분석과 검토 요청을 다시 한다 */
  async function requestReviewAgain(versionId, form) {
    await reviewApi.assessRisk(versionId, getRiskBody(form));
    return reviewApi.requestReview(versionId, getRequestBody(form));
  }

  // ── 화면에 보여 줄 것 ──
  /** 서버에 무언가 저장된 양식인가. 새 버전 등록은 작업이 원래 있으므로 버전이 저장된 뒤부터 그렇다 */
  const isPartlySaved = form => !!form?.saved && !!(form.saved.versionId || (form.saved.workId && !form.saved.baseVersionNo));

  /** 어디까지 저장됐는지. [{ key, label, done, text }] */
  function getProgress(form) {
    const saved = form.saved || createSaved();
    const getRows = (key, rows, idName) => {
      const count = rows.filter(row => row[idName]).length;
      return { key, label: STEPS[key].label, done: !!saved.versionId && count === rows.length, text: rows.length ? `${count}/${rows.length}건` : '없음' };
    };
    const getOne = (key, done) => ({ key, label: STEPS[key].label, done: !!done, text: done ? '저장됨' : '남음' });
    return [getOne('WORK', saved.workId), getOne('VERSION', saved.versionId), getRows('CONTRIBUTION', form.contributions, 'recordId'),
      getRows('EVIDENCE', form.evidence, 'evidenceId'), getOne('RISK', saved.riskKey || saved.requested), getOne('REQUEST', saved.requested)];
  }

  const FIELDS = { title: 'title', usageScope: 'scope', file: 'file', changeReason: 'changeReason', risk: 'risk', rationale: 'rationale',
    reviewerId: 'reviewer', approverId: 'approver', message: 'message', dueDate: 'dueDate' };

  /**
   * 등록이 실패한 오류를 화면의 칸 오류로 바꾼다. → { page(보여 줄 단계 번호, 그대로 두면 null), errors }
   * 입력을 고쳐야 하는 오류(400, 파일 · 검토자의 409)는 그 단계로, 연결 실패 같은 나머지는 지금 화면에서 다시 시도한다.
   */
  function getFormErrors(error) {
    const { key, index } = error.registerStep || { key: 'WORK', index: 0 };
    const isInput = error.status === 400 || (error.status === 409 && key === 'VERSION');
    if (!isInput) return { page: null, errors: { submit: `${STEPS[key].label} 단계에서 멈췄어요. ${error.message}` } };
    if (key === 'CONTRIBUTION') return { page: STEPS[key].page, errors: { [`contribution-${index}`]: error.message } };
    if (key === 'EVIDENCE') return { page: STEPS[key].page, errors: { [`evidence-${index}`]: error.message } };
    const errors = {};
    for (const [name, message] of Object.entries(error.fields || {})) {
      errors[FIELDS[name] || (name.startsWith('tools') ? 'tool' : 'submit')] = message;
    }
    if (!Object.keys(errors).length) errors[key === 'VERSION' ? 'file' : 'submit'] = error.message;
    const isAi = !!(errors.scope || errors.tool) && !errors.title && !errors.file;
    return { page: isAi ? 1 : STEPS[key].page, errors };
  }

  return { STEPS, createSaved, registerWork, requestReviewAgain, setSavedRows, isPartlySaved, getProgress, getFormErrors,
    getPdfFile, getDisclosureBody, getRiskBody, getRequestBody, getContributionBody, getEvidenceBody };
});
