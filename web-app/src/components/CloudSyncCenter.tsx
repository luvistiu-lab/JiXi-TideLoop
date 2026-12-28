import React, { useEffect, useState } from 'react';
import QRCode from 'qrcode';
import {
  Cloud, Github, Heart, Key, RefreshCw, Shield, Smartphone, Wifi, Sparkles, Palette
} from 'lucide-react';
import { AiConfig, AppState, ContractMode, SyncMeta, ThemeName } from '../types';
import { apiJson, buildCloudSnapshot, mergeCloudSnapshot } from '../lib/api';

interface Props {
  state: AppState;
  syncMeta: SyncMeta;
  wsConnected: boolean;
  onUpdateSyncMeta: (patch: Partial<SyncMeta>) => void;
  onSyncNow: () => void;
  onAuth: (mode: 'register' | 'login', username: string, password: string, serverUrl: string) => void;
  onMergeState: (nextState: AppState) => void;
  onUpdateProfile: (patch: Partial<AppState['profile']>) => void;
  onUpdateDiscipline: (patch: Partial<AppState['discipline']>) => void;
  onUpdateAiConfig: (cfg: AiConfig) => void;
  onBuyShopItem: (item: 'shield' | 'heal' | 'forest' | 'parchment') => void;
  showToast: (msg: string, type?: 'info' | 'success' | 'warn' | 'danger') => void;
}

export const CloudSyncCenter: React.FC<Props> = ({
  state,
  syncMeta,
  wsConnected,
  onUpdateSyncMeta,
  onSyncNow,
  onAuth,
  onMergeState,
  onUpdateProfile,
  onUpdateDiscipline,
  onUpdateAiConfig,
  onBuyShopItem,
  showToast,
}) => {
  const [lanUrls, setLanUrls] = useState<string[]>([]);
  const [apkUrls, setApkUrls] = useState<string[]>([]);
  const [apkQrUrl, setApkQrUrl] = useState<string>('');
  const [apkSizeMb, setApkSizeMb] = useState<string>('');
  const [qrDataUrl, setQrDataUrl] = useState<string>('');
  const [srvUrlInput, setSrvUrlInput] = useState<string>(syncMeta.serverUrl);
  const [usernameInput, setUsernameInput] = useState<string>(syncMeta.username);
  const [passwordInput, setPasswordInput] = useState<string>('');
  const [aiCfg, setAiCfg] = useState<AiConfig>(state.aiConfig);
  const [cloudBusy, setCloudBusy] = useState<boolean>(false);

  useEffect(() => {
    apiJson<{ lanUrls: string[]; apkAvailable?: boolean; apkUrls?: string[]; apkSizeBytes?: number }>(syncMeta.serverUrl, '/v1/system/info')
      .then((res) => {
        const urls = res.lanUrls || [];
        setLanUrls(urls);
        const target = urls[0] || syncMeta.serverUrl || window.location.origin;
        QRCode.toDataURL(target, { width: 176, margin: 1 })
          .then(setQrDataUrl)
          .catch(() => {});
        const aUrls = res.apkUrls || [];
        setApkUrls(aUrls);
        if (res.apkAvailable && aUrls.length > 0) {
          setApkSizeMb(res.apkSizeBytes ? (res.apkSizeBytes / (1024 * 1024)).toFixed(1) : '10.8');
          QRCode.toDataURL(aUrls[0], { width: 176, margin: 1 })
            .then(setApkQrUrl)
            .catch(() => {});
        }
      })
      .catch(() => {
        QRCode.toDataURL(window.location.origin, { width: 176, margin: 1 })
          .then(setQrDataUrl)
          .catch(() => {});
      });
  }, [syncMeta.serverUrl]);

  const runGistSync = async () => {
    if (!syncMeta.gistToken) return showToast('请填写 GitHub Personal Access Token (gist 权限)', 'warn');
    setCloudBusy(true);
    try {
      const res = await apiJson<{ gistId: string; merged: any }>(syncMeta.serverUrl, '/v1/cloud/gist', {
        method: 'POST',
        body: JSON.stringify({
          token: syncMeta.gistToken,
          gistId: syncMeta.gistId,
          snapshot: buildCloudSnapshot(state),
        }),
      });
      onUpdateSyncMeta({ gistId: res.gistId });
      onMergeState(mergeCloudSnapshot(state, res.merged));
      showToast(`GitHub Gist 私人云双向合并成功！(Gist: ${res.gistId.slice(0, 8)}...)`, 'success');
    } catch (e: any) {
      showToast(`Gist 同步失败：${e.message}`, 'danger');
    } finally {
      setCloudBusy(false);
    }
  };

  const runWebDavSync = async () => {
    if (!syncMeta.webdavUrl || !syncMeta.webdavUser || !syncMeta.webdavPass) {
      return showToast('请填写完整的 WebDAV 地址、用户名与应用密码', 'warn');
    }
    setCloudBusy(true);
    try {
      const res = await apiJson<{ merged: any }>(syncMeta.serverUrl, '/v1/cloud/webdav', {
        method: 'POST',
        body: JSON.stringify({
          url: syncMeta.webdavUrl,
          username: syncMeta.webdavUser,
          password: syncMeta.webdavPass,
          snapshot: buildCloudSnapshot(state),
        }),
      });
      onMergeState(mergeCloudSnapshot(state, res.merged));
      showToast('WebDAV（坚果云/Nextcloud）双向同步成功！', 'success');
    } catch (e: any) {
      showToast(`WebDAV 同步失败：${e.message}`, 'danger');
    } finally {
      setCloudBusy(false);
    }
  };

  return (
    <div className="flex flex-col gap-4 fade-in">
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-4">
        {/* Mobile QR Connection + Android Native APK Download */}
        <div className="lg:col-span-5 surface-card rounded-2xl p-5 flex flex-col gap-3">
          <div className="flex items-center gap-2">
            <Smartphone className="w-5 h-5 text-[var(--accent)]" />
            <h3 className="font-bold text-sm">手机端安装与扫码直连</h3>
          </div>

          {apkQrUrl && (
            <div className="surface-well rounded-2xl p-3.5 flex flex-col sm:flex-row items-center gap-3.5 border border-[var(--accent)]/40">
              <img src={apkQrUrl} alt="Android APK QR" className="w-28 h-28 rounded-xl bg-white p-1.5 shrink-0" />
              <div className="flex flex-col gap-1.5 text-xs min-w-0">
                <div className="flex items-center gap-1.5">
                  <span className="font-bold">Android 原生 APK 扫码直装</span>
                  <span className="badge-accent px-1.5 py-0.5 rounded text-[10px] font-mono">{apkSizeMb} MB</span>
                </div>
                <span className="text-[11px] text-muted leading-snug">
                  手机连同一 Wi-Fi 用系统相机/浏览器扫码，即可下载安装纯原生 Jetpack Compose 客户端。
                </span>
                <a
                  href={apkUrls[0] || '/download/android.apk'}
                  className="btn-accent px-3 py-1.5 rounded-lg text-[11px] font-semibold inline-flex items-center justify-center w-fit mt-0.5"
                >
                  直接下载 Android .apk
                </a>
              </div>
            </div>
          )}

          <p className="text-xs text-muted leading-relaxed">
            或扫码打开 记汐 TideLoop Web/PWA 移动版（iOS Safari / 鸿蒙 / 安卓浏览器均支持「添加到主屏幕」）。
          </p>
          <div className="flex flex-col sm:flex-row items-center gap-4 surface-subtle rounded-2xl p-3.5">
            {qrDataUrl && <img src={qrDataUrl} alt="LAN QR" className="w-28 h-28 rounded-xl bg-white p-1.5 shrink-0" />}
            <div className="flex flex-col gap-1.5 text-xs min-w-0">
              <span className="font-semibold">可用局域网地址：</span>
              {lanUrls.length > 0 ? (
                lanUrls.slice(0, 3).map((u) => (
                  <code key={u} className="surface-card px-2 py-1 rounded text-[11px] font-mono break-all">
                    {u}
                  </code>
                ))
              ) : (
                <code className="surface-card px-2 py-1 rounded text-[11px] font-mono break-all">
                  {window.location.origin}
                </code>
              )}
              <span className="text-[11px] text-muted mt-0.5">
                Android 客户端「多端与设置」里填入上方地址即可实时双向增量同步。
              </span>
            </div>
          </div>
        </div>

        {/* Real-time Account + WebSocket Sync */}
        <div className="lg:col-span-7 surface-card rounded-2xl p-5 flex flex-col gap-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="font-bold text-sm flex items-center gap-2">
              <Cloud className="w-4 h-4 text-[var(--accent)]" /> 记汐 TideLoop 实时云端增量同步
            </h3>
            <span className={`text-[11px] px-2.5 py-1 rounded-full font-semibold inline-flex items-center gap-1 ${
              wsConnected ? 'bg-emerald-500/15 text-emerald-600' : 'surface-subtle text-muted'
            }`}>
              <Wifi className="w-3 h-3" /> {wsConnected ? 'WebSocket 实时在线' : syncMeta.token ? '已登录 (HTTP 同步)' : '未登录'}
            </span>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
            <input
              value={srvUrlInput}
              onChange={(e) => setSrvUrlInput(e.target.value)}
              placeholder="同步服务器地址"
              className="surface-subtle rounded-xl px-3 py-2 text-xs outline-none"
            />
            <input
              value={usernameInput}
              onChange={(e) => setUsernameInput(e.target.value)}
              placeholder="用户名"
              className="surface-subtle rounded-xl px-3 py-2 text-xs outline-none"
            />
            <input
              type="password"
              value={passwordInput}
              onChange={(e) => setPasswordInput(e.target.value)}
              placeholder="密码 (至少4位)"
              className="surface-subtle rounded-xl px-3 py-2 text-xs outline-none"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              onClick={() => onAuth('register', usernameInput, passwordInput, srvUrlInput)}
              className="surface-subtle px-3.5 py-2 rounded-xl text-xs font-semibold"
            >
              注册并登录
            </button>
            <button
              onClick={() => onAuth('login', usernameInput, passwordInput, srvUrlInput)}
              className="surface-subtle px-3.5 py-2 rounded-xl text-xs font-semibold"
            >
              登录账号
            </button>
            <button
              onClick={onSyncNow}
              className="btn-accent px-4 py-2 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5"
            >
              <RefreshCw className="w-3.5 h-3.5" /> 立即双向同步 (游标 #{syncMeta.cursor})
            </button>
            <label className="text-xs flex items-center gap-1.5 ml-auto cursor-pointer">
              <input
                type="checkbox"
                checked={syncMeta.autoSync}
                onChange={(e) => onUpdateSyncMeta({ autoSync: e.target.checked })}
                className="accent-[var(--accent)]"
              />
              <span>学习后自动云同步</span>
            </label>
          </div>

          {/* Serverless Personal Cloud (GitHub Gist & WebDAV) */}
          <div className="border-t border-[var(--border-color)] pt-3 mt-1 grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div className="surface-subtle rounded-xl p-3 flex flex-col gap-2">
              <div className="text-xs font-bold flex items-center gap-1.5">
                <Github className="w-3.5 h-3.5" /> 免服务器同步 · GitHub 私有 Gist
              </div>
              <input
                type="password"
                value={syncMeta.gistToken}
                onChange={(e) => onUpdateSyncMeta({ gistToken: e.target.value })}
                placeholder="GitHub PAT (需勾选 gist 权限)"
                className="surface-card rounded-lg px-2.5 py-1.5 text-[11px] outline-none"
              />
              <input
                value={syncMeta.gistId}
                onChange={(e) => onUpdateSyncMeta({ gistId: e.target.value })}
                placeholder="Gist ID (留空首次自动创建)"
                className="surface-card rounded-lg px-2.5 py-1.5 text-[11px] outline-none"
              />
              <button
                onClick={runGistSync}
                disabled={cloudBusy}
                className="btn-accent py-1.5 rounded-lg text-[11px] font-semibold"
              >
                同步到 GitHub Gist
              </button>
            </div>

            <div className="surface-subtle rounded-xl p-3 flex flex-col gap-2">
              <div className="text-xs font-bold flex items-center gap-1.5">
                <Cloud className="w-3.5 h-3.5" /> 坚果云 / Nextcloud WebDAV 同步
              </div>
              <input
                value={syncMeta.webdavUrl}
                onChange={(e) => onUpdateSyncMeta({ webdavUrl: e.target.value })}
                placeholder="https://dav.jianguoyun.com/dav/TideLoop"
                className="surface-card rounded-lg px-2.5 py-1.5 text-[11px] outline-none"
              />
              <div className="grid grid-cols-2 gap-1.5">
                <input
                  value={syncMeta.webdavUser}
                  onChange={(e) => onUpdateSyncMeta({ webdavUser: e.target.value })}
                  placeholder="账号邮箱"
                  className="surface-card rounded-lg px-2 py-1.5 text-[11px] outline-none"
                />
                <input
                  type="password"
                  value={syncMeta.webdavPass}
                  onChange={(e) => onUpdateSyncMeta({ webdavPass: e.target.value })}
                  placeholder="应用密码"
                  className="surface-card rounded-lg px-2 py-1.5 text-[11px] outline-none"
                />
              </div>
              <button
                onClick={runWebDavSync}
                disabled={cloudBusy}
                className="btn-accent py-1.5 rounded-lg text-[11px] font-semibold"
              >
                同步到 WebDAV 网盘
              </button>
            </div>
          </div>
        </div>
      </div>

      {/* Bottom Settings: FSRS, AI BYOK, Contracts & Themes */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="surface-card rounded-2xl p-5 flex flex-col gap-4">
          <h3 className="font-bold text-sm flex items-center gap-2">
            <Sparkles className="w-4 h-4 text-[var(--accent)]" /> 算法参数与 AI 增强 (BYOK)
          </h3>

          <div className="surface-subtle rounded-xl p-3.5 flex flex-col gap-2">
            <div className="flex justify-between text-xs font-semibold">
              <span>FSRS-5 目标记忆保持率</span>
              <span className="text-[var(--accent)] tabular-nums">
                {Math.round((state.profile.desiredRetention || 0.9) * 100)}%
              </span>
            </div>
            <input
              type="range"
              min={80}
              max={97}
              value={Math.round((state.profile.desiredRetention || 0.9) * 100)}
              onChange={(e) => onUpdateProfile({ desiredRetention: parseInt(e.target.value, 10) / 100 })}
              className="w-full accent-[var(--accent)]"
            />
            <div className="flex justify-between text-[11px] text-muted">
              <span>目标考试：{state.profile.targetExam}</span>
              <select
                value={state.profile.targetExam}
                onChange={(e) => onUpdateProfile({ targetExam: e.target.value })}
                className="surface-card rounded-lg px-2 py-0.5 text-xs outline-none"
              >
                {['CET4', 'CET6', 'KAOYAN', 'IELTS', 'TOEFL', 'GRE'].map((ex) => (
                  <option key={ex} value={ex}>{ex}</option>
                ))}
              </select>
            </div>
          </div>

          <div className="flex flex-col gap-2">
            <div className="text-xs font-semibold flex items-center gap-1.5">
              <Key className="w-3.5 h-3.5" /> 自定义 AI 接口 (支持 DeepSeek / OpenAI / Gemini / Ollama)
            </div>
            <input
              value={aiCfg.baseUrl}
              onChange={(e) => setAiCfg({ ...aiCfg, baseUrl: e.target.value })}
              placeholder="Base URL，如 https://api.deepseek.com/v1"
              className="surface-subtle rounded-xl px-3 py-2 text-xs outline-none"
            />
            <div className="grid grid-cols-2 gap-2">
              <input
                type="password"
                value={aiCfg.apiKey}
                onChange={(e) => setAiCfg({ ...aiCfg, apiKey: e.target.value })}
                placeholder="API Key (sk-...)"
                className="surface-subtle rounded-xl px-3 py-2 text-xs outline-none"
              />
              <input
                value={aiCfg.model}
                onChange={(e) => setAiCfg({ ...aiCfg, model: e.target.value })}
                placeholder="模型名 (如 deepseek-chat)"
                className="surface-subtle rounded-xl px-3 py-2 text-xs outline-none"
              />
            </div>
            <button
              onClick={() => {
                onUpdateAiConfig(aiCfg);
                showToast('AI 配置已保存', 'success');
              }}
              className="btn-accent py-2 rounded-xl text-xs font-semibold"
            >
              保存 AI 配置
            </button>
          </div>
        </div>

        {/* Gamification Contracts, Shop & Themes */}
        <div className="surface-card rounded-2xl p-5 flex flex-col gap-4">
          <h3 className="font-bold text-sm flex items-center gap-2">
            <Shield className="w-4 h-4 text-[var(--accent)]" /> 奖惩契约、护盾商店与主题皮肤
          </h3>

          <div className="grid grid-cols-3 gap-2">
            {(
              [
                ['gentle', '温和潮汐', '0 退潮扣减'],
                ['standard', '标准契约', '错 -10% 潮位'],
                ['strict', '深海冲刺', '错 -20% 潮位'],
              ] as [ContractMode, string, string][]
            ).map(([k, title, desc]) => (
              <button
                key={k}
                onClick={() => onUpdateDiscipline({ contract: k })}
                className={`rounded-xl p-2.5 text-left border transition ${
                  state.discipline.contract === k
                    ? 'border-[var(--accent)] bg-[var(--accent-soft)]'
                    : 'surface-subtle border-transparent'
                }`}
              >
                <div className="text-xs font-bold">{title}</div>
                <div className="text-[10px] text-muted mt-0.5">{desc}</div>
              </button>
            ))}
          </div>

          <div className="grid grid-cols-2 gap-2">
            <button
              onClick={() => onBuyShopItem('shield')}
              className="surface-subtle rounded-xl p-3 text-left hover:opacity-90 transition"
            >
              <div className="text-xs font-bold flex items-center justify-between">
                <span>防退潮护堤</span>
                <span className="text-[var(--accent)]">100 贝币</span>
              </div>
              <div className="text-[10px] text-muted mt-0.5">当前拥有 {state.discipline.shields} 座</div>
            </button>
            <button
              onClick={() => onBuyShopItem('heal')}
              className="surface-subtle rounded-xl p-3 text-left hover:opacity-90 transition"
            >
              <div className="text-xs font-bold flex items-center justify-between">
                <span>涨潮蓄水包 (+40%)</span>
                <span className="text-[var(--accent)]">60 贝币</span>
              </div>
              <div className="text-[10px] text-muted mt-0.5">当前潮位 {state.discipline.hp}/{state.discipline.maxHp}%</div>
            </button>
          </div>

          <div className="flex flex-wrap items-center gap-2 pt-1">
            <span className="text-xs font-semibold inline-flex items-center gap-1">
              <Palette className="w-3.5 h-3.5" /> 界面主题：
            </span>
            {(
              [
                ['default', '暖砂潮汐 (默认)'],
                ['forest', '北欧苔原'],
                ['parchment', '琥珀砂岩'],
                ['dark', '暗夜深汐'],
              ] as [ThemeName, string][]
            ).map(([t, label]) => (
              <button
                key={t}
                onClick={() => onUpdateDiscipline({ theme: t })}
                className={`px-2.5 py-1 rounded-lg text-[11px] font-semibold ${
                  state.discipline.theme === t ? 'btn-accent' : 'surface-subtle text-muted'
                }`}
              >
                {label}
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
};
