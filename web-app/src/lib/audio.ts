export type AmbientKind = 'off' | 'brown' | 'rain' | 'ocean';

let audioCtx: AudioContext | null = null;
let currentSource: AudioNode | null = null;
let currentAudioEl: HTMLAudioElement | null = null;

export function stopSpeaking() {
  if (currentAudioEl) {
    try {
      currentAudioEl.pause();
      currentAudioEl.currentTime = 0;
    } catch {}
    currentAudioEl = null;
  }
  if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
    try {
      window.speechSynthesis.cancel();
    } catch {}
  }
}

export async function speakText(
  text: string,
  accent: 'en-US' | 'en-GB' = 'en-US',
  rate = 1.0,
  serverUrl = ''
): Promise<void> {
  const clean = (text || '').trim();
  if (!clean) return;
  stopSpeaking();

  // Try Neural edge-tts from backend with strict 1.5s timeout so slow/unreachable servers never stall
  if (serverUrl || (typeof location !== 'undefined' && location.protocol.startsWith('http'))) {
    const base = (serverUrl || location.origin).replace(/\/+$/, '');
    try {
      const url = `${base}/v1/tts/speak?text=${encodeURIComponent(clean.slice(0, 420))}&accent=${encodeURIComponent(accent)}&rate=${rate}`;
      const ctrl = new AbortController();
      const timer = setTimeout(() => ctrl.abort(), 1500);
      const resp = await fetch(url, { signal: ctrl.signal });
      clearTimeout(timer);
      if (resp.ok) {
        const blobUrl = URL.createObjectURL(await resp.blob());
        const audio = new Audio(blobUrl);
        audio.onended = () => URL.revokeObjectURL(blobUrl);
        currentAudioEl = audio;
        await audio.play();
        return;
      }
    } catch {
      // Fallback seamlessly to Web Speech API
    }
  }

  if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
    try {
      const u = new SpeechSynthesisUtterance(clean);
      u.lang = accent;
      u.rate = rate;
      window.speechSynthesis.speak(u);
    } catch {}
  }
}

export function setAmbientSoundscape(kind: AmbientKind): boolean {
  if (currentSource) {
    try {
      currentSource.disconnect();
    } catch {}
    currentSource = null;
  }
  if (kind === 'off') return false;

  try {
    const Ctx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
    if (!audioCtx) audioCtx = new Ctx();
    if (audioCtx.state === 'suspended') audioCtx.resume();

    const bufferSize = 3 * audioCtx.sampleRate;
    const buffer = audioCtx.createBuffer(1, bufferSize, audioCtx.sampleRate);
    const out = buffer.getChannelData(0);

    let lastOut = 0;
    for (let i = 0; i < bufferSize; i++) {
      const white = Math.random() * 2 - 1;
      if (kind === 'brown') {
        out[i] = (lastOut + 0.02 * white) / 1.02;
        lastOut = out[i];
        out[i] *= 0.18;
      } else if (kind === 'rain') {
        out[i] = (lastOut + 0.08 * white) / 1.08;
        lastOut = out[i];
        out[i] *= 0.11;
      } else {
        // Ocean wave envelope modulation
        const wave = 0.55 + 0.45 * Math.sin((i / audioCtx.sampleRate) * 0.45);
        out[i] = ((lastOut + 0.03 * white) / 1.03) * 0.2 * wave;
        lastOut = out[i];
      }
    }

    const src = audioCtx.createBufferSource();
    src.buffer = buffer;
    src.loop = true;

    const filter = audioCtx.createBiquadFilter();
    filter.type = 'lowpass';
    filter.frequency.value = kind === 'rain' ? 2400 : kind === 'ocean' ? 900 : 650;

    const gain = audioCtx.createGain();
    gain.gain.value = 0.35;

    src.connect(filter);
    filter.connect(gain);
    gain.connect(audioCtx.destination);
    src.start();
    currentSource = gain;
    return true;
  } catch {
    return false;
  }
}
