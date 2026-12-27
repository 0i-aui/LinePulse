export enum ThemeMode {
  SYSTEM = 'SYSTEM',
  LIGHT = 'LIGHT',
  DARK = 'DARK',
}

export const THEME_MODE_LABELS: Record<ThemeMode, string> = {
  [ThemeMode.SYSTEM]: 'تلقائي',
  [ThemeMode.LIGHT]: 'فاتح',
  [ThemeMode.DARK]: 'داكن',
};

export enum DeviceCategory {
  UNKNOWN = 'unknown',
  PHONE = 'phone',
  LAPTOP = 'laptop',
  TV = 'tv',
  GAMING = 'gaming',
  CAMERA = 'camera',
  PRINTER = 'printer',
  NETWORK = 'network',
  IOT = 'iot',
}

export const DEVICE_CATEGORY_LABELS: Record<DeviceCategory, string> = {
  [DeviceCategory.UNKNOWN]: 'غير مصنّف',
  [DeviceCategory.PHONE]: 'هاتف',
  [DeviceCategory.LAPTOP]: 'كمبيوتر',
  [DeviceCategory.TV]: 'تلفاز ذكي',
  [DeviceCategory.GAMING]: 'ألعاب',
  [DeviceCategory.CAMERA]: 'كاميرا',
  [DeviceCategory.PRINTER]: 'طابعة',
  [DeviceCategory.NETWORK]: 'مقوّي/شبكة',
  [DeviceCategory.IOT]: 'جهاز ذكي',
};

export type NetworkEventKind =
  | 'device_joined'
  | 'device_left'
  | 'ip_changed'
  | 'device_blocked'
  | 'device_unblocked'
  | 'wifi_updated'
  | 'dns_updated'
  | 'wan_reconnected'
  | 'router_rebooted'
  | 'mac_filter_updated';

export interface NetworkEvent {
  id: string;
  kind: NetworkEventKind;
  title: string;
  detail: string;
  timestampMs: number;
}

export interface RouterStatus {
  model: string;
  firmware: string;
  hardwareVersion: string;
  bootVersion: string;
  connectionState: string;
  uptime: string;
  serialNumber: string;
  wanIpMasked: string;
  wanIp: string;
}

export type WifiStandard24g = 'b,g,n' | 'g,n' | 'b';

export const WIFI_STANDARD_OPTIONS: Array<{
  value: WifiStandard24g;
  label: string;
  detail: string;
}> = [
  {
    value: 'b,g,n',
    label: 'b/g/n (عادي)',
    detail: 'أقصى توافق وسرعة طبيعية لشبكة 2.4 GHz',
  },
  {
    value: 'g,n',
    label: 'g/n (أسرع)',
    detail: 'يلغي وضع 802.11b القديم لتحسين الاستقرار',
  },
  {
    value: 'b',
    label: '802.11b فقط (~5 Mbps)',
    detail: 'حيلة الحفاظ على الباقة الفعلية على راوتر H188A (يؤثر على كل أجهزة 2.4G)',
  },
];

export interface WifiSettings {
  ssid: string;
  band: string;
  maxDevices: number;
  signalPercent: number;
  wifiStandard24g: WifiStandard24g;
  standardFieldSupported: boolean;
  enabled: boolean;
  channel: string;
  hidden: boolean;
  ssid5g: string | null;
  enabled5g: boolean;
  channel5g: string;
  hidden5g: boolean;
  viewName24g?: string | null;
  viewName5g?: string | null;
  guest?: GuestWifiSettings | null;
}

export interface GuestWifiSettings {
  ssid: string;
  enabled: boolean;
  maxDevices: number;
  hidden: boolean;
  viewName: string | null;
}

export interface GuestWifiUpdate {
  ssid: string;
  password: string | null;
  enabled: boolean;
  maxDevices: number;
  hidden: boolean;
}

export interface StaticDhcpLease {
  viewName: string;
  macAddress: string;
  ipAddress: string;
  hostName: string;
  enabled: boolean;
}

export type MacFilterMode = 'disabled' | 'blacklist' | 'whitelist';

export interface MacFilterEntry {
  viewName: string;
  macAddress: string;
  enabled: boolean;
  name: string;
  wlanRef: string;
}

export interface MacFilterState {
  mode: MacFilterMode;
  modeDetected: boolean;
  entries: MacFilterEntry[];
  aclViewName: string | null;
  policyField: 'ACLPolicy' | 'FilterMode' | 'Mode' | null;
  controlEnabledField: boolean;
}

export interface DslBaselineSnapshot {
  label: string;
  capturedAtMs: number;
  downstreamMbps: number;
  upstreamMbps: number;
  maxDownstreamMbps: number;
  noiseMarginDb: number;
  attenuationDb: number;
  crcErrors: number;
  fecErrors: number;
}

export interface DailyUsageEntry {
  date: string; // YYYY-MM-DD
  usedMb: number;
  lastRxMb: number;
  lastTxMb: number;
}

export interface WifiScheduleConfig {
  enabled: boolean;
  offTime: string; // HH:MM
  onTime: string; // HH:MM
  days: number[]; // 0=Sun..6=Sat
}

export interface NotificationSettings {
  enabled: boolean;
  onNewDevice: boolean;
  onSnrDrop: boolean;
  onWanIpChange: boolean;
  onQuotaWarning: boolean;
  snrThresholdDb: number;
}

export interface NextDnsConfig {
  profileId: string;
  primaryIpv4: string;
  secondaryIpv4: string;
  autoLinkOnIpChange: boolean;
  lastLinkedIp: string;
  lastLinkedAtMs: number | null;
}

export interface NextDnsTestResult {
  status: string;
  protocol?: string;
  profile?: string;
  server?: string;
  client?: string;
  srcIP?: string;
  destIP?: string;
}

export const NEXTDNS_DEFAULT_PRIMARY = '45.90.28.0';
export const NEXTDNS_DEFAULT_SECONDARY = '45.90.30.0';

export interface WifiUpdate {
  ssid: string;
  password: string | null;
  maxDevices: number;
  wifiStandard24g: WifiStandard24g;
  enabled: boolean;
  signalPercent: number;
  channel: string;
  hidden: boolean;
  ssid5g: string | null;
  password5g: string | null;
  enabled5g: boolean;
  channel5g: string;
  hidden5g: boolean;
}

export interface ConnectedDevice {
  name: string;
  macMasked: string;
  ipMasked: string;
  connectionType: string;
  macAddress: string;
  ipAddress: string;
  isBlocked: boolean;
  isOnline: boolean;
}

export interface DslInfo {
  lineStatus: string;
  downstreamMbps: number;
  upstreamMbps: number;
  attenuationDb: number;
  noiseMarginDb: number;
  maxDownstreamMbps: number;
  maxUpstreamMbps: number;
  modulation: string;
  upstreamAttenuationDb: number;
  upstreamNoiseMarginDb: number;
  crcErrors: number;
  fecErrors: number;
}

export interface DslHealthReport {
  score: number;
  overallLabel: string;
  snrLabel: string;
  attenuationLabel: string;
  notes: string[];
}

export interface LineHistoryPoint {
  downstreamMbps: number;
  upstreamMbps: number;
  noiseMarginDb: number;
  timestampMs: number;
}

export interface DnsPreset {
  id: string;
  name: string;
  primary: string;
  secondary: string;
  description: string;
  badge: string;
}

export const DNS_PRESETS: DnsPreset[] = [
  {
    id: 'cloudflare',
    name: 'Cloudflare',
    primary: '1.1.1.1',
    secondary: '1.0.0.1',
    description: 'سريع جدًا وخصوصية عالية',
    badge: 'الأسرع',
  },
  {
    id: 'google',
    name: 'Google DNS',
    primary: '8.8.8.8',
    secondary: '8.8.4.4',
    description: 'ثابت وموثوق للألعاب والتصفح',
    badge: 'ألعاب',
  },
  {
    id: 'cloudflare_family',
    name: 'Cloudflare Family',
    primary: '1.1.1.3',
    secondary: '1.0.0.3',
    description: 'حجب المواقع الضارة والإباحية',
    badge: 'عائلي',
  },
  {
    id: 'cleanbrowsing_family',
    name: 'CleanBrowsing',
    primary: '185.228.168.168',
    secondary: '185.228.169.168',
    description: 'تصفية عائلية مشددة وآمنة للأطفال',
    badge: 'حماية',
  },
  {
    id: 'opendns_family',
    name: 'OpenDNS Family',
    primary: '208.67.222.123',
    secondary: '208.67.220.123',
    description: 'حماية العائلة والمحتوى الآمن',
    badge: 'عائلي',
  },
  {
    id: 'adguard',
    name: 'AdGuard DNS',
    primary: '94.140.14.14',
    secondary: '94.140.15.15',
    description: 'تقليل الإعلانات والتتبع',
    badge: 'إعلانات',
  },
  {
    id: 'quad9',
    name: 'Quad9 Security',
    primary: '9.9.9.9',
    secondary: '149.112.112.112',
    description: 'حماية من التصيد والبرمجيات',
    badge: 'أمان',
  },
  {
    id: 'nextdns',
    name: 'NextDNS',
    primary: '45.90.28.0',
    secondary: '45.90.30.0',
    description: 'تصفية مخصصة وحظر إعلانات وتحليلات',
    badge: 'احترافي',
  },
];

export interface RouterSnapshot {
  status: RouterStatus;
  wifi: WifiSettings;
  devices: ConnectedDevice[];
  dsl: DslInfo;
  primaryDns: string;
  secondaryDns: string;
  usageTodayMb: number;
  rxMb: number;
  txMb: number;
  capturedAtMs: number;
  staticDhcpLeases?: StaticDhcpLease[];
  macFilter?: MacFilterState;
}

export interface QuotaConfig {
  totalGb: number;
  remainingGb: number;
  daysLeftInCycle: number;
  cycleStartDate?: string;
}

export const VODAFONE_PLANS_GB = [140, 200, 250, 400, 600, 1000];

export function computeQuotaMetrics(quota: QuotaConfig) {
  const usedGb = Math.max(0, quota.totalGb - quota.remainingGb);
  const usedFraction =
    quota.totalGb <= 0 ? 0 : Math.min(1, Math.max(0, usedGb / quota.totalGb));
  const dailyBudgetGb =
    quota.daysLeftInCycle <= 0
      ? quota.remainingGb
      : Math.max(0, quota.remainingGb / quota.daysLeftInCycle);
  return { usedGb, usedFraction, dailyBudgetGb };
}

export interface RouterConnectionSettings {
  gatewayIp: string;
  username: string;
  hasSavedPassword: boolean;
  themeMode: ThemeMode;
  amoledBlack: boolean;
  autoRefreshSeconds: number;
  quota: QuotaConfig;
}

export const DEFAULT_GATEWAY_IP = '192.168.1.1';
export const DEFAULT_USERNAME = 'vodafone';
export const AUTO_REFRESH_OPTIONS_SECONDS = [0, 15, 30, 60];

export const SUPPORTED_GATEWAY_IPS = [
  '192.168.1.1',
  '192.168.0.1',
  '192.168.1.254',
  '192.168.2.1',
  '192.168.8.1',
  '192.168.100.1',
  '10.0.0.1',
];

export const APP_NAME = 'مدير الشبكة';
export const APP_VERSION = '1.0.0';

export function evaluateDslHealth(dsl: DslInfo): DslHealthReport {
  const notes: string[] = [];
  let score = 100;

  let snrStatus: string;
  if (dsl.noiseMarginDb <= 0) {
    score -= 20;
    snrStatus = 'غير متاح';
  } else if (dsl.noiseMarginDb >= 12) {
    snrStatus = 'ممتاز';
  } else if (dsl.noiseMarginDb >= 8) {
    score -= 10;
    snrStatus = 'جيد';
  } else if (dsl.noiseMarginDb >= 6) {
    score -= 25;
    notes.push(
      `هامش الضوضاء (SNR) على الحافة (${dsl.noiseMarginDb} dB) — قد يحدث تقطيع بسيط عند الذروة.`,
    );
    snrStatus = 'مقبول';
  } else {
    score -= 45;
    notes.push(
      `هامش الضوضاء منخفض جدًا (${dsl.noiseMarginDb} dB) — راجع سلك التليفون والسبليتر.`,
    );
    snrStatus = 'ضعيف';
  }

  let attStatus: string;
  if (dsl.attenuationDb <= 0) {
    attStatus = 'غير متاح';
  } else if (dsl.attenuationDb <= 15) {
    attStatus = 'ممتاز (قريب من الكابينة)';
  } else if (dsl.attenuationDb <= 25) {
    score -= 10;
    attStatus = 'جيد';
  } else if (dsl.attenuationDb <= 35) {
    score -= 20;
    notes.push(
      `التوهين متوسط إلى مرتفع (${dsl.attenuationDb} dB) بسبب المسافة عن الكابينة.`,
    );
    attStatus = 'متوسط';
  } else {
    score -= 35;
    notes.push(
      `التوهين مرتفع (${dsl.attenuationDb} dB) — تأكد من سلامة اللحامات والسلك الأرضي.`,
    );
    attStatus = 'مرتفع';
  }

  if (dsl.crcErrors >= 100) {
    score -= 20;
    notes.push(
      `أخطاء CRC مرتفعة (${dsl.crcErrors}) — يشير لتشويش على الخط أو وصلة رديئة.`,
    );
  } else if (dsl.crcErrors > 0) {
    score -= 5;
  }

  if (dsl.maxDownstreamMbps > 0 && dsl.downstreamMbps > 0) {
    const headroom = dsl.maxDownstreamMbps - dsl.downstreamMbps;
    if (headroom >= 15 && dsl.noiseMarginDb >= 10) {
      notes.push(
        `الخط يتحمل سرعة أعلى (الحد الأقصى النظري ${dsl.maxDownstreamMbps} Mbps).`,
      );
    } else if (dsl.downstreamMbps >= dsl.maxDownstreamMbps * 0.95) {
      notes.push(
        `الخط يعمل قرب أقصى قدرة متاحة حاليًا (${dsl.maxDownstreamMbps} Mbps).`,
      );
    }
  }

  if (notes.length === 0) {
    notes.push('حالة الخط مستقرة ولا توجد مشاكل ظاهرة.');
  }

  const clampedScore = Math.min(100, Math.max(0, score));
  const overallLabel =
    clampedScore >= 85
      ? 'ممتاز'
      : clampedScore >= 65
        ? 'جيد'
        : clampedScore >= 45
          ? 'متوسط'
          : 'يحتاج فحص';

  return {
    score: clampedScore,
    overallLabel,
    snrLabel: snrStatus,
    attenuationLabel: attStatus,
    notes,
  };
}

export function recommendedVodafoneTier(dsl: DslInfo): string {
  const capacity =
    dsl.maxDownstreamMbps > 0 ? dsl.maxDownstreamMbps : dsl.downstreamMbps;
  if (capacity >= 95) return 'باقة 100+ Mbps';
  if (capacity >= 65) return 'باقة 70 Mbps';
  if (capacity >= 28) return 'باقة 30 Mbps';
  if (capacity > 0) return `أقصى سرعة ${Math.floor(capacity)} Mbps`;
  return 'غير محدد';
}

export function buildSupportReport(
  snapshot: RouterSnapshot,
  hideSensitiveInfo: boolean,
): string {
  const online = snapshot.devices.filter((d) => d.isOnline && !d.isBlocked).length;
  const blocked = snapshot.devices.filter((d) => d.isBlocked).length;
  const wan = hideSensitiveInfo
    ? snapshot.status.wanIpMasked
    : snapshot.status.wanIp;
  return [
    'تقرير حالة خط Vodafone Home DSL (مدير الشبكة)',
    `الموديل: ${snapshot.status.model}`,
    `الفيرموير: ${snapshot.status.firmware}`,
    snapshot.status.hardwareVersion && snapshot.status.hardwareVersion !== '--'
      ? `الهاردوير: ${snapshot.status.hardwareVersion}`
      : null,
    `حالة الخط: ${snapshot.dsl.lineStatus} (${snapshot.dsl.modulation})`,
    `وقت التشغيل: ${snapshot.status.uptime}`,
    `التنزيل: ${snapshot.dsl.downstreamMbps} Mbps (أقصى: ${snapshot.dsl.maxDownstreamMbps} Mbps)`,
    `الرفع: ${snapshot.dsl.upstreamMbps} Mbps (أقصى: ${snapshot.dsl.maxUpstreamMbps} Mbps)`,
    `SNR Down/Up: ${snapshot.dsl.noiseMarginDb} / ${snapshot.dsl.upstreamNoiseMarginDb} dB`,
    `Attenuation Down/Up: ${snapshot.dsl.attenuationDb} / ${snapshot.dsl.upstreamAttenuationDb} dB`,
    `CRC / FEC: ${snapshot.dsl.crcErrors} / ${snapshot.dsl.fecErrors}`,
    `DNS: ${snapshot.primaryDns} / ${snapshot.secondaryDns}`,
    `WAN IP: ${wan}`,
    `الأجهزة: ${online} متصل • ${blocked} محظور`,
  ]
    .filter((line): line is string => line !== null)
    .join('\n');
}

export interface FirmwareCheckResult {
  status: 'up_to_date_known' | 'older_than_known' | 'newer_than_known' | 'unknown';
  installedVersion: string;
  latestKnownReference: string;
  title: string;
  summary: string;
}

const LATEST_KNOWN_VDF_H188A_LABEL = 'V2.1.1P10_VDF';

function parseH188aVdfVersionTuple(
  raw: string,
): [number, number, number, number, number] | null {
  const m =
    /V(\d+)\.(\d+)\.(\d+)(?:P(\d+))?(?:N(\d+))?/i.exec(raw.trim());
  if (!m) return null;
  return [
    Number(m[1]) || 0,
    Number(m[2]) || 0,
    Number(m[3]) || 0,
    Number(m[4]) || 0,
    Number(m[5]) || 0,
  ];
}

function compareTuples(
  a: [number, number, number, number, number],
  b: [number, number, number, number, number],
): number {
  for (let i = 0; i < 5; i++) {
    if (a[i] !== b[i]) return a[i] - b[i];
  }
  return 0;
}

/**
 * Compares the router's actual installed firmware version against verified
 * Vodafone Egypt ZTE ZXHN H188A V2.1.1 reference builds.
 * Note: Vodafone Egypt distributes H188A updates exclusively via TR-069 OTA;
 * no public official download endpoint or firmware server API exists.
 */
export function evaluateRouterFirmware(
  installedVersion: string,
  model = 'ZTE ZXHN H188A',
): FirmwareCheckResult {
  const clean = installedVersion.trim();
  const isVdf = /_VDF/i.test(clean);
  const isH188a = /H188A/i.test(clean) || /H188A/i.test(model);

  if (!clean || clean === '--') {
    return {
      status: 'unknown',
      installedVersion: clean || 'غير معروف',
      latestKnownReference: LATEST_KNOWN_VDF_H188A_LABEL,
      title: 'اتصل بالراوتر لقراءة الإصدار الفعلي',
      summary:
        'لا توجد نسخة مرفوعة للتحميل العام؛ تحديثات فودافون تصل تلقائيًا للراوتر عبر TR-069.',
    };
  }

  const installedTuple = parseH188aVdfVersionTuple(clean);
  const latestRefTuple: [number, number, number, number, number] = [2, 1, 1, 10, 0];
  const commonStableTuple: [number, number, number, number, number] = [2, 1, 1, 9, 3];

  if (!isH188a || !installedTuple) {
    return {
      status: 'unknown',
      installedVersion: clean,
      latestKnownReference: isH188a ? LATEST_KNOWN_VDF_H188A_LABEL : 'غير محدد لهذا الموديل',
      title: 'إصدار مخصص غير معروف رقميًا',
      summary:
        'تصل تحديثات فودافون للراوترات تلقائيًا عبر شبكة DSL (TR-069). عند وجود تقطيع أو مشاكل، تواصل مع دعم فودافون 16888.',
    };
  }

  const cmpLatest = compareTuples(installedTuple, latestRefTuple);
  if (cmpLatest > 0) {
    return {
      status: 'newer_than_known',
      installedVersion: clean,
      latestKnownReference: LATEST_KNOWN_VDF_H188A_LABEL,
      title: 'أحدث من المرجع المعروف',
      summary: `راوترك يعمل بإصدار أحدث (${clean}) من آخر إصدار مرجعي مسجّل. يستمر تحديث فودافون تلقائيًا عبر TR-069.`,
    };
  }

  if (cmpLatest === 0 || compareTuples(installedTuple, commonStableTuple) >= 0) {
    return {
      status: 'up_to_date_known',
      installedVersion: clean,
      latestKnownReference: LATEST_KNOWN_VDF_H188A_LABEL,
      title:
        cmpLatest === 0
          ? 'على أحدث إصدار مرجعي معروف'
          : 'ضمن أحدث خط تحديثات V2.1.1 المعروف',
      summary: isVdf
        ? `الإصدار ${clean} ضمن خط تحديثات فودافون مصر المستقر (H188A V2.1.1P9–P10). لا توجد روابط تحميل رسمية عامة؛ تصل التحديثات تلقائيًا عبر TR-069.`
        : `الإصدار ${clean} حديث. تصل التحديثات الرسمية تلقائيًا من مزود الخدمة عبر TR-069.`,
    };
  }

  return {
    status: 'older_than_known',
    installedVersion: clean,
    latestKnownReference: LATEST_KNOWN_VDF_H188A_LABEL,
    title: 'توجد إصدارات أحدث معروفة من فودافون',
    summary: `إصدارك الحالي (${clean}) أقدم من خط ${LATEST_KNOWN_VDF_H188A_LABEL}. أعد تشغيل الراوتر لإتاحة التحديث التلقائي عبر TR-069 أو اطلب تحديث السوفتوير من دعم فودافون (16888).`,
  };
}

const utf8Encoder = new TextEncoder();
const macRegex = /^([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}$/;

export const NetworkValidators = {
  utf8ByteLength(value: string): number {
    return utf8Encoder.encode(value.trim()).length;
  },

  isValidSsid(ssid: string): boolean {
    const value = ssid.trim();
    const bytes = utf8Encoder.encode(value).length;
    return value.length > 0 && bytes <= 32;
  },

  isValidWifiPassword(password: string): boolean {
    return password.length >= 8 && password.length <= 63;
  },

  isValidIpv4(ip: string): boolean {
    const parts = ip.trim().split('.');
    if (parts.length !== 4) return false;
    return parts.every((part) => {
      if (!/^\d+$/.test(part)) return false;
      const num = Number(part);
      return num >= 0 && num <= 255 && part === String(num);
    });
  },

  isSupportedGatewayIp(ip: string): boolean {
    return (
      NetworkValidators.isValidIpv4(ip) &&
      SUPPORTED_GATEWAY_IPS.includes(ip.trim())
    );
  },

  isValidMac(mac: string): boolean {
    return macRegex.test(mac.trim());
  },

  normalizeMac(mac: string): string {
    return mac.trim().replaceAll('-', ':').toUpperCase();
  },
};
