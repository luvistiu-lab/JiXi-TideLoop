(function () {
  let tipEl = null;

  // Automatically sync Web App login token into extension storage when user visits TideLoop Web
  try {
    const rawMeta = localStorage.getItem('tideloop_v2_sync_meta') || localStorage.getItem('lexiflow_v2_sync_meta');
    if (rawMeta) {
      const meta = JSON.parse(rawMeta);
      if (meta && meta.token && meta.serverUrl) {
        chrome.runtime.sendMessage({
          type: 'TIDELOOP_SYNC_WEB_AUTH',
          serverBaseUrl: meta.serverUrl,
          accessToken: meta.token,
          username: meta.username || '',
        });
      }
    }
  } catch {}

  function removeTip() {
    if (tipEl) {
      tipEl.remove();
      tipEl = null;
    }
  }

  // Alt + Select word on any webpage -> instant lookup & direct /v1/sync/push
  document.addEventListener('mouseup', (e) => {
    if (!e.altKey) return;
    const sel = window.getSelection();
    const text = (sel ? sel.toString() : '').trim();
    if (!text || text.length > 36 || !/^[A-Za-z][A-Za-z\s'-]+$/.test(text)) return;

    const range = sel.getRangeAt(0);
    const sentence = (range.startContainer?.textContent || '').trim().slice(0, 220);
    const rect = range.getBoundingClientRect();

    removeTip();
    tipEl = document.createElement('div');
    tipEl.className = 'tideloop-tip-bubble';
    tipEl.style.left = `${Math.max(12, rect.left + window.scrollX)}px`;
    tipEl.style.top = `${rect.bottom + window.scrollY + 8}px`;
    tipEl.innerHTML = `<div style="font-weight:700">${text}</div><div style="color:#6B7D8C;margin-top:4px">正在查询释义...</div>`;
    document.body.appendChild(tipEl);

    chrome.runtime.sendMessage({ type: 'LEXI_LOOKUP', word: text }, (res) => {
      if (!tipEl) return;
      const d = res?.data || {};
      tipEl.innerHTML = `
        <div style="display:flex;justify-content:space-between;align-items:center;gap:8px">
          <strong>${d.word || text}</strong>
          <span style="font-size:11px;color:#6B7D8C">${d.phonetic || ''}</span>
        </div>
        <div style="margin:5px 0;color:#465B6B;font-weight:600">${d.meaning || '未找到释义'}</div>
        <div style="display:flex;gap:6px;margin-top:6px">
          <button id="tl-save-btn" style="flex:1;padding:5px 8px;border:none;border-radius:8px;background:#7C96A8;color:#FAF7F2;font-size:11px;font-weight:600;cursor:pointer">推送到 记汐 云端</button>
          <button id="tl-close-btn" style="padding:5px 8px;border:1px solid #DDD0C0;border-radius:8px;background:#E7D8C9;color:#465B6B;font-size:11px;cursor:pointer">关闭</button>
        </div>
      `;
      tipEl.querySelector('#tl-close-btn')?.addEventListener('click', removeTip);
      tipEl.querySelector('#tl-save-btn')?.addEventListener('click', () => {
        chrome.runtime.sendMessage({ type: 'LEXI_SAVE_WORD', word: text, sentence }, (sr) => {
          if (tipEl) {
            tipEl.innerHTML = sr?.ok
              ? `<div style="color:#467A6E;font-weight:700">已同步「${text}」至 记汐 (游标 #${sr.serverCursor})</div>`
              : `<div style="color:#C48A3A;font-weight:600">${sr?.error || '同步失败'}</div>`;
            setTimeout(removeTip, 1800);
          }
        });
      });
    });
  });

  // YouTube Floating Pill -> Direct /v1/capture/extract + /v1/sync/push
  if (location.hostname.includes('youtube.com')) {
    if (document.getElementById('tideloop-yt-pill')) return;
    const wrap = document.createElement('div');
    wrap.id = 'tideloop-yt-pill';
    wrap.className = 'tideloop-ext-pill';

    const capBtn = document.createElement('button');
    capBtn.className = 'tideloop-ext-btn';
    capBtn.textContent = '+ 采集当前字幕推送至 记汐';
    capBtn.addEventListener('click', () => {
      const capText = Array.from(document.querySelectorAll('.ytp-caption-segment')).map((el) => el.textContent).join(' ').trim();
      capBtn.textContent = '正在分析并推送...';
      chrome.runtime.sendMessage(
        {
          type: 'TIDELOOP_CAPTURE_YOUTUBE',
          url: location.href,
          title: document.title,
          captionText: capText,
        },
        (res) => {
          capBtn.textContent = '+ 采集当前字幕推送至 记汐';
          const toast = document.createElement('div');
          toast.className = 'tideloop-ext-toast';
          toast.textContent = res?.ok
            ? `已推送 ${(res.words || []).join(', ')} 到云端 (游标 #${res.serverCursor})`
            : `推送失败：${res?.error || '请先在扩展弹窗登录'}`;
          wrap.appendChild(toast);
          setTimeout(() => toast.remove(), 3500);
        }
      );
    });

    wrap.appendChild(capBtn);
    document.body.appendChild(wrap);
  }
})();
