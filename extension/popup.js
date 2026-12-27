chrome.storage.local.get(['serverBaseUrl', 'username', 'accessToken'], (res) => {
  document.getElementById('url').value = res.serverBaseUrl || 'http://127.0.0.1:8787';
  if (res.username) document.getElementById('user').value = res.username;
  if (res.accessToken) {
    document.getElementById('msg').textContent = `已连接账号：${res.username || '已登录'}`;
  }
});

async function authExt(mode) {
  const base = document.getElementById('url').value.trim().replace(/\/+$/, '') || 'http://127.0.0.1:8787';
  const username = document.getElementById('user').value.trim();
  const password = document.getElementById('pass').value.trim();
  const msg = document.getElementById('msg');
  if (!username || !password) {
    msg.style.color = '#C48A3A';
    msg.textContent = '请输入用户名和密码';
    return;
  }
  try {
    const r = await fetch(`${base}/v1/auth/${mode}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password }),
    });
    const d = await r.json();
    if (!r.ok) throw new Error(d.detail || '认证失败');
    chrome.storage.local.set({ serverBaseUrl: base, username, accessToken: d.accessToken }, () => {
      msg.style.color = '#467A6E';
      msg.textContent = `${mode === 'register' ? '注册' : '登录'}成功！已连接 ${username}`;
    });
  } catch (e) {
    msg.style.color = '#C48A3A';
    msg.textContent = e.message;
  }
}

document.getElementById('login').addEventListener('click', () => authExt('login'));
document.getElementById('register').addEventListener('click', () => authExt('register'));
document.getElementById('open-app').addEventListener('click', () => {
  const base = document.getElementById('url').value.trim().replace(/\/+$/, '') || 'http://127.0.0.1:8787';
  chrome.tabs.create({ url: base });
});
