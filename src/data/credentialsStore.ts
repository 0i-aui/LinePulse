import {
  AUTO_REFRESH_OPTIONS_SECONDS,
  DailyUsageEntry,
  DEFAULT_GATEWAY_IP,
  DEFAULT_USERNAME,
  DeviceCategory,
  DslBaselineSnapshot,
  DslInfo,
  NetworkEvent,
  NetworkValidators,
  NEXTDNS_DEFAULT_PRIMARY,
  NEXTDNS_DEFAULT_SECONDARY,
  NextDnsConfig,
  NotificationSettings,
  QuotaConfig,
  RouterConnectionSettings,
  ThemeMode,
  WifiScheduleConfig,
} from './routerModels';

const STORAGE_KEY = 'network_manager_settings_v2';
const ALIASES_KEY = 'network_manager_aliases_v2';
const CATEGORIES_KEY = 'network_manager_categories_v2';
const TRUSTED_KEY = 'network_manager_trusted_v2';
const KNOWN_DEVICES_KEY = 'network_manager_known_devices_v2';
const EVENTS_KEY = 'network_manager_events_v2';
const DAILY_USAGE_KEY = 'network_manager_daily_usage_v1';
const DSL_BASELINE_KEY = 'network_manager_dsl_baseline_v1';
const WIFI_SCHEDULE_KEY = 'network_manager_wifi_schedule_v1';
const NOTIFICATIONS_KEY = 'network_manager_notifications_v1';
const NEXTDNS_KEY = 'network_manager_nextdns_v1';

const MAX_ALIAS_LENGTH = 40;
const MAX_EVENTS = 60;
const MAX_DAILY_USAGE_DAYS = 30;
const MAX_BACKUP_BYTES = 128 * 1024;
const VALID_CATEGORIES = new Set<string>(Object.values(DeviceCategory));
const TIME_RE = /^([01]\d|2[0-3]):[0-5]\d$/;
const DATE_RE = /^\d{4}-\d{2}-\d{2}$/;
const UNSAFE_KEYS = new Set(['__proto__', 'constructor', 'prototype']);
const VALID_EVENT_KINDS = new Set<string>([
  'device_joined',
  'device_left',
  'ip_changed',
  'device_blocked',
  'device_unblocked',
  'wifi_updated',
  'dns_updated',
  'wan_reconnected',
  'router_rebooted',
  'mac_filter_updated',
]);
const SAFE_IP_LABEL_RE = /^[a-fA-F0-9.: -]{0,45}$/;

function safeFiniteNumber(
  value: unknown,
  fallback: number,
  min = 0,
  max = Number.MAX_SAFE_INTEGER,
): number {
  const n = Number(value);
  if (!Number.isFinite(n)) return fallback;
  return Math.min(max, Math.max(min, n));
}

export const DEFAULT_WIFI_SCHEDULE: WifiScheduleConfig = {
  enabled: false,
  offTime: '02:00',
  onTime: '07:00',
  days: [0, 1, 2, 3, 4, 5, 6],
};

export const DEFAULT_NOTIFICATION_SETTINGS: NotificationSettings = {
  enabled: false,
  onNewDevice: true,
  onSnrDrop: true,
  onWanIpChange: true,
  onQuotaWarning: true,
  snrThresholdDb: 7,
};

export const DEFAULT_NEXTDNS_CONFIG: NextDnsConfig = {
  profileId: '',
  primaryIpv4: NEXTDNS_DEFAULT_PRIMARY,
  secondaryIpv4: NEXTDNS_DEFAULT_SECONDARY,
  autoLinkOnIpChange: true,
  lastLinkedIp: '',
  lastLinkedAtMs: null,
};

interface StoredPrefs {
  gatewayIp: string;
  username: string;
  themeMode: ThemeMode;
  amoledBlack: boolean;
  autoRefreshSeconds: number;
  quota: QuotaConfig;
}

function todayKey(now = new Date()): string {
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function writeJson(key: string, value: unknown): void {
  try {
    window.localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Ignore storage quota errors
  }
}

function readPrefs(): StoredPrefs {
  const parsed = readJson<Partial<StoredPrefs>>(STORAGE_KEY, {});
  const themeMode =
    parsed.themeMode === ThemeMode.LIGHT ||
    parsed.themeMode === ThemeMode.DARK ||
    parsed.themeMode === ThemeMode.SYSTEM
      ? parsed.themeMode
      : ThemeMode.SYSTEM;
  const autoRefresh = AUTO_REFRESH_OPTIONS_SECONDS.includes(
    parsed.autoRefreshSeconds ?? 0,
  )
    ? (parsed.autoRefreshSeconds ?? 0)
    : 0;
  const rawTotal = Math.max(10, Number(parsed.quota?.totalGb) || 250);
  const quota: QuotaConfig = {
    totalGb: rawTotal,
    remainingGb: Math.min(
      rawTotal,
      Math.max(0, Number(parsed.quota?.remainingGb ?? 142.0) || 0),
    ),
    daysLeftInCycle: Math.min(
      31,
      Math.max(0, Number(parsed.quota?.daysLeftInCycle ?? 14) || 0),
    ),
    cycleStartDate:
      typeof parsed.quota?.cycleStartDate === 'string' &&
      (parsed.quota.cycleStartDate === '' ||
        DATE_RE.test(parsed.quota.cycleStartDate))
        ? parsed.quota.cycleStartDate
        : '',
  };
  return {
    gatewayIp:
      typeof parsed.gatewayIp === 'string' &&
      NetworkValidators.isSupportedGatewayIp(parsed.gatewayIp)
        ? parsed.gatewayIp
        : DEFAULT_GATEWAY_IP,
    username:
      typeof parsed.username === 'string' && parsed.username.trim()
        ? parsed.username.trim().slice(0, 40)
        : DEFAULT_USERNAME,
    themeMode,
    amoledBlack: Boolean(parsed.amoledBlack),
    autoRefreshSeconds: autoRefresh,
    quota,
  };
}

function sanitizeAliases(input: unknown): Record<string, string> {
  if (!input || typeof input !== 'object' || Array.isArray(input)) return {};
  const result: Record<string, string> = {};
  for (const [k, v] of Object.entries(input as Record<string, unknown>)) {
    if (UNSAFE_KEYS.has(k) || typeof v !== 'string') continue;
    if (!NetworkValidators.isValidMac(k)) continue;
    const trimmed = v.trim().slice(0, MAX_ALIAS_LENGTH);
    if (trimmed) {
      result[NetworkValidators.normalizeMac(k)] = trimmed;
    }
  }
  return result;
}

function sanitizeCategories(input: unknown): Record<string, DeviceCategory> {
  if (!input || typeof input !== 'object' || Array.isArray(input)) return {};
  const result: Record<string, DeviceCategory> = {};
  for (const [k, v] of Object.entries(input as Record<string, unknown>)) {
    if (UNSAFE_KEYS.has(k) || typeof v !== 'string') continue;
    if (!NetworkValidators.isValidMac(k)) continue;
    if (VALID_CATEGORIES.has(v) && v !== DeviceCategory.UNKNOWN) {
      result[NetworkValidators.normalizeMac(k)] = v as DeviceCategory;
    }
  }
  return result;
}

function sanitizeTrustedMacs(input: unknown): string[] {
  if (!Array.isArray(input)) return [];
  const set = new Set<string>();
  for (const item of input) {
    if (typeof item === 'string' && NetworkValidators.isValidMac(item)) {
      set.add(NetworkValidators.normalizeMac(item));
    }
  }
  return Array.from(set).slice(0, 200);
}

function sanitizeDailyUsage(input: unknown): DailyUsageEntry[] {
  if (!Array.isArray(input)) return [];
  return input
    .filter((entry): entry is DailyUsageEntry => {
      if (!entry || typeof entry !== 'object') return false;
      const e = entry as Record<string, unknown>;
      return (
        typeof e.date === 'string' &&
        DATE_RE.test(e.date) &&
        Number.isFinite(Number(e.usedMb)) &&
        Number(e.usedMb) >= 0
      );
    })
    .map((e) => ({
      date: e.date,
      usedMb: safeFiniteNumber(e.usedMb, 0, 0, 100_000_000),
      lastRxMb: safeFiniteNumber(e.lastRxMb, 0, 0, 100_000_000),
      lastTxMb: safeFiniteNumber(e.lastTxMb, 0, 0, 100_000_000),
    }))
    .slice(-MAX_DAILY_USAGE_DAYS);
}

function sanitizeWifiSchedule(input: unknown): WifiScheduleConfig {
  if (!input || typeof input !== 'object' || Array.isArray(input)) {
    return { ...DEFAULT_WIFI_SCHEDULE };
  }
  const obj = input as Record<string, unknown>;
  const rawDays = Array.isArray(obj.days) ? obj.days : DEFAULT_WIFI_SCHEDULE.days;
  const days = Array.from(
    new Set(
      rawDays
        .map((d) => Number(d))
        .filter((d) => Number.isInteger(d) && d >= 0 && d <= 6),
    ),
  ).sort((a, b) => a - b);

  return {
    enabled: Boolean(obj.enabled),
    offTime:
      typeof obj.offTime === 'string' && TIME_RE.test(obj.offTime)
        ? obj.offTime
        : DEFAULT_WIFI_SCHEDULE.offTime,
    onTime:
      typeof obj.onTime === 'string' && TIME_RE.test(obj.onTime)
        ? obj.onTime
        : DEFAULT_WIFI_SCHEDULE.onTime,
    days: days.length > 0 ? days : [...DEFAULT_WIFI_SCHEDULE.days],
  };
}

function sanitizeNotifications(input: unknown): NotificationSettings {
  if (!input || typeof input !== 'object' || Array.isArray(input)) {
    return { ...DEFAULT_NOTIFICATION_SETTINGS };
  }
  const obj = input as Record<string, unknown>;
  const threshold = Number(obj.snrThresholdDb);
  return {
    enabled: Boolean(obj.enabled),
    onNewDevice:
      obj.onNewDevice === undefined ? true : Boolean(obj.onNewDevice),
    onSnrDrop: obj.onSnrDrop === undefined ? true : Boolean(obj.onSnrDrop),
    onWanIpChange:
      obj.onWanIpChange === undefined ? true : Boolean(obj.onWanIpChange),
    onQuotaWarning:
      obj.onQuotaWarning === undefined ? true : Boolean(obj.onQuotaWarning),
    snrThresholdDb:
      Number.isFinite(threshold) && threshold >= 3 && threshold <= 20
        ? Math.round(threshold)
        : DEFAULT_NOTIFICATION_SETTINGS.snrThresholdDb,
  };
}

function sanitizeNextDnsConfig(input: unknown): NextDnsConfig {
  if (!input || typeof input !== 'object' || Array.isArray(input)) {
    return { ...DEFAULT_NEXTDNS_CONFIG };
  }
  const obj = input as Record<string, unknown>;
  const rawProfile =
    typeof obj.profileId === 'string'
      ? obj.profileId.trim().toLowerCase()
      : '';
  const profileId = /^[a-z0-9]{6}$/.test(rawProfile) ? rawProfile : '';
  const primaryIpv4 =
    typeof obj.primaryIpv4 === 'string' &&
    NetworkValidators.isValidIpv4(obj.primaryIpv4)
      ? obj.primaryIpv4.trim()
      : NEXTDNS_DEFAULT_PRIMARY;
  const secondaryIpv4 =
    typeof obj.secondaryIpv4 === 'string' &&
    NetworkValidators.isValidIpv4(obj.secondaryIpv4)
      ? obj.secondaryIpv4.trim()
      : NEXTDNS_DEFAULT_SECONDARY;
  return {
    profileId,
    primaryIpv4,
    secondaryIpv4,
    autoLinkOnIpChange:
      obj.autoLinkOnIpChange === undefined
        ? true
        : Boolean(obj.autoLinkOnIpChange),
    lastLinkedIp:
      typeof obj.lastLinkedIp === 'string' &&
      (SAFE_IP_LABEL_RE.test(obj.lastLinkedIp) || obj.lastLinkedIp === 'تم التحديث')
        ? obj.lastLinkedIp.trim().slice(0, 45)
        : '',
    lastLinkedAtMs:
      obj.lastLinkedAtMs !== null &&
      obj.lastLinkedAtMs !== undefined &&
      Number.isFinite(Number(obj.lastLinkedAtMs)) &&
      Number(obj.lastLinkedAtMs) > 0
        ? Number(obj.lastLinkedAtMs)
        : null,
  };
}

class WebCredentialsStore {
  private memoryPassword = '';
  private memoryNextDnsToken = '';

  loadSettings(): RouterConnectionSettings {
    const prefs = readPrefs();
    return {
      ...prefs,
      hasSavedPassword: this.memoryPassword.length > 0,
    };
  }

  loadPassword(): string {
    return this.memoryPassword;
  }

  saveSettings(
    gatewayIp: string,
    username: string,
    newPassword: string | null,
  ): void {
    const current = readPrefs();
    const cleanGateway = gatewayIp.trim();
    writeJson(STORAGE_KEY, {
      ...current,
      gatewayIp: NetworkValidators.isSupportedGatewayIp(cleanGateway)
        ? cleanGateway
        : DEFAULT_GATEWAY_IP,
      username: username.trim().slice(0, 40) || DEFAULT_USERNAME,
    });
    if (newPassword !== null) {
      this.memoryPassword = newPassword;
    }
  }

  saveThemeMode(themeMode: ThemeMode): void {
    writeJson(STORAGE_KEY, { ...readPrefs(), themeMode });
  }

  saveAmoledBlack(enabled: boolean): void {
    writeJson(STORAGE_KEY, { ...readPrefs(), amoledBlack: enabled });
  }

  saveAutoRefreshSeconds(seconds: number): void {
    const allowed = AUTO_REFRESH_OPTIONS_SECONDS.includes(seconds)
      ? seconds
      : 0;
    writeJson(STORAGE_KEY, { ...readPrefs(), autoRefreshSeconds: allowed });
  }

  saveQuotaConfig(quota: QuotaConfig): void {
    const totalGb = Math.max(10, quota.totalGb);
    writeJson(STORAGE_KEY, {
      ...readPrefs(),
      quota: {
        totalGb,
        remainingGb: Math.min(totalGb, Math.max(0, quota.remainingGb)),
        daysLeftInCycle: Math.min(31, Math.max(0, quota.daysLeftInCycle)),
        cycleStartDate: quota.cycleStartDate ?? '',
      },
    });
  }

  clearPassword(): void {
    this.memoryPassword = '';
  }

  loadDeviceAliases(): Record<string, string> {
    return sanitizeAliases(readJson<unknown>(ALIASES_KEY, {}));
  }

  saveDeviceAlias(macAddress: string, alias: string): void {
    if (!NetworkValidators.isValidMac(macAddress)) return;
    const aliases = this.loadDeviceAliases();
    const key = NetworkValidators.normalizeMac(macAddress);
    const trimmed = alias.trim().slice(0, MAX_ALIAS_LENGTH);
    if (!trimmed) delete aliases[key];
    else aliases[key] = trimmed;
    writeJson(ALIASES_KEY, aliases);
  }

  clearAllDeviceAliases(): void {
    try {
      window.localStorage.removeItem(ALIASES_KEY);
    } catch {
      // Ignore
    }
  }

  loadDeviceCategories(): Record<string, DeviceCategory> {
    return sanitizeCategories(readJson<unknown>(CATEGORIES_KEY, {}));
  }

  saveDeviceCategory(macAddress: string, category: DeviceCategory): void {
    if (!NetworkValidators.isValidMac(macAddress)) return;
    const map = this.loadDeviceCategories();
    const key = NetworkValidators.normalizeMac(macAddress);
    if (category === DeviceCategory.UNKNOWN) delete map[key];
    else map[key] = category;
    writeJson(CATEGORIES_KEY, map);
  }

  loadTrustedMacs(): string[] {
    return sanitizeTrustedMacs(readJson<unknown>(TRUSTED_KEY, []));
  }

  toggleTrustedMac(macAddress: string): string[] {
    if (!NetworkValidators.isValidMac(macAddress)) return this.loadTrustedMacs();
    const normalized = NetworkValidators.normalizeMac(macAddress);
    const set = new Set(this.loadTrustedMacs());
    if (set.has(normalized)) set.delete(normalized);
    else set.add(normalized);
    const next = Array.from(set);
    writeJson(TRUSTED_KEY, next);
    return next;
  }

  clearTrustedMacs(): void {
    try {
      window.localStorage.removeItem(TRUSTED_KEY);
    } catch {
      // Ignore
    }
  }

  loadKnownDevices(): Record<string, { name: string; ip: string; firstSeenMs: number }> {
    const raw = readJson<unknown>(KNOWN_DEVICES_KEY, {});
    if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return {};
    const out: Record<string, { name: string; ip: string; firstSeenMs: number }> = {};
    for (const [k, v] of Object.entries(raw as Record<string, unknown>)) {
      if (UNSAFE_KEYS.has(k) || !NetworkValidators.isValidMac(k)) continue;
      if (!v || typeof v !== 'object') continue;
      const obj = v as Record<string, unknown>;
      out[NetworkValidators.normalizeMac(k)] = {
        name: typeof obj.name === 'string' ? obj.name.slice(0, 64) : 'Device',
        ip: typeof obj.ip === 'string' ? obj.ip.slice(0, 45) : '--',
        firstSeenMs: Number(obj.firstSeenMs) || Date.now(),
      };
    }
    return out;
  }

  saveKnownDevices(
    map: Record<string, { name: string; ip: string; firstSeenMs: number }>,
  ): void {
    writeJson(KNOWN_DEVICES_KEY, map);
  }

  clearKnownDevices(): void {
    try {
      window.localStorage.removeItem(KNOWN_DEVICES_KEY);
    } catch {
      // Ignore
    }
  }

  loadEvents(): NetworkEvent[] {
    const arr = readJson<unknown>(EVENTS_KEY, []);
    if (!Array.isArray(arr)) return [];
    return arr
      .filter((item): item is NetworkEvent => {
        if (!item || typeof item !== 'object') return false;
        const e = item as Record<string, unknown>;
        return (
          typeof e.id === 'string' &&
          typeof e.kind === 'string' &&
          VALID_EVENT_KINDS.has(e.kind) &&
          typeof e.title === 'string' &&
          typeof e.detail === 'string' &&
          Number.isFinite(Number(e.timestampMs)) &&
          Number(e.timestampMs) > 0
        );
      })
      .map((e) => ({
        id: e.id.slice(0, 48),
        kind: e.kind,
        title: e.title.slice(0, 120),
        detail: e.detail.slice(0, 200),
        timestampMs: Number(e.timestampMs),
      }))
      .slice(0, MAX_EVENTS);
  }

  appendEvents(events: NetworkEvent[]): NetworkEvent[] {
    if (events.length === 0) return this.loadEvents();
    const existing = this.loadEvents();
    const merged = [...events, ...existing].slice(0, MAX_EVENTS);
    writeJson(EVENTS_KEY, merged);
    return merged;
  }

  clearEvents(): void {
    try {
      window.localStorage.removeItem(EVENTS_KEY);
    } catch {
      // Ignore
    }
  }

  // Daily usage history (tracks real rx/tx deltas per day)
  loadDailyUsage(): DailyUsageEntry[] {
    return sanitizeDailyUsage(readJson<unknown>(DAILY_USAGE_KEY, []));
  }

  recordDailyUsageSnapshot(rxMb: number, txMb: number): DailyUsageEntry[] {
    const cleanRx = Math.max(0, Number(rxMb) || 0);
    const cleanTx = Math.max(0, Number(txMb) || 0);
    const currentTotal = cleanRx + cleanTx;
    if (currentTotal <= 0) return this.loadDailyUsage();

    const date = todayKey();
    const history = this.loadDailyUsage();
    const last = history[history.length - 1];

    if (!last) {
      const next = [
        { date, usedMb: 0, lastRxMb: cleanRx, lastTxMb: cleanTx },
      ];
      writeJson(DAILY_USAGE_KEY, next);
      return next;
    }

    const prevTotal = last.lastRxMb + last.lastTxMb;
    // Handle router reboot where counters reset to a smaller number
    const delta =
      currentTotal >= prevTotal ? currentTotal - prevTotal : currentTotal;

    if (last.date === date) {
      const updated = [...history];
      updated[updated.length - 1] = {
        date,
        usedMb: Math.max(0, last.usedMb + delta),
        lastRxMb: cleanRx,
        lastTxMb: cleanTx,
      };
      writeJson(DAILY_USAGE_KEY, updated);
      return updated;
    }

    const next = [
      ...history,
      {
        date,
        usedMb: delta,
        lastRxMb: cleanRx,
        lastTxMb: cleanTx,
      },
    ].slice(-MAX_DAILY_USAGE_DAYS);
    writeJson(DAILY_USAGE_KEY, next);
    return next;
  }

  clearDailyUsage(): void {
    try {
      window.localStorage.removeItem(DAILY_USAGE_KEY);
    } catch {
      // Ignore
    }
  }

  // Before / After DSL baseline snapshot
  loadDslBaseline(): DslBaselineSnapshot | null {
    const raw = readJson<unknown>(DSL_BASELINE_KEY, null);
    if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return null;
    const obj = raw as Record<string, unknown>;
    if (!Number.isFinite(Number(obj.capturedAtMs))) return null;
    return {
      label:
        typeof obj.label === 'string' && obj.label.trim()
          ? obj.label.trim().slice(0, 48)
          : 'قراءة سابقة',
      capturedAtMs: Number(obj.capturedAtMs),
      downstreamMbps: Number(obj.downstreamMbps) || 0,
      upstreamMbps: Number(obj.upstreamMbps) || 0,
      maxDownstreamMbps: Number(obj.maxDownstreamMbps) || 0,
      noiseMarginDb: Number(obj.noiseMarginDb) || 0,
      attenuationDb: Number(obj.attenuationDb) || 0,
      crcErrors: Math.max(0, Number(obj.crcErrors) || 0),
      fecErrors: Math.max(0, Number(obj.fecErrors) || 0),
    };
  }

  saveDslBaseline(dsl: DslInfo, label: string): DslBaselineSnapshot {
    const snap: DslBaselineSnapshot = {
      label: label.trim().slice(0, 48) || 'قراءة قبل التعديل',
      capturedAtMs: Date.now(),
      downstreamMbps: dsl.downstreamMbps,
      upstreamMbps: dsl.upstreamMbps,
      maxDownstreamMbps: dsl.maxDownstreamMbps,
      noiseMarginDb: dsl.noiseMarginDb,
      attenuationDb: dsl.attenuationDb,
      crcErrors: dsl.crcErrors,
      fecErrors: dsl.fecErrors,
    };
    writeJson(DSL_BASELINE_KEY, snap);
    return snap;
  }

  clearDslBaseline(): void {
    try {
      window.localStorage.removeItem(DSL_BASELINE_KEY);
    } catch {
      // Ignore
    }
  }

  // Wi-Fi schedule
  loadWifiSchedule(): WifiScheduleConfig {
    return sanitizeWifiSchedule(readJson<unknown>(WIFI_SCHEDULE_KEY, null));
  }

  saveWifiSchedule(config: WifiScheduleConfig): WifiScheduleConfig {
    const clean = sanitizeWifiSchedule(config);
    writeJson(WIFI_SCHEDULE_KEY, clean);
    return clean;
  }

  // Browser notification settings
  loadNotificationSettings(): NotificationSettings {
    return sanitizeNotifications(readJson<unknown>(NOTIFICATIONS_KEY, null));
  }

  saveNotificationSettings(
    config: NotificationSettings,
  ): NotificationSettings {
    const clean = sanitizeNotifications(config);
    writeJson(NOTIFICATIONS_KEY, clean);
    return clean;
  }

  // NextDNS config (non-secret in localStorage; Linked IP token in memory only)
  loadNextDnsConfig(): NextDnsConfig {
    return sanitizeNextDnsConfig(readJson<unknown>(NEXTDNS_KEY, null));
  }

  saveNextDnsConfig(config: NextDnsConfig): NextDnsConfig {
    const clean = sanitizeNextDnsConfig(config);
    writeJson(NEXTDNS_KEY, clean);
    return clean;
  }

  loadNextDnsLinkToken(): string {
    return this.memoryNextDnsToken;
  }

  saveNextDnsLinkToken(token: string): void {
    this.memoryNextDnsToken = token.trim().slice(0, 128);
  }

  clearNextDnsLinkToken(): void {
    this.memoryNextDnsToken = '';
  }

  // Non-sensitive local backup export / import (never includes passwords or tokens)
  exportBackupJson(): string {
    const prefs = readPrefs();
    const payload = {
      app: 'network-manager',
      version: 1,
      exportedAt: new Date().toISOString(),
      data: {
        quota: prefs.quota,
        aliases: this.loadDeviceAliases(),
        categories: this.loadDeviceCategories(),
        trustedMacs: this.loadTrustedMacs(),
        dailyUsage: this.loadDailyUsage(),
        dslBaseline: this.loadDslBaseline(),
        wifiSchedule: this.loadWifiSchedule(),
        notifications: this.loadNotificationSettings(),
        nextDns: this.loadNextDnsConfig(),
      },
    };
    return JSON.stringify(payload, null, 2);
  }

  importBackupJson(
    rawJson: string,
  ): { ok: true; summary: string } | { ok: false; error: string } {
    if (rawJson.length > MAX_BACKUP_BYTES) {
      return { ok: false, error: 'حجم ملف النسخة الاحتياطية أكبر من الحد المسموح (128 KB).' };
    }
    let parsed: unknown;
    try {
      parsed = JSON.parse(rawJson);
    } catch {
      return { ok: false, error: 'ملف JSON غير صالح.' };
    }
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return { ok: false, error: 'بنية النسخة الاحتياطية غير صحيحة.' };
    }
    const root = parsed as Record<string, unknown>;
    if (root.app !== 'network-manager' || !root.data || typeof root.data !== 'object') {
      return { ok: false, error: 'هذا الملف ليس نسخة احتياطية من تطبيق مدير الشبكة.' };
    }
    const data = root.data as Record<string, unknown>;

    const aliases = sanitizeAliases(data.aliases);
    const categories = sanitizeCategories(data.categories);
    const trustedMacs = sanitizeTrustedMacs(data.trustedMacs);
    const dailyUsage = sanitizeDailyUsage(data.dailyUsage);
    const wifiSchedule = sanitizeWifiSchedule(data.wifiSchedule);
    const notifications = sanitizeNotifications(data.notifications);

    writeJson(ALIASES_KEY, aliases);
    writeJson(CATEGORIES_KEY, categories);
    writeJson(TRUSTED_KEY, trustedMacs);
    writeJson(DAILY_USAGE_KEY, dailyUsage);
    writeJson(WIFI_SCHEDULE_KEY, wifiSchedule);
    writeJson(NOTIFICATIONS_KEY, notifications);

    if (data.quota && typeof data.quota === 'object') {
      const q = data.quota as Record<string, unknown>;
      const totalGb = safeFiniteNumber(q.totalGb, 250, 10, 10_000);
      this.saveQuotaConfig({
        totalGb,
        remainingGb: safeFiniteNumber(q.remainingGb, 0, 0, totalGb),
        daysLeftInCycle: Math.round(safeFiniteNumber(q.daysLeftInCycle, 0, 0, 31)),
        cycleStartDate:
          typeof q.cycleStartDate === 'string' &&
          (q.cycleStartDate === '' || DATE_RE.test(q.cycleStartDate))
            ? q.cycleStartDate
            : '',
      });
    }

    if (
      data.dslBaseline &&
      typeof data.dslBaseline === 'object' &&
      !Array.isArray(data.dslBaseline)
    ) {
      const b = data.dslBaseline as Record<string, unknown>;
      if (
        Number.isFinite(Number(b.capturedAtMs)) &&
        Number(b.capturedAtMs) > 0
      ) {
        writeJson(DSL_BASELINE_KEY, {
          label:
            typeof b.label === 'string' && b.label.trim()
              ? b.label.trim().slice(0, 48)
              : 'قراءة سابقة',
          capturedAtMs: Number(b.capturedAtMs),
          downstreamMbps: safeFiniteNumber(b.downstreamMbps, 0, 0, 10_000),
          upstreamMbps: safeFiniteNumber(b.upstreamMbps, 0, 0, 10_000),
          maxDownstreamMbps: safeFiniteNumber(b.maxDownstreamMbps, 0, 0, 10_000),
          noiseMarginDb: safeFiniteNumber(b.noiseMarginDb, 0, 0, 100),
          attenuationDb: safeFiniteNumber(b.attenuationDb, 0, 0, 200),
          crcErrors: Math.round(safeFiniteNumber(b.crcErrors, 0, 0, 1_000_000_000)),
          fecErrors: Math.round(safeFiniteNumber(b.fecErrors, 0, 0, 1_000_000_000)),
        });
      }
    }

    if (data.nextDns && typeof data.nextDns === 'object') {
      this.saveNextDnsConfig(sanitizeNextDnsConfig(data.nextDns));
    }

    return {
      ok: true,
      summary: `تمت الاستعادة (${Object.keys(aliases).length} اسم، ${trustedMacs.length} جهاز موثوق، ${dailyUsage.length} يوم استهلاك).`,
    };
  }
}

export const credentialsStore = new WebCredentialsStore();
