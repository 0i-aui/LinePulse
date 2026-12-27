import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Activity,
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
  APP_NAME,
  computeQuotaMetrics,
  ConnectedDevice,
  DailyUsageEntry,
  DeviceCategory,
  DslBaselineSnapshot,
  GuestWifiUpdate,
  LineHistoryPoint,
  MacFilterMode,
  NetworkEvent,
  NetworkEventKind,
  NetworkValidators,
  NextDnsConfig,
  NotificationSettings,
  QuotaConfig,
  RouterConnectionSettings,
  RouterSnapshot,
  ThemeMode,
  WifiScheduleConfig,
  WifiUpdate,
} from './data/routerModels';
import { ZteH188aClient } from './data/zteH188aClient';
import { inferDeviceCategory } from './data/macVendorLookup';
import {
  NetworkDiagnostics,
  PingTargetResult,
  PublicIpInfo,
} from './data/networkDiagnostics';
import { credentialsStore } from './data/credentialsStore';
import { StatusPill } from './components/RouterComponents';
import {
  BlockDeviceDialog,
  MacFilterModeConfirmDialog,
  ManualBlockMacDialog,
  QuotaEditorDialog,
  RebootRouterDialog,
  ReconnectWanDialog,
  RenameDeviceDialog,
} from './components/RouterDialogs';
import { OverviewTab } from './components/tabs/OverviewTab';
import { WifiTab } from './components/tabs/WifiTab';
import { DevicesDnsTab } from './components/tabs/DevicesDnsTab';
import { DiagnosticsTab } from './components/tabs/DiagnosticsTab';
import { SettingsTab } from './components/tabs/SettingsTab';

enum RouterTab {
  OVERVIEW = 'OVERVIEW',
  WIFI = 'WIFI',
  DEVICES = 'DEVICES',
  DIAGNOSTICS = 'DIAGNOSTICS',
  SETTINGS = 'SETTINGS',
}

const MAX_HISTORY_POINTS = 14;

const TABS: Array<{ id: RouterTab; label: string; icon: typeof Router }> = [
  { id: RouterTab.OVERVIEW, label: 'الرئيسية', icon: Router },
  { id: RouterTab.WIFI, label: 'الواي فاي', icon: Wifi },
  { id: RouterTab.DEVICES, label: 'الأجهزة', icon: Smartphone },
  { id: RouterTab.DIAGNOSTICS, label: 'التشخيص', icon: Activity },
  { id: RouterTab.SETTINGS, label: 'الإعدادات', icon: Settings },
];

function createEvent(
  kind: NetworkEventKind,
  title: string,
  detail: string,
  timestampMs = Date.now(),
): NetworkEvent {
  return {
    id: `${timestampMs}-${Math.random().toString(36).slice(2, 8)}`,
    kind,
    title,
    detail,
    timestampMs,
  };
}

function createClient(settings: RouterConnectionSettings): ZteH188aClient {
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
  const [deviceCategories, setDeviceCategories] = useState<
    Record<string, DeviceCategory>
  >(() => credentialsStore.loadDeviceCategories());
  const [trustedMacs, setTrustedMacs] = useState<string[]>(() =>
    credentialsStore.loadTrustedMacs(),
  );
  const [events, setEvents] = useState<NetworkEvent[]>(() =>
    credentialsStore.loadEvents(),
  );
  const [newDeviceMacs, setNewDeviceMacs] = useState<string[]>([]);
  const [dailyUsage, setDailyUsage] = useState<DailyUsageEntry[]>(() =>
    credentialsStore.loadDailyUsage(),
  );
  const [dslBaseline, setDslBaseline] = useState<DslBaselineSnapshot | null>(
    () => credentialsStore.loadDslBaseline(),
  );
  const [wifiSchedule, setWifiSchedule] = useState<WifiScheduleConfig>(() =>
    credentialsStore.loadWifiSchedule(),
  );
  const [notificationSettings, setNotificationSettings] =
    useState<NotificationSettings>(() =>
      credentialsStore.loadNotificationSettings(),
    );
  const [nextDnsConfig, setNextDnsConfig] = useState<NextDnsConfig>(() =>
    credentialsStore.loadNextDnsConfig(),
  );
  const [hasNextDnsToken, setHasNextDnsToken] = useState(
    () => credentialsStore.loadNextDnsLinkToken().length > 0,
  );
  const [isLinkingNextDns, setIsLinkingNextDns] = useState(false);

  const [snapshot, setSnapshot] = useState<RouterSnapshot | null>(null);
  const [isLoading, setIsLoading] = useState(false);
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

  // Real public IP / ISP info
  const [publicIpInfo, setPublicIpInfo] = useState<PublicIpInfo | null>(null);
  const [publicIpError, setPublicIpError] = useState<string | null>(null);
  const [isLoadingPublicIp, setIsLoadingPublicIp] = useState(false);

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
  const [macFilterModeTarget, setMacFilterModeTarget] =
    useState<MacFilterMode | null>(null);

  const clientRef = useRef<ZteH188aClient>(createClient(connectionSettings));
  const toastTimerRef = useRef<number | null>(null);
  const requestIdRef = useRef(0);
  const deviceAliasesRef = useRef(deviceAliases);
  const trustedMacsRef = useRef(trustedMacs);
  const notifRef = useRef(notificationSettings);
  const lastWanIpRef = useRef<string | null>(null);
  const lastScheduleActionRef = useRef<string>('');
  const lastNotifAtRef = useRef<Map<string, number>>(new Map());
  const nextDnsConfigRef = useRef(nextDnsConfig);
  const isLinkingNextDnsRef = useRef(false);

  useEffect(() => {
    deviceAliasesRef.current = deviceAliases;
  }, [deviceAliases]);

  useEffect(() => {
    trustedMacsRef.current = trustedMacs;
  }, [trustedMacs]);

  useEffect(() => {
    notifRef.current = notificationSettings;
  }, [notificationSettings]);

  useEffect(() => {
    nextDnsConfigRef.current = nextDnsConfig;
  }, [nextDnsConfig]);

  const sendBrowserNotification = useCallback((title: string, body: string) => {
    if (!notifRef.current.enabled) return;
    if (typeof Notification === 'undefined') return;
    if (Notification.permission !== 'granted') return;
    const now = Date.now();
    const prev = lastNotifAtRef.current.get(title) ?? 0;
    if (now - prev < 10 * 60 * 1000) return;
    lastNotifAtRef.current.set(title, now);
    try {
      new Notification(title, { body, dir: 'rtl', lang: 'ar' });
    } catch {
      // Ignore environments restricting Notification constructor
    }
  }, []);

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

  const recordEvents = useCallback((incoming: NetworkEvent[]) => {
    if (incoming.length === 0) return;
    const merged = credentialsStore.appendEvents(incoming);
    setEvents(merged);
  }, []);

  const handleSaveNextDnsConfig = useCallback((next: NextDnsConfig) => {
    const saved = credentialsStore.saveNextDnsConfig(next);
    setNextDnsConfig(saved);
  }, []);

  const handleSaveNextDnsToken = useCallback(
    (token: string) => {
      credentialsStore.saveNextDnsLinkToken(token);
      setHasNextDnsToken(credentialsStore.loadNextDnsLinkToken().length > 0);
      postMessage('تم حفظ مفتاح Linked IP في الذاكرة فقط.');
    },
    [postMessage],
  );

  const handleClearNextDnsToken = useCallback(() => {
    credentialsStore.clearNextDnsLinkToken();
    setHasNextDnsToken(false);
    postMessage('تم مسح مفتاح Linked IP من الذاكرة.');
  }, [postMessage]);

  const handleLinkNextDnsIp = useCallback(
    async (profileId: string, tokenOverride?: string) => {
      const cleanProfile = profileId.trim().toLowerCase();
      const token = (
        tokenOverride ?? credentialsStore.loadNextDnsLinkToken()
      ).trim();
      if (!/^[a-z0-9]{6}$/.test(cleanProfile)) {
        postMessage('معرف NextDNS Profile ID غير صالح (6 أحرف أو أرقام).');
        return;
      }
      if (!token) {
        postMessage('أدخل مفتاح أو رابط Linked IP أولًا.');
        return;
      }
      if (isLinkingNextDnsRef.current) return;
      isLinkingNextDnsRef.current = true;
      setIsLinkingNextDns(true);
      try {
        const res = await NetworkDiagnostics.linkNextDnsIp(cleanProfile, token);
        const updated = credentialsStore.saveNextDnsConfig({
          ...nextDnsConfigRef.current,
          profileId: cleanProfile,
          lastLinkedIp: res.linkedIp,
          lastLinkedAtMs: res.updatedAtMs,
        });
        setNextDnsConfig(updated);
        recordEvents([
          createEvent(
            'dns_updated',
            'تم ربط IP بـ NextDNS',
            `الملف: ${cleanProfile} • ${res.linkedIp}`,
            res.updatedAtMs,
          ),
        ]);
        postMessage(`تم تحديث Linked IP في NextDNS (${res.linkedIp}).`);
      } catch (err) {
        postMessage(
          err instanceof Error
            ? err.message
            : 'تعذر تحديث Linked IP في NextDNS.',
        );
      } finally {
        isLinkingNextDnsRef.current = false;
        setIsLinkingNextDns(false);
      }
    },
    [postMessage, recordEvents],
  );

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

  const fetchPublicIp = useCallback(async () => {
    setIsLoadingPublicIp(true);
    setPublicIpError(null);
    try {
      const info = await NetworkDiagnostics.fetchPublicIp();
      setPublicIpInfo(info);
    } catch (err) {
      setPublicIpError(
        err instanceof Error
          ? err.message
          : 'تعذر جلب معلومات الاتصال الخارجي.',
      );
    } finally {
      setIsLoadingPublicIp(false);
    }
  }, []);

  useEffect(() => {
    fetchPublicIp();
  }, [fetchPublicIp]);

  const reconcileDevices = useCallback(
    (snap: RouterSnapshot) => {
      const known = credentialsStore.loadKnownDevices();
      const hadHistory = Object.keys(known).length > 0;
      const trustedSet = new Set(
        trustedMacsRef.current.map((m) => NetworkValidators.normalizeMac(m)),
      );
      const aliases = deviceAliasesRef.current;
      const now = snap.capturedAtMs || Date.now();
      const nextKnown: Record<
        string,
        { name: string; ip: string; firstSeenMs: number }
      > = { ...known };
      const onlineMacs = new Set<string>();
      const freshEvents: NetworkEvent[] = [];
      const detectedNew: string[] = [];

      for (const dev of snap.devices) {
        const norm = NetworkValidators.normalizeMac(dev.macAddress);
        const label = aliases[norm] ?? dev.name;
        if (dev.isOnline && !dev.isBlocked) {
          onlineMacs.add(norm);
        }

        const prev = known[norm];
        if (!prev) {
          nextKnown[norm] = {
            name: dev.name,
            ip: dev.ipAddress,
            firstSeenMs: now,
          };
          if (hadHistory && dev.isOnline && !dev.isBlocked) {
            freshEvents.push(
              createEvent(
                'device_joined',
                `انضم جهاز جديد: ${label}`,
                `${dev.connectionType} • ${dev.ipAddress}`,
                now,
              ),
            );
            if (!trustedSet.has(norm)) {
              detectedNew.push(norm);
            }
          }
        } else {
          if (
            hadHistory &&
            dev.ipAddress &&
            prev.ip &&
            dev.ipAddress !== prev.ip &&
            dev.isOnline
          ) {
            freshEvents.push(
              createEvent(
                'ip_changed',
                `تغيّر عنوان IP: ${label}`,
                `${prev.ip} ← ${dev.ipAddress}`,
                now,
              ),
            );
          }
          nextKnown[norm] = {
            name: dev.name,
            ip: dev.ipAddress || prev.ip,
            firstSeenMs: prev.firstSeenMs,
          };
          if (!trustedSet.has(norm) && now - prev.firstSeenMs < 10 * 60 * 1000) {
            detectedNew.push(norm);
          }
        }
      }

      if (hadHistory) {
        for (const [mac, prev] of Object.entries(known)) {
          if (!onlineMacs.has(mac)) {
            // Only log disconnect if previously seen recently within this snapshot cycle
            const wasInCurrentSnapshot = snap.devices.some(
              (d) => NetworkValidators.normalizeMac(d.macAddress) === mac,
            );
            if (!wasInCurrentSnapshot) {
              const label = aliases[mac] ?? prev.name;
              freshEvents.push(
                createEvent(
                  'device_left',
                  `غادر جهاز: ${label}`,
                  `آخر عنوان IP: ${prev.ip || '—'}`,
                  now,
                ),
              );
              delete nextKnown[mac];
            }
          }
        }
      }

      credentialsStore.saveKnownDevices(nextKnown);
      setNewDeviceMacs(detectedNew);
      if (freshEvents.length > 0) {
        recordEvents(freshEvents);
      }
      if (detectedNew.length > 0 && notifRef.current.onNewDevice) {
        sendBrowserNotification(
          'مدير الشبكة: جهاز جديد غير موثوق',
          `تم رصد ${detectedNew.length} جهاز جديد متصل بشبكتك.`,
        );
      }
    },
    [recordEvents, sendBrowserNotification],
  );

  const refresh = useCallback(
    async (resetSnapshot = false) => {
      if (!credentialsStore.loadPassword()) {
        setIsLoading(false);
        if (resetSnapshot) {
          setSnapshot(null);
          setLoadError(null);
        }
        return;
      }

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
        reconcileDevices(snap);

        // Daily usage tracking from real rx/tx counters
        const nextDaily = credentialsStore.recordDailyUsageSnapshot(
          snap.rxMb,
          snap.txMb,
        );
        setDailyUsage(nextDaily);
        const todayEntry = nextDaily[nextDaily.length - 1];
        const { dailyBudgetGb } = computeQuotaMetrics(connectionSettings.quota);
        if (
          todayEntry &&
          dailyBudgetGb > 0 &&
          todayEntry.usedMb / 1024 > dailyBudgetGb &&
          notifRef.current.onQuotaWarning
        ) {
          sendBrowserNotification(
            'مدير الشبكة: تنبيه الباقة اليومية',
            `تجاوز استهلاك اليوم الحد اليومي المسموح (${dailyBudgetGb.toFixed(1)} GB).`,
          );
        }

        // SNR drop alert
        if (
          snap.dsl.noiseMarginDb > 0 &&
          snap.dsl.noiseMarginDb < notifRef.current.snrThresholdDb &&
          notifRef.current.onSnrDrop
        ) {
          sendBrowserNotification(
            'مدير الشبكة: هبوط في جودة الخط',
            `انخفض هامش الضوضاء (SNR) إلى ${snap.dsl.noiseMarginDb} dB.`,
          );
        }

        // WAN IP change alert + NextDNS auto-link
        const currentWan = snap.status.wanIp;
        const wanChanged = Boolean(
          lastWanIpRef.current &&
            currentWan &&
            currentWan !== '--' &&
            currentWan !== lastWanIpRef.current,
        );
        if (wanChanged && notifRef.current.onWanIpChange) {
          sendBrowserNotification(
            'مدير الشبكة: تغيّر WAN IP',
            `أصبح العنوان الجديد: ${currentWan}`,
          );
        }
        if (
          wanChanged &&
          nextDnsConfigRef.current.autoLinkOnIpChange &&
          /^[a-z0-9]{6}$/.test(nextDnsConfigRef.current.profileId) &&
          credentialsStore.loadNextDnsLinkToken()
        ) {
          void handleLinkNextDnsIp(nextDnsConfigRef.current.profileId);
        }
        if (currentWan && currentWan !== '--') {
          lastWanIpRef.current = currentWan;
        }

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
    },
    [
      reconcileDevices,
      connectionSettings.quota,
      sendBrowserNotification,
      handleLinkNextDnsIp,
    ],
  );

  // Auto-refresh loop (only when connected with password in memory)
  useEffect(() => {
    const sec = connectionSettings.autoRefreshSeconds;
    if (sec <= 0 || !connectionSettings.hasSavedPassword) return;
    const id = window.setInterval(() => {
      if (!isBusy && !isLoading) {
        refresh(false);
      }
    }, sec * 1000);
    return () => window.clearInterval(id);
  }, [
    connectionSettings.autoRefreshSeconds,
    connectionSettings.hasSavedPassword,
    isBusy,
    isLoading,
    refresh,
  ]);

  const resolveDisplayName = useCallback(
    (device: ConnectedDevice) => {
      const normalized = NetworkValidators.normalizeMac(device.macAddress);
      return deviceAliases[normalized] ?? device.name;
    },
    [deviceAliases],
  );

  const newDevicesCount = useMemo(() => {
    if (!snapshot) return 0;
    const trustedSet = new Set(
      trustedMacs.map((m) => NetworkValidators.normalizeMac(m)),
    );
    const newSet = new Set(newDeviceMacs);
    return snapshot.devices.filter((d) => {
      const norm = NetworkValidators.normalizeMac(d.macAddress);
      return d.isOnline && !d.isBlocked && !trustedSet.has(norm) && newSet.has(norm);
    }).length;
  }, [snapshot, trustedMacs, newDeviceMacs]);

  const handleSaveWifi = useCallback(
    async (update: WifiUpdate) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.updateWifi(update);
      setIsBusy(false);
      if (res.ok) {
        setWifiSaveCount((c) => c + 1);
        recordEvents([
          createEvent(
            'wifi_updated',
            'تم تحديث إعدادات الواي فاي',
            `الشبكة: ${update.ssid} • الحد الأقصى: ${update.maxDevices} جهاز`,
          ),
        ]);
        postMessage('تم تحديث إعدادات الواي فاي بنجاح.');
        await refresh(false);
      } else {
        postMessage(`تعذر الحفظ: ${res.error}`);
      }
    },
    [isBusy, postMessage, recordEvents, refresh],
  );

  const handleSaveGuestWifi = useCallback(
    async (update: GuestWifiUpdate) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.updateGuestWifi(update);
      setIsBusy(false);
      if (res.ok) {
        recordEvents([
          createEvent(
            'wifi_updated',
            'تم تحديث شبكة الضيوف',
            `${update.ssid} (${update.enabled ? 'مفعّلة' : 'معطّلة'})`,
          ),
        ]);
        postMessage('تم تحديث إعدادات شبكة الضيوف بنجاح.');
        await refresh(false);
      } else {
        postMessage(res.error);
      }
    },
    [isBusy, postMessage, recordEvents, refresh],
  );

  const handleSetWifiPowerNow = useCallback(
    async (enabled: boolean) => {
      if (isBusy) return;
      if (!credentialsStore.loadPassword()) {
        postMessage('اتصل بالراوتر أولًا للتحكم في تشغيل/إيقاف الواي فاي.');
        return;
      }
      setIsBusy(true);
      const res = await clientRef.current.setPrimaryWifiEnabled(enabled);
      setIsBusy(false);
      if (res.ok) {
        recordEvents([
          createEvent(
            'wifi_updated',
            enabled ? 'تشغيل الواي فاي' : 'إيقاف الواي فاي مؤقتًا',
            'تم تنفيذ أمر الجدول/الإيقاف على الراوتر.',
          ),
        ]);
        postMessage(enabled ? 'تم تشغيل الواي فاي.' : 'تم إيقاف الواي فاي.');
        await refresh(false);
      } else {
        postMessage(`تعذر تغيير حالة الواي فاي: ${res.error}`);
      }
    },
    [isBusy, postMessage, recordEvents, refresh],
  );

  const handleAddStaticDhcpLease = useCallback(
    async (
      mac: string,
      ip: string,
      hostName: string,
      viewName?: string,
    ) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.upsertStaticDhcpLease(
        mac,
        ip,
        hostName,
        viewName,
      );
      setIsBusy(false);
      if (res.ok) {
        postMessage(
          viewName
            ? `تم تحديث حجز ${ip} للجهاز ${hostName || mac}`
            : `تم حجز ${ip} للجهاز ${hostName || mac}`,
        );
        await refresh(false);
      } else {
        postMessage(`تعذر حجز IP الثابت: ${res.error}`);
      }
    },
    [isBusy, postMessage, refresh],
  );

  const handleDeleteStaticDhcpLease = useCallback(
    async (viewName: string) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.deleteStaticDhcpLease(viewName);
      setIsBusy(false);
      if (res.ok) {
        postMessage('تم حذف حجز IP الثابت.');
        await refresh(false);
      } else {
        postMessage(`تعذر حذف الحجز: ${res.error}`);
      }
    },
    [isBusy, postMessage, refresh],
  );

  // Automatic Wi-Fi sleep schedule watcher while app is open & connected
  useEffect(() => {
    if (!wifiSchedule.enabled || !connectionSettings.hasSavedPassword) return;
    const id = window.setInterval(() => {
      const now = new Date();
      if (!wifiSchedule.days.includes(now.getDay())) return;
      const hhmm = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
      const stamp = `${now.toDateString()}-${hhmm}`;
      if (lastScheduleActionRef.current === stamp) return;
      if (hhmm === wifiSchedule.offTime) {
        lastScheduleActionRef.current = stamp;
        void handleSetWifiPowerNow(false);
      } else if (hhmm === wifiSchedule.onTime) {
        lastScheduleActionRef.current = stamp;
        void handleSetWifiPowerNow(true);
      }
    }, 30_000);
    return () => window.clearInterval(id);
  }, [
    wifiSchedule,
    connectionSettings.hasSavedPassword,
    handleSetWifiPowerNow,
  ]);

  const handleApplyDns = useCallback(
    async (primary: string, secondary: string) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.updateDns(primary, secondary);
      setIsBusy(false);
      if (res.ok) {
        recordEvents([
          createEvent(
            'dns_updated',
            'تم تغيير خادم DNS',
            secondary ? `${primary} / ${secondary}` : primary,
          ),
        ]);
        postMessage(`تم تحديث DNS إلى ${primary}`);
        await refresh(false);
      } else {
        postMessage(`تعذر تحديث DNS: ${res.error}`);
      }
    },
    [isBusy, postMessage, recordEvents, refresh],
  );

  const handleSetMacFilterMode = useCallback(
    async (mode: MacFilterMode) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.setMacFilterMode(mode);
      setIsBusy(false);
      if (res.ok) {
        const label =
          mode === 'whitelist'
            ? 'المسموح فقط (Whitelist)'
            : mode === 'blacklist'
              ? 'قائمة الحظر (Blacklist)'
              : 'معطّل';
        recordEvents([
          createEvent(
            'mac_filter_updated',
            'تغيير وضع تصفية الـ MAC',
            `الوضع الجديد: ${label}`,
          ),
        ]);
        postMessage(`تم تحويل تصفية الـ MAC إلى: ${label}`);
        await refresh(false);
      } else {
        postMessage(`تعذر تغيير وضع MAC Filter: ${res.error}`);
      }
    },
    [isBusy, postMessage, recordEvents, refresh],
  );

  const handleAddMacFilterEntry = useCallback(
    async (mac: string, name: string) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.addMacFilterEntry(mac, name);
      setIsBusy(false);
      if (res.ok) {
        const norm = NetworkValidators.normalizeMac(mac);
        const mode = snapshot?.macFilter?.mode ?? 'disabled';
        recordEvents([
          createEvent(
            'mac_filter_updated',
            mode === 'whitelist'
              ? `تم السماح للجهاز: ${name || norm}`
              : `إضافة MAC لقائمة التصفية: ${name || norm}`,
            norm,
          ),
        ]);
        postMessage(
          mode === 'whitelist'
            ? `تمت إضافة ${name || norm} إلى الأجهزة المسموح لها.`
            : `تمت إضافة ${name || norm} إلى قائمة MAC Filter.`,
        );
        await refresh(false);
      } else {
        postMessage(`تعذر إضافة الـ MAC: ${res.error}`);
      }
    },
    [isBusy, postMessage, recordEvents, refresh, snapshot?.macFilter?.mode],
  );

  const handleAddAllOnlineToMacFilter = useCallback(async () => {
    if (isBusy || !snapshot) return;
    const existingSet = new Set(
      (snapshot.macFilter?.entries ?? []).map((e) => e.macAddress),
    );
    const toAdd = snapshot.devices.filter((d) => {
      const norm = NetworkValidators.normalizeMac(d.macAddress);
      return d.isOnline && !existingSet.has(norm);
    });
    if (toAdd.length === 0) {
      postMessage('كل الأجهزة المتصلة مضافة بالفعل.');
      return;
    }
    setIsBusy(true);
    let added = 0;
    let failed = 0;
    for (const dev of toAdd) {
      const norm = NetworkValidators.normalizeMac(dev.macAddress);
      const name = deviceAliasesRef.current[norm] ?? dev.name;
      const res = await clientRef.current.addMacFilterEntry(norm, name);
      if (res.ok) added++;
      else failed++;
    }
    setIsBusy(false);
    recordEvents([
      createEvent(
        'mac_filter_updated',
        'إضافة الأجهزة المتصلة لقائمة MAC',
        `تمت إضافة ${added} جهاز${failed > 0 ? ` • تعذّر ${failed}` : ''}`,
      ),
    ]);
    postMessage(
      failed === 0
        ? `تمت إضافة ${added} جهاز متصل بنجاح.`
        : `تمت إضافة ${added} جهاز وتعذّر ${failed}.`,
    );
    await refresh(false);
  }, [isBusy, postMessage, recordEvents, refresh, snapshot]);

  const handleRemoveMacFilterEntry = useCallback(
    async (mac: string, viewName?: string) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.removeMacFilterEntry(mac, viewName);
      setIsBusy(false);
      if (res.ok) {
        const norm = NetworkValidators.normalizeMac(mac);
        recordEvents([
          createEvent(
            'mac_filter_updated',
            'إزالة MAC من القائمة',
            norm,
          ),
        ]);
        postMessage(`تمت إزالة ${norm} من قائمة MAC Filter.`);
        await refresh(false);
      } else {
        postMessage(`تعذر حذف العنوان: ${res.error}`);
      }
    },
    [isBusy, postMessage, recordEvents, refresh],
  );

  const handleSetDeviceBlocked = useCallback(
    async (macAddress: string, displayName: string, blocked: boolean) => {
      if (isBusy) return;
      setIsBusy(true);
      const res = await clientRef.current.setDeviceBlocked(macAddress, blocked);
      setIsBusy(false);
      if (res.ok) {
        recordEvents([
          createEvent(
            blocked ? 'device_blocked' : 'device_unblocked',
            blocked ? `تم حظر جهاز: ${displayName}` : `تم فك حظر: ${displayName}`,
            NetworkValidators.normalizeMac(macAddress),
          ),
        ]);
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
    [isBusy, postMessage, recordEvents, refresh],
  );

  const handleSaveDeviceMeta = useCallback(
    (macAddress: string, alias: string, category: DeviceCategory) => {
      credentialsStore.saveDeviceAlias(macAddress, alias);
      credentialsStore.saveDeviceCategory(macAddress, category);
      setDeviceAliases(credentialsStore.loadDeviceAliases());
      setDeviceCategories(credentialsStore.loadDeviceCategories());
      postMessage('تم حفظ اسم وتصنيف الجهاز.');
    },
    [postMessage],
  );

  const handleToggleTrust = useCallback(
    (device: ConnectedDevice) => {
      const next = credentialsStore.toggleTrustedMac(device.macAddress);
      setTrustedMacs(next);
      const norm = NetworkValidators.normalizeMac(device.macAddress);
      const isNowTrusted = next.includes(norm);
      if (isNowTrusted) {
        setNewDeviceMacs((prev) => prev.filter((m) => m !== norm));
      }
      postMessage(
        isNowTrusted
          ? `تمت إضافة ${resolveDisplayName(device)} لقائمة الموثوقين.`
          : `تمت إزالة ${resolveDisplayName(device)} من الموثوقين.`,
      );
    },
    [postMessage, resolveDisplayName],
  );

  const handleReconnectWan = useCallback(async () => {
    if (isBusy) return;
    setIsBusy(true);
    const res = await clientRef.current.reconnectWan();
    setIsBusy(false);
    if (res.ok) {
      recordEvents([
        createEvent(
          'wan_reconnected',
          'إعادة ربط الإنترنت (تغيير IP)',
          'تم إرسال أمر إعادة الاتصال للراوتر.',
        ),
      ]);
      postMessage('تم إرسال أمر إعادة ربط الإنترنت. جارٍ التحديث…');
      await refresh(false);
      fetchPublicIp();
      if (
        nextDnsConfigRef.current.autoLinkOnIpChange &&
        /^[a-z0-9]{6}$/.test(nextDnsConfigRef.current.profileId) &&
        credentialsStore.loadNextDnsLinkToken()
      ) {
        void handleLinkNextDnsIp(nextDnsConfigRef.current.profileId);
      }
    } else {
      postMessage(`تعذر إعادة الربط: ${res.error}`);
    }
  }, [
    isBusy,
    fetchPublicIp,
    handleLinkNextDnsIp,
    postMessage,
    recordEvents,
    refresh,
  ]);

  const handleRebootRouter = useCallback(async () => {
    if (isBusy) return;
    setIsBusy(true);
    const res = await clientRef.current.reboot();
    setIsBusy(false);
    if (res.ok) {
      recordEvents([
        createEvent(
          'router_rebooted',
          'إعادة تشغيل الراوتر',
          'تم إرسال أمر إعادة التشغيل بنجاح.',
        ),
      ]);
      setLoadError('جارٍ إعادة تشغيل الراوتر… انتظر دقيقة ثم اضغط تحديث.');
      postMessage('تم إرسال أمر إعادة التشغيل للراوتر.');
    } else {
      postMessage(`فشل إعادة التشغيل: ${res.error}`);
    }
  }, [isBusy, postMessage, recordEvents]);

  const handleSaveConnectionSettings = useCallback(
    async (
      gatewayIp: string,
      username: string,
      newPassword: string | null,
    ) => {
      const prevGw = connectionSettings.gatewayIp;
      credentialsStore.saveSettings(gatewayIp, username, newPassword);
      if (prevGw !== gatewayIp.trim()) {
        credentialsStore.clearKnownDevices();
        lastWanIpRef.current = null;
      }
      const updated = credentialsStore.loadSettings();
      await clientRef.current.logout();
      clientRef.current = createClient(updated);
      setConnectionSettings(updated);
      setTestResultMessage(null);
      setTestResultIsSuccess(null);
      setPingResults([]);
      if (updated.hasSavedPassword) {
        postMessage('تم حفظ الإعدادات وجارٍ الاتصال بالراوتر…');
        await refresh(true);
      } else {
        setSnapshot(null);
        setLoadError(null);
        postMessage('تم حفظ عنوان الراوتر واسم المستخدم.');
      }
    },
    [connectionSettings.gatewayIp, postMessage, refresh],
  );

  const handleTestConnectionDraft = useCallback(
    async (
      gatewayIp: string,
      username: string,
      typedPassword: string | null,
    ) => {
      if (isBusy) return;
      setIsBusy(true);
      setTestResultMessage(null);
      setTestResultIsSuccess(null);
      const probeClient = new ZteH188aClient(
        gatewayIp,
        username,
        () => typedPassword || credentialsStore.loadPassword(),
      );
      try {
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
        await probeClient.logout();
        setIsBusy(false);
      }
    },
    [isBusy],
  );

  const handleLogout = useCallback(async () => {
    setIsBusy(true);
    try {
      await clientRef.current.logout();
      credentialsStore.clearPassword();
      const updated = credentialsStore.loadSettings();
      clientRef.current = createClient(updated);
      setConnectionSettings(updated);
      setSnapshot(null);
      setLoadError(null);
      setLineHistory([]);
      setNewDeviceMacs([]);
      setTestResultMessage(null);
      setTestResultIsSuccess(null);
      postMessage('تم تسجيل الخروج وإنهاء جلسة الراوتر.');
    } finally {
      setIsBusy(false);
    }
  }, [postMessage]);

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

  const handleClearTrusted = useCallback(() => {
    credentialsStore.clearTrustedMacs();
    setTrustedMacs([]);
    postMessage('تم مسح قائمة الأجهزة الموثوقة.');
  }, [postMessage]);

  const handleClearEvents = useCallback(() => {
    credentialsStore.clearEvents();
    setEvents([]);
    postMessage('تم مسح سجل أحداث الشبكة.');
  }, [postMessage]);

  const handleSaveDslBaseline = useCallback(
    (label: string) => {
      if (!snapshot) return;
      const saved = credentialsStore.saveDslBaseline(snapshot.dsl, label);
      setDslBaseline(saved);
      postMessage('تم حفظ قراءة الخط كمرجع للمقارنة.');
    },
    [snapshot, postMessage],
  );

  const handleClearDslBaseline = useCallback(() => {
    credentialsStore.clearDslBaseline();
    setDslBaseline(null);
    postMessage('تم مسح القراءة المرجعية.');
  }, [postMessage]);

  const handleClearDailyUsage = useCallback(() => {
    credentialsStore.clearDailyUsage();
    setDailyUsage([]);
    postMessage('تم مسح سجل الاستهلاك اليومي.');
  }, [postMessage]);

  const handleSaveWifiSchedule = useCallback(
    (next: WifiScheduleConfig) => {
      const saved = credentialsStore.saveWifiSchedule(next);
      setWifiSchedule(saved);
      postMessage(
        saved.enabled
          ? `تم حفظ جدول الواي فاي (${saved.offTime} - ${saved.onTime}).`
          : 'تم حفظ إعدادات الجدول (معطّل).',
      );
    },
    [postMessage],
  );

  const handleNotificationSettingsChange = useCallback(
    async (next: NotificationSettings) => {
      if (
        next.enabled &&
        typeof Notification !== 'undefined' &&
        Notification.permission === 'default'
      ) {
        try {
          const perm = await Notification.requestPermission();
          if (perm !== 'granted') {
            postMessage('لم يتم منح إذن الإشعارات من المتصفح.');
            const savedOff = credentialsStore.saveNotificationSettings({
              ...next,
              enabled: false,
            });
            setNotificationSettings(savedOff);
            return;
          }
        } catch {
          // Ignore permission request failure
        }
      }
      const saved = credentialsStore.saveNotificationSettings(next);
      setNotificationSettings(saved);
    },
    [postMessage],
  );

  const handleExportBackup = useCallback(() => {
    const json = credentialsStore.exportBackupJson();
    const blob = new Blob([json], { type: 'application/json;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `network-manager-backup-${new Date().toISOString().slice(0, 10)}.json`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
    postMessage('تم تصدير النسخة الاحتياطية بنجاح (بدون كلمات سر).');
  }, [postMessage]);

  const handleImportBackup = useCallback(
    (rawJson: string) => {
      if (rawJson === '__FILE_TOO_LARGE__') {
        postMessage('فشل الاستيراد: حجم ملف النسخة الاحتياطية أكبر من 128 KB.');
        return;
      }
      const res = credentialsStore.importBackupJson(rawJson);
      if (res.ok) {
        setConnectionSettings(credentialsStore.loadSettings());
        setDeviceAliases(credentialsStore.loadDeviceAliases());
        setDeviceCategories(credentialsStore.loadDeviceCategories());
        setTrustedMacs(credentialsStore.loadTrustedMacs());
        setDailyUsage(credentialsStore.loadDailyUsage());
        setDslBaseline(credentialsStore.loadDslBaseline());
        setWifiSchedule(credentialsStore.loadWifiSchedule());
        setNotificationSettings(credentialsStore.loadNotificationSettings());
        setNextDnsConfig(credentialsStore.loadNextDnsConfig());
        postMessage(res.summary);
      } else {
        postMessage(`فشل الاستيراد: ${res.error}`);
      }
    },
    [postMessage],
  );

  const handleClearPassword = useCallback(async () => {
    await clientRef.current.logout();
    credentialsStore.clearPassword();
    const updated = credentialsStore.loadSettings();
    clientRef.current = createClient(updated);
    setConnectionSettings(updated);
    setSnapshot(null);
    setLoadError(null);
    postMessage('تم مسح كلمة السر من ذاكرة الجلسة.');
  }, [postMessage]);

  const handleRunPing = useCallback(async () => {
    setIsPinging(true);
    try {
      const results = await NetworkDiagnostics.measureLatencies(
        connectionSettings.gatewayIp,
      );
      setPingResults(results);
    } catch (err) {
      postMessage(
        err instanceof Error ? err.message : 'تعذر تشغيل فحص الاستجابة.',
      );
    } finally {
      setIsPinging(false);
    }
  }, [connectionSettings.gatewayIp, postMessage]);

  const statusLabel = snapshot
    ? connectionSettings.gatewayIp
    : connectionSettings.hasSavedPassword
      ? 'جارٍ الاتصال'
      : 'غير متصل';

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
          initialCategory={
            deviceCategories[
              NetworkValidators.normalizeMac(deviceToRename.macAddress)
            ] ??
            inferDeviceCategory(
              deviceToRename.name,
              deviceToRename.connectionType,
              deviceToRename.macAddress,
            )
          }
          onConfirm={(alias, category) => {
            handleSaveDeviceMeta(deviceToRename.macAddress, alias, category);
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
          onConfirm={() => {
            setShowReconnectDialog(false);
            handleReconnectWan();
          }}
          onDismiss={() => setShowReconnectDialog(false)}
        />
      )}

      {showRebootDialog && (
        <RebootRouterDialog
          onConfirm={() => {
            setShowRebootDialog(false);
            handleRebootRouter();
          }}
          onDismiss={() => setShowRebootDialog(false)}
        />
      )}

      {macFilterModeTarget && (
        <MacFilterModeConfirmDialog
          targetMode={macFilterModeTarget}
          allowedCount={snapshot?.macFilter?.entries.length ?? 0}
          onConfirm={() => {
            const target = macFilterModeTarget;
            setMacFilterModeTarget(null);
            void handleSetMacFilterMode(target);
          }}
          onDismiss={() => setMacFilterModeTarget(null)}
        />
      )}

      {/* Top App Bar */}
      <header className="sticky top-0 z-30 bg-[var(--background)]/92 backdrop-blur-md border-b border-[var(--card-border)]/70">
        <div className="h-[68px] px-4 md:px-6 flex items-center justify-between gap-4">
          <div className="min-w-0">
            <div className="text-[20px] font-bold leading-[25px] text-[var(--on-background)] truncate">
              {APP_NAME}
            </div>
            <div className="flex items-center gap-1.5 mt-0.5">
              <StatusPill
                text={statusLabel}
                backgroundColor={
                  snapshot
                    ? 'var(--tertiary-container)'
                    : 'var(--surface-container-high)'
                }
                color={
                  snapshot
                    ? 'var(--on-tertiary-container)'
                    : 'var(--on-surface-variant)'
                }
                dotColor={snapshot ? 'var(--online-dot)' : 'var(--outline)'}
                monospace={Boolean(snapshot)}
              />
              {connectionSettings.autoRefreshSeconds > 0 && snapshot && (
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
              disabled={isLoading || isBusy || !connectionSettings.hasSavedPassword}
              onClick={() => refresh(false)}
              className="w-11 h-11 rounded-full flex items-center justify-center text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] transition-colors disabled:opacity-40 cursor-pointer"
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
            const showAlertDot = id === RouterTab.DEVICES && newDevicesCount > 0;
            return (
              <button
                key={id}
                type="button"
                onClick={() => setSelectedTab(id)}
                className="w-full flex flex-col items-center gap-1 py-2 px-1 rounded-[18px] transition-colors cursor-pointer group"
              >
                <span
                  className={`relative w-14 h-8 rounded-full flex items-center justify-center transition-colors ${
                    selected
                      ? 'bg-[var(--primary-container)] text-[var(--primary)]'
                      : 'text-[var(--on-surface-variant)] group-hover:bg-[var(--surface-container-high)]'
                  }`}
                >
                  <Icon className="w-5 h-5" />
                  {showAlertDot && (
                    <span className="absolute top-1 left-3 w-2 h-2 rounded-full bg-[var(--warning)]" />
                  )}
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
                connectionSettings={connectionSettings}
                lineHistory={lineHistory}
                dailyUsage={dailyUsage}
                dslBaseline={dslBaseline}
                quota={connectionSettings.quota}
                isLoading={isLoading}
                isBusy={isBusy}
                loadError={loadError}
                hideSensitiveInfo={hideSensitiveInfo}
                newDevicesCount={newDevicesCount}
                publicIpInfo={publicIpInfo}
                publicIpError={publicIpError}
                isLoadingPublicIp={isLoadingPublicIp}
                testResultMessage={testResultMessage}
                testResultIsSuccess={testResultIsSuccess}
                onRefreshPublicIp={fetchPublicIp}
                onConnectFromHome={handleSaveConnectionSettings}
                onTestFromHome={handleTestConnectionDraft}
                onSaveDslBaseline={handleSaveDslBaseline}
                onClearDslBaseline={handleClearDslBaseline}
                onClearDailyUsage={handleClearDailyUsage}
                onCopiedMessage={postMessage}
                onRetry={() => refresh(false)}
                onEditQuota={() => setShowQuotaDialog(true)}
                onOpenSettings={() => setSelectedTab(RouterTab.SETTINGS)}
                onOpenWifi={() => setSelectedTab(RouterTab.WIFI)}
                onOpenDevices={() => setSelectedTab(RouterTab.DEVICES)}
                onReconnectClick={() => setShowReconnectDialog(true)}
                onRebootClick={() => setShowRebootDialog(true)}
              />
            )}

            {selectedTab === RouterTab.WIFI && (
              <WifiTab
                snapshot={snapshot}
                wifiSchedule={wifiSchedule}
                isBusy={isBusy}
                saveSuccessCount={wifiSaveCount}
                onCopiedMessage={postMessage}
                onSaveWifi={handleSaveWifi}
                onSaveGuestWifi={handleSaveGuestWifi}
                onSaveWifiSchedule={handleSaveWifiSchedule}
                onSetWifiPowerNow={handleSetWifiPowerNow}
                onAddStaticDhcpLease={handleAddStaticDhcpLease}
                onDeleteStaticDhcpLease={handleDeleteStaticDhcpLease}
                onOpenSettings={() => setSelectedTab(RouterTab.SETTINGS)}
              />
            )}

            {selectedTab === RouterTab.DEVICES && (
              <DevicesDnsTab
                snapshot={snapshot}
                deviceAliases={deviceAliases}
                deviceCategories={deviceCategories}
                trustedMacs={trustedMacs}
                newDeviceMacs={newDeviceMacs}
                events={events}
                isBusy={isBusy}
                hideSensitiveInfo={hideSensitiveInfo}
                onCopiedMessage={postMessage}
                onManualBlockClick={() => setShowManualBlockDialog(true)}
                onRenameDevice={(device) => setDeviceToRename(device)}
                onToggleTrust={handleToggleTrust}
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
                onRequestMacFilterMode={(mode) => setMacFilterModeTarget(mode)}
                onAddMacFilterEntry={(mac, name) =>
                  void handleAddMacFilterEntry(mac, name)
                }
                onAddAllOnlineToMacFilter={() =>
                  void handleAddAllOnlineToMacFilter()
                }
                onRemoveMacFilterEntry={(mac, viewName) =>
                  void handleRemoveMacFilterEntry(mac, viewName)
                }
                onClearEvents={handleClearEvents}
                onOpenSettings={() => setSelectedTab(RouterTab.SETTINGS)}
              />
            )}

            {selectedTab === RouterTab.DIAGNOSTICS && (
              <DiagnosticsTab
                gatewayIp={connectionSettings.gatewayIp}
                snapshot={snapshot}
                hasTrustedDevices={trustedMacs.length > 0}
                isBusy={isBusy}
                pingResults={pingResults}
                isPinging={isPinging}
                nextDnsConfig={nextDnsConfig}
                hasNextDnsToken={hasNextDnsToken}
                isLinkingNextDns={isLinkingNextDns}
                onRunPing={handleRunPing}
                onApplyDns={handleApplyDns}
                onSaveNextDnsConfig={handleSaveNextDnsConfig}
                onSaveNextDnsToken={handleSaveNextDnsToken}
                onClearNextDnsToken={handleClearNextDnsToken}
                onLinkNextDnsNow={handleLinkNextDnsIp}
                onMessage={postMessage}
              />
            )}

            {selectedTab === RouterTab.SETTINGS && (
              <SettingsTab
                connectionSettings={connectionSettings}
                notificationSettings={notificationSettings}
                snapshot={snapshot}
                isConnected={snapshot !== null}
                isBusy={isBusy}
                isRefreshing={isLoading}
                testResultMessage={testResultMessage}
                testResultIsSuccess={testResultIsSuccess}
                aliasCount={Object.keys(deviceAliases).length}
                trustedCount={trustedMacs.length}
                eventsCount={events.length}
                onSaveAndTest={handleSaveConnectionSettings}
                onTestConnection={handleTestConnectionDraft}
                onCheckFirmware={() => void refresh(false)}
                onThemeModeChange={handleThemeModeChange}
                onAmoledBlackChange={handleAmoledBlackChange}
                onAutoRefreshChange={handleAutoRefreshChange}
                onNotificationSettingsChange={handleNotificationSettingsChange}
                onExportBackup={handleExportBackup}
                onImportBackup={handleImportBackup}
                onEditQuota={() => setShowQuotaDialog(true)}
                onClearAliases={handleClearAliases}
                onClearTrusted={handleClearTrusted}
                onClearEvents={handleClearEvents}
                onClearPassword={handleClearPassword}
                onLogout={handleLogout}
                onRebootClick={() => setShowRebootDialog(true)}
              />
            )}
          </div>
        </main>
      </div>

      {/* Mobile Floating Glass Bottom Navigation Bar (One UI 9.0) */}
      <nav
        aria-label="التنقل الرئيسي"
        className="md:hidden fixed bottom-0 inset-x-0 z-30 px-2.5 py-2.5 flex justify-center pointer-events-none"
      >
        <div
          style={{ backgroundColor: 'var(--nav-bar-glass)' }}
          className="pointer-events-auto w-full max-w-[540px] rounded-[32px] border border-[var(--card-border)] shadow-lg backdrop-blur-md p-1 flex items-center justify-between gap-0.5"
        >
          {TABS.map(({ id, label, icon: Icon }) => {
            const selected = selectedTab === id;
            const showAlertDot = id === RouterTab.DEVICES && newDevicesCount > 0;
            return (
              <button
                key={id}
                type="button"
                onClick={() => setSelectedTab(id)}
                className={`relative flex-1 h-[54px] rounded-[26px] flex flex-col items-center justify-center gap-0.5 transition-colors cursor-pointer min-w-0 ${
                  selected
                    ? 'bg-[var(--primary-container)] text-[var(--primary)]'
                    : 'text-[var(--on-surface-variant)]'
                }`}
              >
                <Icon className="w-[20px] h-[20px]" />
                {showAlertDot && (
                  <span className="absolute top-2 left-3 w-2 h-2 rounded-full bg-[var(--warning)]" />
                )}
                <span
                  className={`text-[10.5px] leading-[13px] whitespace-nowrap truncate max-w-full px-0.5 ${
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
