import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Eye,
  EyeOff,
  Power,
  RefreshCw,
  Router,
  Settings,
  Smartphone,
  Wifi,
} from 'lucide-react';
import {
  ConnectedDevice,
  LineHistoryPoint,
  NetworkValidators,
  QuotaConfig,
  RouterConnectionSettings,
  RouterSnapshot,
  ThemeMode,
  WifiUpdate,
} from './data/routerModels';
import { RouterClient } from './data/routerClient';
import { MockRouterClient } from './data/mockRouterClient';
import { ZteH188aClient } from './data/zteH188aClient';
import {
  NetworkDiagnostics,
  PingTargetResult,
} from './data/networkDiagnostics';
import { credentialsStore } from './data/credentialsStore';
import { StatusPill } from './components/RouterComponents';
import {
  BlockDeviceDialog,
  ManualBlockMacDialog,
  QuotaEditorDialog,
  RebootRouterDialog,
  ReconnectWanDialog,
  RenameDeviceDialog,
} from './components/RouterDialogs';
import { OverviewTab } from './components/tabs/OverviewTab';
import { WifiTab } from './components/tabs/WifiTab';
import { DevicesDnsTab } from './components/tabs/DevicesDnsTab';
import { SettingsTab } from './components/tabs/SettingsTab';

enum RouterTab {
  OVERVIEW = 'OVERVIEW',
  WIFI = 'WIFI',
  DEVICES_DNS = 'DEVICES_DNS',
  SETTINGS = 'SETTINGS',
}

const MAX_HISTORY_POINTS = 14;

const TABS: Array<{ id: RouterTab; label: string; icon: typeof Router }> = [
  { id: RouterTab.OVERVIEW, label: 'الرئيسية', icon: Router },
  { id: RouterTab.WIFI, label: 'الواي فاي', icon: Wifi },
  { id: RouterTab.DEVICES_DNS, label: 'الأجهزة وDNS', icon: Smartphone },
  { id: RouterTab.SETTINGS, label: 'الإعدادات', icon: Settings },
];

function createClient(settings: RouterConnectionSettings): RouterClient {
  if (
    settings.useDemoMode ||
    !NetworkValidators.isSupportedGatewayIp(settings.gatewayIp)
  ) {
    return new MockRouterClient();
  }
  return new ZteH188aClient(
    settings.gatewayIp,
    settings.username,
    () => credentialsStore.loadPassword(),
  );
}

export function App() {
  const [selectedTab, setSelectedTab] = useState<RouterTab>(RouterTab.OVERVIEW);
  const [connectionSettings, setConnectionSettings] =
    useState<RouterConnectionSettings>(() => credentialsStore.loadSettings());
  const [deviceAliases, setDeviceAliases] = useState<Record<string, string>>(
    () => credentialsStore.loadDeviceAliases(),
  );
  const [snapshot, setSnapshot] = useState<RouterSnapshot | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isBusy, setIsBusy] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [hideSensitiveInfo, setHideSensitiveInfo] = useState(true);
  const [testResultMessage, setTestResultMessage] = useState<string | null>(
    null,
  );
  const [testResultIsSuccess, setTestResultIsSuccess] = useState<
    boolean | null
  >(null);
  const [pingResults, setPingResults] = useState<PingTargetResult[]>([]);
  const [isPinging, setIsPinging] = useState(false);
  const [wifiSaveCount, setWifiSaveCount] = useState(0);
  const [lineHistory, setLineHistory] = useState<LineHistoryPoint[]>([]);
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  // Dialog states
  const [showRebootDialog, setShowRebootDialog] = useState(false);
  const [showReconnectDialog, setShowReconnectDialog] = useState(false);
  const [showManualBlockDialog, setShowManualBlockDialog] = useState(false);
  const [showQuotaDialog, setShowQuotaDialog] = useState(false);
  const [deviceToBlock, setDeviceToBlock] = useState<ConnectedDevice | null>(
    null,
  );
  const [deviceToRename, setDeviceToRename] = useState<ConnectedDevice | null>(
    null,
  );

  const clientRef = useRef<RouterClient>(createClient(connectionSettings));
  const toastTimerRef = useRef<number | null>(null);
  const requestIdRef = useRef(0);

  const postMessage = useCallback((message: string) => {
    setToastMessage(message);
    if (toastTimerRef.current !== null) {
      window.clearTimeout(toastTimerRef.current);
    }
    toastTimerRef.current = window.setTimeout(() => {
      setToastMessage(null);
      toastTimerRef.current = null;
    }, 3200);
  }, []);

  // Apply light / dark / AMOLED classes to <html>
  useEffect(() => {
    const root = document.documentElement;
    const media = window.matchMedia('(prefers-color-scheme: dark)');

    const applyTheme = () => {
      const isDark =
        connectionSettings.themeMode === ThemeMode.DARK ||
        (connectionSettings.themeMode === ThemeMode.SYSTEM && media.matches);
      root.classList.toggle('dark', isDark);
      root.classList.toggle('amoled', isDark && connectionSettings.amoledBlack);
    };

    applyTheme();
    if (connectionSettings.themeMode === ThemeMode.SYSTEM) {
      media.addEventListener('change', applyTheme);
      return () => media.removeEventListener('change', applyTheme);
    }
  }, [connectionSettings.themeMode, connectionSettings.amoledBlack]);

  const refresh = useCallback(async (resetSnapshot = false) => {
    const myId = ++requestIdRef.current;
    setIsLoading(true);
    setLoadError(null);
    if (resetSnapshot) {
      setSnapshot(null);
    }
    try {
      const snap = await clientRef.current.snapshot();
      if (myId !== requestIdRef.current) return;
      setSnapshot(snap);
      setLoadError(null);
      setIsLoading(false);
      setLineHistory((prev) => {
        const base = resetSnapshot ? [] : prev;
        const point: LineHistoryPoint = {
          downstreamMbps: snap.dsl.downstreamMbps,
          upstreamMbps: snap.dsl.upstreamMbps,
          noiseMarginDb: snap.dsl.noiseMarginDb,
          timestampMs: snap.capturedAtMs,
        };
        return [...base, point].slice(-MAX_HISTORY_POINTS);
      });
    } catch (err) {
      if (myId !== requestIdRef.current) return;
      setIsLoading(false);
      setLoadError(
        err instanceof Error && err.message
          ? err.message
          : 'تعذر الاتصال بالراوتر.',
      );
    }
  }, []);

  useEffect(() => {
    refresh(false);
  }, [refresh]);

  // Auto-refresh loop
  useEffect(() => {
    const sec = connectionSettings.autoRefreshSeconds;
    if (sec <= 0) return;
    const id = window.setInterval(() => {
      if (!isBusy && !isLoading) {
        refresh(false);
      }
    }, sec * 1000);
    return () => window.clearInterval(id);
  }, [connectionSettings.autoRefreshSeconds, isBusy, isLoading, refresh]);

  const resolveDisplayName = useCallback(
    (device: ConnectedDevice) => {
      const normalized = NetworkValidators.normalizeMac(device.macAddress);
      return deviceAliases[normalized] ?? device.name;
    },
    [deviceAliases],
  );

  const handleSaveWifi = useCallback(
    async (update: WifiUpdate) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.updateWifi(update);
      setIsBusy(false);
      if (res.ok) {
        setWifiSaveCount((c) => c + 1);
        postMessage('تم تحديث إعدادات الواي فاي بنجاح.');
        await refresh(false);
      } else {
        postMessage(`تعذر الحفظ: ${res.error}`);
      }
    },
    [isBusy, postMessage, refresh],
  );

  const handleApplyDns = useCallback(
    async (primary: string, secondary: string) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.updateDns(primary, secondary);
      setIsBusy(false);
      if (res.ok) {
        postMessage(`تم تحديث DNS إلى ${primary}`);
        await refresh(false);
      } else {
        postMessage(`تعذر تحديث DNS: ${res.error}`);
      }
    },
    [isBusy, postMessage, refresh],
  );

  const handleSetDeviceBlocked = useCallback(
    async (macAddress: string, displayName: string, blocked: boolean) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.setDeviceBlocked(macAddress, blocked);
      setIsBusy(false);
      if (res.ok) {
        postMessage(
          blocked ? `تم حظر ${displayName}` : `تم فك حظر ${displayName}`,
        );
        await refresh(false);
      } else {
        postMessage(
          blocked
            ? `تعذر حظر الجهاز: ${res.error}`
            : `تعذر فك الحظر: ${res.error}`,
        );
      }
    },
    [isBusy, postMessage, refresh],
  );

  const handleSaveDeviceAlias = useCallback(
    (macAddress: string, alias: string) => {
      credentialsStore.saveDeviceAlias(macAddress, alias);
      setDeviceAliases(credentialsStore.loadDeviceAliases());
      postMessage(
        alias.trim() === ''
          ? 'تمت استعادة الاسم الأصلي للجهاز.'
          : 'تم حفظ اسم الجهاز.',
      );
    },
    [postMessage],
  );

  const handleReconnectWan = useCallback(async () => {
    if (isBusy) return;
    const wasMock = snapshot?.isMockData === true;
    setIsBusy(true);
    const res = await clientRef.current.reconnectWan();
    setIsBusy(false);
    if (res.ok) {
      postMessage(
        wasMock
          ? 'تمت محاكاة تغيير WAN IP (وضع المعاينة).'
          : 'تم إرسال أمر إعادة ربط الإنترنت. جاري التحديث…',
      );
      await refresh(false);
    } else {
      postMessage(`تعذر إعادة الربط: ${res.error}`);
    }
  }, [isBusy, snapshot?.isMockData, postMessage, refresh]);

  const handleRebootRouter = useCallback(async () => {
    if (isBusy) return;
    const wasMock = snapshot?.isMockData === true;
    setIsBusy(true);
    const res = await clientRef.current.reboot();
    setIsBusy(false);
    if (res.ok) {
      if (!wasMock) {
        setLoadError('جارٍ إعادة تشغيل الراوتر… انتظر دقيقة ثم اضغط تحديث.');
      }
      postMessage(
        wasMock
          ? 'تمت محاكاة إعادة التشغيل (وضع المعاينة).'
          : 'تم إرسال أمر إعادة التشغيل للراوتر.',
      );
    } else {
      postMessage(`فشل إعادة التشغيل: ${res.error}`);
    }
  }, [isBusy, snapshot?.isMockData, postMessage]);

  const handleSaveConnectionSettings = useCallback(
    async (
      gatewayIp: string,
      username: string,
      newPassword: string | null,
      useDemoMode: boolean,
    ) => {
      credentialsStore.saveSettings(
        gatewayIp,
        username,
        newPassword,
        useDemoMode,
      );
      const updated = credentialsStore.loadSettings();
      clientRef.current = createClient(updated);
      setConnectionSettings(updated);
      setTestResultMessage(null);
      setTestResultIsSuccess(null);
      setPingResults([]);
      postMessage(
        useDemoMode
          ? 'تم تفعيل وضع المعاينة التجريبي.'
          : 'تم حفظ الإعدادات وتحديث الاتصال.',
      );
      await refresh(true);
    },
    [postMessage, refresh],
  );

  const handleTestConnectionDraft = useCallback(
    async (
      gatewayIp: string,
      username: string,
      typedPassword: string | null,
      useDemoMode: boolean,
    ) => {
      if (isBusy) return;
      setIsBusy(true);
      setTestResultMessage(null);
      setTestResultIsSuccess(null);
      try {
        const probeClient: RouterClient = useDemoMode
          ? new MockRouterClient()
          : new ZteH188aClient(
              gatewayIp,
              username,
              () => typedPassword || credentialsStore.loadPassword(),
            );
        const res = await probeClient.testConnection();
        if (res.ok) {
          const st = res.value;
          setTestResultMessage(
            `نجح الاتصال: ${st.model} (${st.firmware}) • وقت التشغيل ${st.uptime}`,
          );
          setTestResultIsSuccess(true);
        } else {
          setTestResultMessage(`فشل الاختبار: ${res.error}`);
          setTestResultIsSuccess(false);
        }
      } finally {
        setIsBusy(false);
      }
    },
    [isBusy],
  );

  const handleThemeModeChange = useCallback((mode: ThemeMode) => {
    credentialsStore.saveThemeMode(mode);
    setConnectionSettings(credentialsStore.loadSettings());
  }, []);

  const handleAmoledBlackChange = useCallback((enabled: boolean) => {
    credentialsStore.saveAmoledBlack(enabled);
    setConnectionSettings(credentialsStore.loadSettings());
  }, []);

  const handleAutoRefreshChange = useCallback(
    (seconds: number) => {
      credentialsStore.saveAutoRefreshSeconds(seconds);
      const updated = credentialsStore.loadSettings();
      setConnectionSettings(updated);
      postMessage(
        updated.autoRefreshSeconds === 0
          ? 'تم إيقاف التحديث التلقائي.'
          : `التحديث التلقائي كل ${updated.autoRefreshSeconds} ثانية.`,
      );
    },
    [postMessage],
  );

  const handleSaveQuota = useCallback(
    (quota: QuotaConfig) => {
      credentialsStore.saveQuotaConfig(quota);
      setConnectionSettings(credentialsStore.loadSettings());
      postMessage('تم تحديث بيانات الباقة الشهرية.');
    },
    [postMessage],
  );

  const handleClearAliases = useCallback(() => {
    credentialsStore.clearAllDeviceAliases();
    setDeviceAliases({});
    postMessage('تم مسح جميع أسماء الأجهزة المخصصة.');
  }, [postMessage]);

  const handleClearPassword = useCallback(() => {
    credentialsStore.clearPassword();
    const updated = credentialsStore.loadSettings();
    clientRef.current = createClient(updated);
    setConnectionSettings(updated);
    postMessage('تم مسح كلمة السر المحفوظة.');
    if (!updated.useDemoMode) {
      refresh(true);
    }
  }, [postMessage, refresh]);

  const handleRunPing = useCallback(async () => {
    setIsPinging(true);
    try {
      const results = await NetworkDiagnostics.measureLatencies(
        connectionSettings.gatewayIp,
      );
      setPingResults(results);
    } finally {
      setIsPinging(false);
    }
  }, [connectionSettings.gatewayIp]);

  return (
    <div className="min-h-screen bg-[var(--background)] text-[var(--on-background)] flex flex-col">
      {/* Dialogs */}
      {showQuotaDialog && (
        <QuotaEditorDialog
          initialQuota={connectionSettings.quota}
          onConfirm={(q) => {
            handleSaveQuota(q);
            setShowQuotaDialog(false);
          }}
          onDismiss={() => setShowQuotaDialog(false)}
        />
      )}

      {deviceToRename && (
        <RenameDeviceDialog
          device={deviceToRename}
          initialAlias={
            deviceAliases[
              NetworkValidators.normalizeMac(deviceToRename.macAddress)
            ] ?? ''
          }
          onConfirm={(alias) => {
            handleSaveDeviceAlias(deviceToRename.macAddress, alias);
            setDeviceToRename(null);
          }}
          onDismiss={() => setDeviceToRename(null)}
        />
      )}

      {deviceToBlock && (
        <BlockDeviceDialog
          device={deviceToBlock}
          displayName={resolveDisplayName(deviceToBlock)}
          onConfirm={() => {
            const target = deviceToBlock;
            setDeviceToBlock(null);
            handleSetDeviceBlocked(
              target.macAddress,
              resolveDisplayName(target),
              true,
            );
          }}
          onDismiss={() => setDeviceToBlock(null)}
        />
      )}

      {showManualBlockDialog && (
        <ManualBlockMacDialog
          onConfirm={(mac) => {
            setShowManualBlockDialog(false);
            handleSetDeviceBlocked(mac, mac, true);
          }}
          onDismiss={() => setShowManualBlockDialog(false)}
        />
      )}

      {showReconnectDialog && (
        <ReconnectWanDialog
          isMockData={snapshot?.isMockData === true}
          onConfirm={() => {
            setShowReconnectDialog(false);
            handleReconnectWan();
          }}
          onDismiss={() => setShowReconnectDialog(false)}
        />
      )}

      {showRebootDialog && (
        <RebootRouterDialog
          isMockData={snapshot?.isMockData === true}
          onConfirm={() => {
            setShowRebootDialog(false);
            handleRebootRouter();
          }}
          onDismiss={() => setShowRebootDialog(false)}
        />
      )}

      {/* Top App Bar */}
      <header className="sticky top-0 z-30 bg-[var(--background)]/92 backdrop-blur-md border-b border-[var(--card-border)]/70">
        <div className="h-[68px] px-4 md:px-6 flex items-center justify-between gap-4">
          <div className="min-w-0">
            <div className="text-[20px] font-bold leading-[25px] text-[var(--on-background)] truncate">
              Router H188A
            </div>
            <div className="flex items-center gap-1.5 mt-0.5">
              <StatusPill
                text={
                  connectionSettings.useDemoMode
                    ? 'وضع المعاينة'
                    : connectionSettings.gatewayIp
                }
                backgroundColor={
                  connectionSettings.useDemoMode
                    ? 'var(--warning-container)'
                    : 'var(--tertiary-container)'
                }
                color={
                  connectionSettings.useDemoMode
                    ? 'var(--on-warning-container)'
                    : 'var(--on-tertiary-container)'
                }
                dotColor={
                  connectionSettings.useDemoMode
                    ? 'var(--warning)'
                    : 'var(--online-dot)'
                }
                monospace={!connectionSettings.useDemoMode}
              />
              {connectionSettings.autoRefreshSeconds > 0 && (
                <StatusPill
                  text={`${connectionSettings.autoRefreshSeconds}s`}
                  backgroundColor="var(--secondary-container)"
                  color="var(--on-secondary-container)"
                  monospace
                />
              )}
            </div>
          </div>

          <div className="flex items-center gap-0.5 shrink-0">
            <button
              type="button"
              aria-label={
                hideSensitiveInfo
                  ? 'إظهار البيانات الحساسة'
                  : 'إخفاء البيانات الحساسة'
              }
              onClick={() => setHideSensitiveInfo((v) => !v)}
              className="w-11 h-11 rounded-full flex items-center justify-center text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] transition-colors cursor-pointer"
            >
              {hideSensitiveInfo ? (
                <EyeOff className="w-[21px] h-[21px]" />
              ) : (
                <Eye className="w-[21px] h-[21px]" />
              )}
            </button>
            <button
              type="button"
              aria-label="تحديث"
              disabled={isLoading || isBusy}
              onClick={() => refresh(false)}
              className="w-11 h-11 rounded-full flex items-center justify-center text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] transition-colors disabled:opacity-50 cursor-pointer"
            >
              {isLoading ? (
                <span className="w-5 h-5 rounded-full border-2 border-[var(--surface-container-highest)] border-t-[var(--primary)] animate-spin" />
              ) : (
                <RefreshCw className="w-[21px] h-[21px]" />
              )}
            </button>
            <button
              type="button"
              aria-label="إعادة تشغيل"
              disabled={snapshot === null || isBusy}
              onClick={() => setShowRebootDialog(true)}
              className="w-11 h-11 rounded-full flex items-center justify-center text-[var(--primary)] hover:bg-[var(--primary-container)]/60 transition-colors disabled:opacity-40 cursor-pointer"
            >
              <Power className="w-[21px] h-[21px]" />
            </button>
          </div>
        </div>
        {isBusy && (
          <div className="h-[3px] w-full bg-[var(--primary-container)] overflow-hidden">
            <div className="h-full w-1/3 bg-[var(--primary)] animate-pulse" />
          </div>
        )}
      </header>

      {/* Body Layout: Navigation Rail on md+, Single Column + Floating Bar on mobile */}
      <div className="flex-1 flex min-h-0">
        {/* Desktop/Tablet Navigation Rail */}
        <aside className="hidden md:flex flex-col items-center gap-2 w-[96px] shrink-0 bg-[var(--surface-container-low)] border-l border-[var(--card-border)] py-4 px-2 sticky top-[68px] h-[calc(100vh-68px)]">
          {TABS.map(({ id, label, icon: Icon }) => {
            const selected = selectedTab === id;
            return (
              <button
                key={id}
                type="button"
                onClick={() => setSelectedTab(id)}
                className="w-full flex flex-col items-center gap-1 py-2 px-1 rounded-[18px] transition-colors cursor-pointer group"
              >
                <span
                  className={`w-14 h-8 rounded-full flex items-center justify-center transition-colors ${
                    selected
                      ? 'bg-[var(--primary-container)] text-[var(--primary)]'
                      : 'text-[var(--on-surface-variant)] group-hover:bg-[var(--surface-container-high)]'
                  }`}
                >
                  <Icon className="w-5 h-5" />
                </span>
                <span
                  className={`text-[11px] leading-tight text-center ${
                    selected
                      ? 'font-bold text-[var(--primary)]'
                      : 'font-medium text-[var(--on-surface-variant)]'
                  }`}
                >
                  {label}
                </span>
              </button>
            );
          })}
        </aside>

        {/* Main Content Area */}
        <main className="flex-1 min-w-0 px-4 pt-3 pb-24 md:pb-8 flex justify-center">
          <div key={selectedTab} className="w-full max-w-[840px] tab-fade-in">
            {selectedTab === RouterTab.OVERVIEW && (
              <OverviewTab
                snapshot={snapshot}
                lineHistory={lineHistory}
                quota={connectionSettings.quota}
                isLoading={isLoading}
                loadError={loadError}
                hideSensitiveInfo={hideSensitiveInfo}
                onCopiedMessage={postMessage}
                onRetry={() => refresh(false)}
                onEditQuota={() => setShowQuotaDialog(true)}
                onOpenSettings={() => setSelectedTab(RouterTab.SETTINGS)}
                onOpenWifi={() => setSelectedTab(RouterTab.WIFI)}
                onOpenDevices={() => setSelectedTab(RouterTab.DEVICES_DNS)}
                onReconnectClick={() => setShowReconnectDialog(true)}
                onRebootClick={() => setShowRebootDialog(true)}
              />
            )}

            {selectedTab === RouterTab.WIFI && (
              <WifiTab
                snapshot={snapshot}
                isBusy={isBusy}
                saveSuccessCount={wifiSaveCount}
                onCopiedMessage={postMessage}
                onSaveWifi={handleSaveWifi}
              />
            )}

            {selectedTab === RouterTab.DEVICES_DNS && (
              <DevicesDnsTab
                snapshot={snapshot}
                deviceAliases={deviceAliases}
                isBusy={isBusy}
                hideSensitiveInfo={hideSensitiveInfo}
                pingResults={pingResults}
                isPinging={isPinging}
                onCopiedMessage={postMessage}
                onManualBlockClick={() => setShowManualBlockDialog(true)}
                onRenameDevice={(device) => setDeviceToRename(device)}
                onToggleBlock={(device, block) => {
                  if (block) {
                    setDeviceToBlock(device);
                  } else {
                    handleSetDeviceBlocked(
                      device.macAddress,
                      resolveDisplayName(device),
                      false,
                    );
                  }
                }}
                onApplyDns={handleApplyDns}
                onRunPing={handleRunPing}
              />
            )}

            {selectedTab === RouterTab.SETTINGS && (
              <SettingsTab
                connectionSettings={connectionSettings}
                isBusy={isBusy}
                testResultMessage={testResultMessage}
                testResultIsSuccess={testResultIsSuccess}
                aliasCount={Object.keys(deviceAliases).length}
                onSaveAndTest={handleSaveConnectionSettings}
                onTestConnection={handleTestConnectionDraft}
                onThemeModeChange={handleThemeModeChange}
                onAmoledBlackChange={handleAmoledBlackChange}
                onAutoRefreshChange={handleAutoRefreshChange}
                onEditQuota={() => setShowQuotaDialog(true)}
                onClearAliases={handleClearAliases}
                onClearPassword={handleClearPassword}
                onRebootClick={() => setShowRebootDialog(true)}
              />
            )}
          </div>
        </main>
      </div>

      {/* Mobile Floating Glass Bottom Navigation Bar (One UI 9.0) */}
      <nav
        aria-label="التنقل الرئيسي"
        className="md:hidden fixed bottom-0 inset-x-0 z-30 px-3.5 py-2.5 flex justify-center pointer-events-none"
      >
        <div
          style={{ backgroundColor: 'var(--nav-bar-glass)' }}
          className="pointer-events-auto w-full max-w-[520px] rounded-[32px] border border-[var(--card-border)] shadow-lg backdrop-blur-md p-1.5 flex items-center justify-between gap-1"
        >
          {TABS.map(({ id, label, icon: Icon }) => {
            const selected = selectedTab === id;
            return (
              <button
                key={id}
                type="button"
                onClick={() => setSelectedTab(id)}
                className={`flex-1 h-[54px] rounded-[26px] flex flex-col items-center justify-center gap-0.5 transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] text-[var(--primary)]'
                    : 'text-[var(--on-surface-variant)]'
                }`}
              >
                <Icon className="w-[21px] h-[21px]" />
                <span
                  className={`text-[11px] leading-[14px] whitespace-nowrap truncate max-w-full px-1 ${
                    selected ? 'font-bold' : 'font-medium'
                  }`}
                >
                  {label}
                </span>
              </button>
            );
          })}
        </div>
      </nav>

      {/* Snackbar Toast */}
      {toastMessage && (
        <div
          role="status"
          aria-live="polite"
          className="fixed bottom-20 md:bottom-6 left-1/2 -translate-x-1/2 z-50 px-5 py-3 rounded-[16px] bg-[var(--on-background)] text-[var(--background)] text-[13px] font-semibold shadow-xl max-w-[92vw] text-center tab-fade-in"
        >
          {toastMessage}
        </div>
      )}
    </div>
  );
}

export default App;
