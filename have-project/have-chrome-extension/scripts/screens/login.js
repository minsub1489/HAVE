/* D10 로그인 화면. 담당: D
   1130(2단계 기반): 로컬 시연으로 들어가는 길을 없앴다. 로그인하면 서버에서 state를 불러온다(app.js의 reload). */
'use strict';

let serverUser = null, returnRoute = '#works', loginError = '', canRetrySession = false, authPending = false;

function showLogin() {
  return `<main id="main" class="login-page">
    <section class="panel login-panel" aria-labelledby="login-title">
      <header class="login-heading">
        <div class="brand">${showLogo('brand-mark')}<span class="brand-name">HAVE</span></div>
        <h1 id="login-title" tabindex="-1">로그인</h1>
        <p>HAVE 서버 계정으로 로그인해 주세요.</p>
      </header>
      <form id="login-form" method="post">
        <p id="login-error" class="notice error login-error" role="alert">${escapeHtml(loginError)}</p>
        <label class="field" for="login-email"><span>이메일</span>
          <input id="login-email" name="email" type="email" autocomplete="username" required>
        </label>
        <label class="field" for="login-password"><span>비밀번호</span>
          <input id="login-password" name="password" type="password" autocomplete="current-password" required>
        </label>
        <button class="btn primary full" type="submit" data-login-control>로그인</button>
      </form>
      ${canRetrySession ? '<button class="btn full" type="button" data-action="retry-session" data-login-control>저장된 계정 다시 확인</button>' : ''}
    </section>
  </main>`;
}

function showServerAccount() {
  return `<div class="login-account" aria-label="서버 계정">${serverUser
    ? `<span>서버 계정 <strong>${escapeHtml(serverUser.name)}</strong></span>
       <button class="btn text" type="button" data-action="logout">로그아웃</button>`
    : '<span>로그인이 필요해요</span><button class="btn text" type="button" data-action="open-login">서버 로그인</button>'
  }</div>`;
}

function showLoginRoute(message = '', focus = true) {
  if (route !== '#login') returnRoute = route;
  serverUser = null;
  state = HaveServerState.createEmptyState();   // 이전 계정의 데이터를 남기지 않는다
  reviewerActor = approverActor = notifUser = '';
  loginError = message;
  route = '#login';
  history.replaceState(null, '', route);
  if ($('#dialog').open) $('#dialog').close();
  if (focus) render(true);
}

function resumeWorkRoute(focus) {
  route = returnRoute;
  history.replaceState(null, '', route);
  if (focus) {
    if (route === '#attention') filter = 'attention';
    else if (route === '#works') filter = 'all';
    return reload(true);
  }
}

function getLoginError(error) {
  if (error instanceof HaveApiError) {
    if (['NETWORK_ERROR', 'SESSION_CHANGED', 'INVALID_RESPONSE', 'SESSION_STORAGE_ERROR'].includes(error.code)) return error.message;
    if (error.status === 401) return error.message;
  }
  return '로그인 상태를 확인할 수 없어요. 다시 시도해 주세요.';
}

async function restoreLogin() {
  if (route.startsWith('#verify/')) return;
  try {
    serverUser = await HaveAuthApi.getCurrentUser();
    if (!serverUser) showLoginRoute('', false);
    else if (route === '#login') resumeWorkRoute(false);
  } catch (error) {
    canRetrySession = error.status !== 401;
    showLoginRoute(getLoginError(error), false);
  }
}

async function submitLogin(form, operation) {
  if (authPending) return;
  authPending = true;
  const controls = [...document.querySelectorAll('[data-login-control]')];
  const errorMessage = form.querySelector('#login-error');
  errorMessage.textContent = '';
  for (const control of controls) control.disabled = true;
  announce('로그인 상태를 확인하는 중');
  try {
    const user = await operation();
    if (!user) {
      canRetrySession = false;
      showLoginRoute('저장된 계정이 없어요. 다시 로그인해 주세요.');
      return;
    }
    serverUser = user;
    canRetrySession = false;
    announce('로그인 완료');
    if (route === '#login') await resumeWorkRoute(true);
    else await reload();
  } catch (error) {
    errorMessage.textContent = getLoginError(error);
  } finally {
    authPending = false;
    for (const control of controls) control.disabled = false;
  }
}

addHandler('submit', event => event.target.id === 'login-form', async event => {
  event.preventDefault();
  if (authPending) return;
  const form = event.target;
  const { email, password } = form.elements;
  const credential = { email: email.value.trim(), password: password.value };
  password.value = '';
  await submitLogin(form, () => HaveAuthApi.login(credential));
});

addAction('retry-session', async () => submitLogin($('#login-form'), () => HaveAuthApi.getCurrentUser()));
addAction('open-login', () => showLoginRoute());
addAction('logout', async button => {
  if (authPending) return;
  authPending = true;
  button.disabled = true;
  try {
    await HaveAuthApi.logout();
  } catch (error) {
    if (await HaveApi.getSession()) {
      showToast(getLoginError(error));
      return;
    }
  } finally {
    authPending = false;
    button.disabled = false;
  }
  showLoginRoute();
  returnRoute = '#works';   // 직접 로그아웃했으면 다음 계정은 목록에서 시작한다(이전 계정이 보던 작업 주소로 가지 않게)
});
