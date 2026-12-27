chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.create({
    id: 'tideloop-add-word',
    title: '收录划词到 记汐 TideLoop 云端同步',
    contexts: ['selection'],
  });
});

async function getAuthConfig() {
  const { serverBaseUrl, accessToken, username } = await chrome.storage.local.get([
    'serverBaseUrl',
    'accessToken',
    'username',
  ]);
  return {
    base: (serverBaseUrl || 'http://127.0.0.1:8787').replace(/\/+$/, ''),
    token: accessToken || '',
    username: username || '',
  };
}

async function pushCardsToServer(cards) {
  const { base, token } = await getAuthConfig();
  if (!token) {
    return { ok: false, error: '请先在 记汐 TideLoop 扩展弹窗或 Web 端登录账号' };
  }
  const res = await fetch(`${base}/v1/sync/push`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify({
      deviceId: 'browser-ext',
      clientCursor: 0,
      dirtyCards: cards,
    }),
  });
  if (!res.ok) {
    const errText = await res.text();
    return { ok: false, error: `HTTP ${res.status}: ${errText}` };
  }
  const data = await res.json();
  return { ok: true, serverCursor: data.serverCursor, acceptedCount: (data.acceptedIds || []).length };
}

async function buildEnrichedCard(base, word, sentence, tab) {
  let info = {};
  try {
    const lr = await fetch(`${base}/v1/dictionary/lookup?word=${encodeURIComponent(word)}`);
    if (lr.ok) info = await lr.json();
  } catch {}
  const now = Date.now();
  return {
    id: `ext_${now}_${Math.random().toString(36).slice(2, 7)}`,
    word: info.word || word,
    lemma: info.lemma || word.toLowerCase(),
    phonetic: info.phonetic || '',
    pos: info.pos || '',
    meaning: info.meaning || '已从网页收录',
    meaningEn: info.meaningEn || '',
    sentence: sentence || info.sentence || '',
    sentenceZh: info.sentenceZh || '',
    cefrLevel: info.cefrLevel || 'B2',
    examTags: info.examTags || [],
    sourceType: (tab?.url || '').includes('youtube') ? 'youtube' : 'web',
    sourceLabel: (tab?.title || '网页划词').slice(0, 60),
    sourceUrl: tab?.url || '',
    fsrsState: 'new',
    stability: 1.0,
    difficulty: 5.0,
    reps: 0,
    lapses: 0,
    dueAtMs: now - 1000,
    lastReviewedAtMs: now,
    createdAtMs: now,
    updatedAtMs: now,
    version: 1,
    originDeviceId: 'browser-ext',
  };
}

chrome.contextMenus.onClicked.addListener(async (info, tab) => {
  if (info.menuItemId !== 'tideloop-add-word' || !info.selectionText) return;
  const { base } = await getAuthConfig();
  const card = await buildEnrichedCard(base, info.selectionText.trim(), '', tab);
  await pushCardsToServer([card]);
});

chrome.runtime.onMessage.addListener((msg, sender, sendResponse) => {
  if (msg.type === 'TIDELOOP_SYNC_WEB_AUTH') {
    chrome.storage.local.set({
      serverBaseUrl: msg.serverBaseUrl,
      accessToken: msg.accessToken,
      username: msg.username || '',
    });
    sendResponse({ ok: true });
    return false;
  }

  if (msg.type === 'LEXI_LOOKUP') {
    getAuthConfig().then(async ({ base }) => {
      try {
        const r = await fetch(`${base}/v1/dictionary/lookup?word=${encodeURIComponent(msg.word)}`);
        sendResponse({ ok: r.ok, data: await r.json() });
      } catch (e) {
        sendResponse({ ok: false, error: e.message });
      }
    });
    return true;
  }

  if (msg.type === 'LEXI_SAVE_WORD') {
    getAuthConfig().then(async ({ base }) => {
      const card = await buildEnrichedCard(base, msg.word, msg.sentence, sender.tab);
      const pushed = await pushCardsToServer([card]);
      sendResponse({ ...pushed, word: card.word });
    });
    return true;
  }

  if (msg.type === 'TIDELOOP_CAPTURE_YOUTUBE') {
    getAuthConfig().then(async ({ base }) => {
      try {
        const exRes = await fetch(`${base}/v1/capture/extract`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            url: msg.url || '',
            title: msg.title || 'YouTube 字幕',
            rawText: msg.captionText || '',
            sourceType: 'youtube',
            maxItems: 6,
          }),
        });
        const exData = exRes.ok ? await exRes.json() : { candidates: [] };
        const now = Date.now();
        let cards = (exData.candidates || []).slice(0, 5).map((c, idx) => ({
          id: `yt_${now}_${idx}_${Math.random().toString(36).slice(2, 5)}`,
          word: c.word,
          phonetic: c.phonetic || '',
          meaning: c.meaning || 'YouTube 字幕提词',
          sentence: c.sentence || msg.captionText || '',
          sentenceZh: c.sentenceZh || '',
          cefrLevel: c.cefrLevel || 'B2',
          sourceType: 'youtube',
          sourceLabel: (msg.title || 'YouTube 字幕').slice(0, 60),
          sourceUrl: msg.url || '',
          fsrsState: 'new',
          stability: 1.0,
          difficulty: 5.0,
          reps: 0,
          lapses: 0,
          dueAtMs: now - 1000,
          lastReviewedAtMs: now,
          createdAtMs: now,
          updatedAtMs: now,
          version: 1,
          originDeviceId: 'browser-ext',
        }));

        if (!cards.length && msg.captionText) {
          const tokens = msg.captionText.match(/[A-Za-z]{5,}/g) || [];
          const w = (tokens[0] || 'context').toLowerCase();
          cards = [await buildEnrichedCard(base, w, msg.captionText, sender.tab)];
        }

        if (!cards.length) {
          sendResponse({ ok: false, error: '当前页面未检测到英文字幕文本' });
          return;
        }
        const pushed = await pushCardsToServer(cards);
        sendResponse({ ...pushed, words: cards.map((c) => c.word) });
      } catch (e) {
        sendResponse({ ok: false, error: e.message });
      }
    });
    return true;
  }
});
