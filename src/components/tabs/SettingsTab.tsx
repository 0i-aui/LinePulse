import React, { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Bell,
  CheckCircle2,
  Download,
  ExternalLink,
  Eye,
  EyeOff,
  Info,
  LogOut,
  Monitor,
  Moon,
  Palette,
  Power,
  RefreshCw,
  Router,
  Shield,
  Sun,
  Upload,
} from 'lucide-react';
import {
  APP_NAME,
  APP_VERSION,
  AUTO_REFRESH_OPTIONS_SECONDS,
  DEFAULT_GATEWAY_IP,
  evaluateRouterFirmware,
  NetworkValidators,
  NotificationSettings,
  RouterConnectionSettings,
  RouterSnapshot,
  SUPPORTED_GATEWAY_IPS,
  THEME_MODE_LABELS,
  ThemeMode,
} from '../../data/routerModels';
import {
  AlertBanner,
  ElevatedSectionCard,
  InfoRow,
  LtrTextField,
  StatusPill,
  SwitchToggle,
} from '../RouterComponents';

interface SettingsTabProps {
  connectionSettings: RouterConnectionSettings;
  notificationSettings: NotificationSettings;
  snapshot: RouterSnapshot | null;
  isConnected: boolean;
  isBusy: boolean;
  isRefreshing: boolean;
  testResultMessage: string | null;
  testResultIsSuccess: boolean | null;
  aliasCount: number;
  trustedCount: number;
  eventsCount: number;
  onSaveAndTest: (
    gatewayIp: string,
    username: string,
    newPassword: string | null,
  ) => void;
  onTestConnection: (
    gatewayIp: string,
    username: string,
    typedPassword: string | null,
  ) => void;
  onCheckFirmware: () => void;
  onThemeModeChange: (mode: ThemeMode) => void;
  onAmoledBlackChange: (enabled: boolean) => void;
  onAutoRefreshChange: (seconds: number) => void;
  onNotificationSettingsChange: (next: NotificationSettings) => void;
  onExportBackup: () => void;
  onImportBackup: (rawJson: string) => void;
  onEditQuota: () => void;
  onClearAliases: () => void;
  onClearTrusted: () => void;
  onClearEvents: () => void;
  onClearPassword: () => void;
  onLogout: () => void;
  onRebootClick: () => void;
}

export function SettingsTab({
  connectionSettings,
  notificationSettings,
  snapshot,
  isConnected,
  isBusy,
  isRefreshing,
  testResultMessage,
  testResultIsSuccess,
  aliasCount,
  trustedCount,
  eventsCount,
  onSaveAndTest,
  onTestConnection,
  onCheckFirmware,
  onThemeModeChange,
  onAmoledBlackChange,
  onAutoRefreshChange,
  onNotificationSettingsChange,
  onExportBackup,
  onImportBackup,
  onEditQuota,
  onClearAliases,
  onClearTrusted,
  onClearEvents,
  onClearPassword,
  onLogout,
  onRebootClick,
}: SettingsTabProps) {
  const [gatewayIp, setGatewayIp] = useState(connectionSettings.gatewayIp);
  const [username, setUsername] = useState(connectionSettings.username);
  const [passwordInput, setPasswordInput] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    setGatewayIp(connectionSettings.gatewayIp);
    setUsername(connectionSettings.username);
  }, [connectionSettings.gatewayIp, connectionSettings.username]);

  const gatewayValid = NetworkValidators.isSupportedGatewayIp(gatewayIp);
  const targetIp = NetworkValidators.isSupportedGatewayIp(gatewayIp.trim())
    ? gatewayIp.trim()
    : DEFAULT_GATEWAY_IP;

  const firmwareInfo = evaluateRouterFirmware(
    snapshot?.status.firmware ?? '--',
    snapshot?.status.model ?? 'ZTE ZXHN H188A',
  );
  const fwColor =
    firmwareInfo.status === 'up_to_date_known' ||
    firmwareInfo.status === 'newer_than_known'
      ? 'var(--tertiary)'
      : firmwareInfo.status === 'older_than_known'
        ? 'var(--warning)'
        : 'var(--on-surface-variant)';
  const fwBg =
    firmwareInfo.status === 'up_to_date_known' ||
    firmwareInfo.status === 'newer_than_known'
      ? 'var(--tertiary-container)'
      : firmwareInfo.status === 'older_than_known'
        ? 'var(--warning-container)'
        : 'var(--surface-container-high)';

  return (
    <div className="space-y-3.5 pb-6">
      {/* Connection Settings */}
      <ElevatedSectionCard title="الاتصال المباشر بالراوتر" icon={Router}>
        <div className="space-y-3">
          <LtrTextField
            value={gatewayIp}
            onChange={setGatewayIp}
            label="عنوان الراوتر (Gateway IP)"
            inputMode="decimal"
            isError={!gatewayValid}
            supportingText={
              !gatewayValid ? 'اختر عنوانًا من القائمة المدعومة أدناه' : null
            }
          />
          <div>
            <p className="text-[12px] text-[var(--on-surface-variant)] mb-1.5">
              لأسباب أمنية، الاتصال المحلي متاح فقط للعناوين التالية:
            </p>
            <div className="flex flex-wrap gap-1.5">
              {SUPPORTED_GATEWAY_IPS.map((presetIp) => {
                const selected = gatewayIp.trim() === presetIp;
                return (
                  <button
                    key={presetIp}
                    type="button"
                    onClick={() => setGatewayIp(presetIp)}
                    className={`px-3 py-1.5 rounded-[10px] font-mono-tabular text-[12px] font-semibold border transition-colors cursor-pointer ${
                      selected
                        ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                        : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                    }`}
                  >
                    {presetIp}
                  </button>
                );
              })}
            </div>
          </div>

          <LtrTextField
            value={username}
            onChange={setUsername}
            label="اسم المستخدم (مثل vodafone أو admin)"
          />

          <LtrTextField
            value={passwordInput}
            onChange={setPasswordInput}
            label={
              connectionSettings.hasSavedPassword
                ? 'كلمة سر جديدة (اتركها فارغة للإبقاء)'
                : 'كلمة سر الراوتر'
            }
            type={showPassword ? 'text' : 'password'}
            trailing={
              <button
                type="button"
                aria-label={
                  showPassword ? 'إخفاء كلمة السر' : 'إظهار كلمة السر'
                }
                onClick={() => setShowPassword((v) => !v)}
                className="w-9 h-9 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
              >
                {showPassword ? (
                  <EyeOff className="w-4 h-4" />
                ) : (
                  <Eye className="w-4 h-4" />
                )}
              </button>
            }
          />
        </div>

        {connectionSettings.hasSavedPassword && (
          <div className="mt-3 rounded-[14px] bg-[var(--tertiary-container)]/60 pr-3 pl-1 py-1.5 flex items-center gap-2">
            <Shield className="w-[18px] h-[18px] text-[var(--tertiary)] shrink-0" />
            <span className="text-[12px] text-[var(--on-tertiary-container)] flex-1">
              كلمة السر محفوظة في ذاكرة الجلسة فقط ولا تُكتب على القرص
            </span>
            <button
              type="button"
              onClick={onClearPassword}
              className="px-3 py-1.5 rounded-full text-[12.5px] font-bold text-[var(--error)] hover:bg-black/5 cursor-pointer"
            >
              مسح
            </button>
          </div>
        )}

        {testResultMessage && (
          <div className="mt-3">
            <AlertBanner
              icon={testResultIsSuccess ? CheckCircle2 : AlertCircle}
              title={
                testResultIsSuccess ? 'نجح اختبار الاتصال' : 'فشل اختبار الاتصال'
              }
              message={testResultMessage}
              backgroundColor={
                testResultIsSuccess
                  ? 'var(--tertiary-container)'
                  : 'var(--error-container)'
              }
              color={
                testResultIsSuccess
                  ? 'var(--on-tertiary-container)'
                  : 'var(--on-error-container)'
              }
            />
          </div>
        )}

        <div className="flex items-center gap-2 mt-3.5">
          <button
            type="button"
            disabled={isBusy || !gatewayValid}
            onClick={() => {
              onSaveAndTest(
                gatewayIp.trim(),
                username.trim(),
                passwordInput || null,
              );
              setPasswordInput('');
            }}
            className="flex-1 h-12 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[13.5px] font-bold hover:opacity-92 disabled:opacity-40 cursor-pointer"
          >
            حفظ واتصال
          </button>
          <button
            type="button"
            disabled={isBusy || !gatewayValid}
            onClick={() =>
              onTestConnection(
                gatewayIp.trim(),
                username.trim(),
                passwordInput || null,
              )
            }
            className="px-6 h-12 rounded-full border border-[var(--outline)] text-[13.5px] font-semibold text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] disabled:opacity-40 cursor-pointer"
          >
            اختبار
          </button>
        </div>

        {(isConnected || connectionSettings.hasSavedPassword) && (
          <button
            type="button"
            disabled={isBusy}
            onClick={onLogout}
            className="mt-2.5 w-full h-11 rounded-full border border-[var(--outline-variant)] text-[13px] font-semibold text-[var(--error)] flex items-center justify-center gap-2 hover:bg-[var(--error-container)]/40 disabled:opacity-40 cursor-pointer"
          >
            <LogOut className="w-4 h-4" />
            <span>تسجيل الخروج وإنهاء جلسة الراوتر</span>
          </button>
        )}
      </ElevatedSectionCard>

      {/* Theme Selector */}
      <ElevatedSectionCard title="المظهر" icon={Palette}>
        <div className="grid grid-cols-3 gap-2">
          {[ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK].map((mode) => {
            const selected = connectionSettings.themeMode === mode;
            const Icon =
              mode === ThemeMode.SYSTEM
                ? Monitor
                : mode === ThemeMode.LIGHT
                  ? Sun
                  : Moon;
            return (
              <button
                key={mode}
                type="button"
                onClick={() => onThemeModeChange(mode)}
                className={`rounded-[18px] py-3.5 px-2 flex flex-col items-center gap-1.5 border transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] border-[var(--primary)] border-[1.5px] text-[var(--on-primary-container)]'
                    : 'bg-[var(--surface-container-high)] border-[var(--card-border)] text-[var(--on-surface)] hover:opacity-90'
                }`}
              >
                <Icon
                  className="w-[22px] h-[22px]"
                  style={{
                    color: selected
                      ? 'var(--primary)'
                      : 'var(--on-surface-variant)',
                  }}
                />
                <span className="text-[12px] font-bold">
                  {THEME_MODE_LABELS[mode]}
                </span>
              </button>
            );
          })}
        </div>

        {connectionSettings.themeMode !== ThemeMode.LIGHT && (
          <div className="mt-3 pt-3 border-t border-[var(--outline-variant)] flex items-center justify-between gap-3">
            <div className="min-w-0">
              <div className="text-[13.5px] font-semibold text-[var(--on-surface)]">
                وضع AMOLED الأسود النقي
              </div>
              <div className="text-[12px] text-[var(--on-surface-variant)]">
                خلفية سوداء بالكامل لشاشات Samsung وOne UI
              </div>
            </div>
            <SwitchToggle
              checked={connectionSettings.amoledBlack}
              onChange={onAmoledBlackChange}
              ariaLabel="وضع AMOLED الأسود النقي"
            />
          </div>
        )}
      </ElevatedSectionCard>

      {/* Auto-Refresh & Data Preferences */}
      <ElevatedSectionCard title="المراقبة والبيانات المحلية" icon={Router}>
        <p className="text-[12px] text-[var(--on-surface-variant)] mb-2">
          تحديث بيانات الخط والأجهزة تلقائيًا:
        </p>
        <div className="flex flex-wrap gap-2 mb-3">
          {AUTO_REFRESH_OPTIONS_SECONDS.map((sec) => {
            const selected = connectionSettings.autoRefreshSeconds === sec;
            return (
              <button
                key={sec}
                type="button"
                onClick={() => onAutoRefreshChange(sec)}
                className={`px-3.5 py-1.5 rounded-[12px] text-[12.5px] font-semibold border transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                    : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                }`}
              >
                {sec === 0 ? 'إيقاف' : `كل ${sec} ث`}
              </button>
            );
          })}
        </div>
        <div className="grid grid-cols-2 gap-2">
          <button
            type="button"
            onClick={onEditQuota}
            className="h-11 rounded-full border border-[var(--outline)] text-[13px] font-semibold text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            إعدادات الباقة
          </button>
          <button
            type="button"
            disabled={aliasCount === 0}
            onClick={onClearAliases}
            className="h-11 rounded-full border border-[var(--outline)] text-[13px] font-semibold text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
          >
            مسح الأسماء ({aliasCount})
          </button>
          <button
            type="button"
            disabled={trustedCount === 0}
            onClick={onClearTrusted}
            className="h-11 rounded-full border border-[var(--outline)] text-[13px] font-semibold text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
          >
            مسح الموثوقين ({trustedCount})
          </button>
          <button
            type="button"
            disabled={eventsCount === 0}
            onClick={onClearEvents}
            className="h-11 rounded-full border border-[var(--outline)] text-[13px] font-semibold text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
          >
            مسح السجل ({eventsCount})
          </button>
        </div>
      </ElevatedSectionCard>

      {/* Browser Notifications */}
      <ElevatedSectionCard
        title="تنبيهات المتصفح الفورية"
        icon={Bell}
        trailing={
          <SwitchToggle
            checked={notificationSettings.enabled}
            onChange={(enabled) =>
              onNotificationSettingsChange({
                ...notificationSettings,
                enabled,
              })
            }
            ariaLabel="تفعيل تنبيهات المتصفح"
          />
        }
      >
        <p className="text-[12px] text-[var(--on-surface-variant)] mb-3">
          تصلك إشعارات فورية أثناء فتح التطبيق عند انضمام جهاز جديد أو هبوط SNR
          أو تغيّر الـ WAN IP أو تجاوز الميزانية اليومية.
        </p>
        <div className="space-y-2.5">
          <div className="flex items-center justify-between gap-3">
            <span className="text-[13px] text-[var(--on-surface)]">
              تنبيه عند دخول جهاز غير موثوق
            </span>
            <SwitchToggle
              checked={notificationSettings.onNewDevice}
              onChange={(onNewDevice) =>
                onNotificationSettingsChange({
                  ...notificationSettings,
                  onNewDevice,
                })
              }
              ariaLabel="تنبيه جهاز جديد"
            />
          </div>
          <div className="flex items-center justify-between gap-3">
            <span className="text-[13px] text-[var(--on-surface)]">
              تنبيه عند هبوط SNR تحت {notificationSettings.snrThresholdDb} dB
            </span>
            <SwitchToggle
              checked={notificationSettings.onSnrDrop}
              onChange={(onSnrDrop) =>
                onNotificationSettingsChange({
                  ...notificationSettings,
                  onSnrDrop,
                })
              }
              ariaLabel="تنبيه هبوط SNR"
            />
          </div>
          <div className="flex items-center justify-between gap-3">
            <span className="text-[13px] text-[var(--on-surface)]">
              تنبيه عند تغيّر WAN IP
            </span>
            <SwitchToggle
              checked={notificationSettings.onWanIpChange}
              onChange={(onWanIpChange) =>
                onNotificationSettingsChange({
                  ...notificationSettings,
                  onWanIpChange,
                })
              }
              ariaLabel="تنبيه تغير IP"
            />
          </div>
          <div className="flex items-center justify-between gap-3">
            <span className="text-[13px] text-[var(--on-surface)]">
              تنبيه عند تجاوز استهلاك اليوم
            </span>
            <SwitchToggle
              checked={notificationSettings.onQuotaWarning}
              onChange={(onQuotaWarning) =>
                onNotificationSettingsChange({
                  ...notificationSettings,
                  onQuotaWarning,
                })
              }
              ariaLabel="تنبيه الباقة اليومية"
            />
          </div>
        </div>
      </ElevatedSectionCard>

      {/* Local Backup Export / Import */}
      <ElevatedSectionCard title="نسخ احتياطي واستعادة (JSON)" icon={Download}>
        <p className="text-[12px] text-[var(--on-surface-variant)] leading-[18px] mb-3">
          يحفظ ويستعيد الأسماء المخصصة، التصنيفات، الأجهزة الموثوقة، الباقة،
          الجدولة، وسجل الاستهلاك محليًا. لا يتم تضمين كلمات السر أو جلسات
          الدخول أبدًا.
        </p>
        <input
          ref={fileInputRef}
          type="file"
          accept="application/json,.json"
          className="hidden"
          onChange={async (e) => {
            const file = e.target.files?.[0];
            e.target.value = '';
            if (!file) return;
            if (file.size > 128 * 1024) {
              onImportBackup('__FILE_TOO_LARGE__');
              return;
            }
            const text = await file.text();
            onImportBackup(text);
          }}
        />
        <div className="grid grid-cols-2 gap-2">
          <button
            type="button"
            onClick={onExportBackup}
            className="h-11 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[13px] font-bold flex items-center justify-center gap-1.5 hover:opacity-92 cursor-pointer"
          >
            <Download className="w-4 h-4" />
            <span>تصدير نسخة</span>
          </button>
          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="h-11 rounded-full border border-[var(--outline)] text-[13px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-1.5 hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            <Upload className="w-4 h-4" />
            <span>استيراد نسخة</span>
          </button>
        </div>
      </ElevatedSectionCard>

      {/* System Actions */}
      <ElevatedSectionCard title="إجراءات النظام" icon={Power}>
        <button
          type="button"
          disabled={isBusy || !isConnected}
          onClick={onRebootClick}
          className="w-full h-12 rounded-full bg-[var(--error)] text-[var(--on-error)] text-[14px] font-bold flex items-center justify-center gap-2 hover:opacity-92 disabled:opacity-40 cursor-pointer"
        >
          <Power className="w-[18px] h-[18px]" />
          <span>إعادة تشغيل الراوتر</span>
        </button>
        <a
          href={`http://${targetIp}`}
          target="_blank"
          rel="noopener noreferrer"
          className="mt-2.5 w-full h-12 rounded-full border border-[var(--outline)] text-[13.5px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-2 hover:bg-[var(--surface-container-high)]"
        >
          <ExternalLink className="w-[18px] h-[18px]" />
          <span>فتح صفحة الراوتر في المتصفح</span>
        </a>
      </ElevatedSectionCard>

      {/* Router Firmware Status & Update Check */}
      <ElevatedSectionCard
        title="التحقق من تحديث الفيرموير"
        icon={Shield}
        trailing={
          <StatusPill
            text={
              firmwareInfo.status === 'up_to_date_known'
                ? 'محدّث'
                : firmwareInfo.status === 'newer_than_known'
                  ? 'أحدث'
                  : firmwareInfo.status === 'older_than_known'
                    ? 'إصدار أقدم'
                    : 'غير مقروء'
            }
            backgroundColor={fwBg}
            color={fwColor}
          />
        }
      >
        <InfoRow
          label="الإصدار المثبّت فعليًا"
          value={snapshot?.status.firmware || 'غير متصل'}
          ltrValue={Boolean(snapshot?.status.firmware && snapshot.status.firmware !== '--')}
        />
        {snapshot?.status.hardwareVersion &&
          snapshot.status.hardwareVersion !== '--' && (
            <InfoRow
              label="إصدار الهاردوير (HardwareVer)"
              value={snapshot.status.hardwareVersion}
              ltrValue
            />
          )}
        {snapshot?.status.bootVersion &&
          snapshot.status.bootVersion !== '--' && (
            <InfoRow
              label="إصدار Bootloader"
              value={snapshot.status.bootVersion}
              ltrValue
            />
          )}
        <InfoRow
          label="أحدث مرجع معروف لفودافون"
          value={firmwareInfo.latestKnownReference}
          ltrValue
        />

        <div className="mt-2.5">
          <AlertBanner
            icon={
              firmwareInfo.status === 'older_than_known'
                ? AlertTriangle
                : firmwareInfo.status === 'unknown'
                  ? Info
                  : CheckCircle2
            }
            title={firmwareInfo.title}
            message={firmwareInfo.summary}
            backgroundColor={fwBg}
            color={
              firmwareInfo.status === 'up_to_date_known' ||
              firmwareInfo.status === 'newer_than_known'
                ? 'var(--on-tertiary-container)'
                : firmwareInfo.status === 'older_than_known'
                  ? 'var(--on-warning-container)'
                  : 'var(--on-surface-variant)'
            }
          />
        </div>

        <button
          type="button"
          disabled={isBusy || isRefreshing || !connectionSettings.hasSavedPassword}
          onClick={onCheckFirmware}
          className="mt-3 w-full h-11 rounded-full border border-[var(--primary)] text-[var(--primary)] text-[13px] font-bold flex items-center justify-center gap-2 hover:bg-[var(--primary-container)]/40 disabled:opacity-40 cursor-pointer"
        >
          <RefreshCw className={`w-4 h-4 ${isRefreshing ? 'animate-spin' : ''}`} />
          <span>
            {isRefreshing
              ? 'جارٍ قراءة الإصدار من الراوتر…'
              : 'إعادة قراءة الإصدار والتحقق الآن'}
          </span>
        </button>

        <p className="text-[11px] text-[var(--on-surface-variant)] leading-[17px] mt-2.5">
          تحذير: لا تقم بتثبيت ملفات `.bin` من مواقع خارجية يدويًا على راوترات
          H188A V2 لأنها قد تسبب تعطّل الواي فاي أو تلف الجهاز. التحديثات
          الرسمية تصل تلقائيًا عبر شبكة فودافون (TR-069).
        </p>
      </ElevatedSectionCard>

      {/* About App */}
      <ElevatedSectionCard title={`حول ${APP_NAME}`} icon={Info}>
        <InfoRow label="اسم التطبيق" value={APP_NAME} />
        <InfoRow label="الإصدار" value={APP_VERSION} ltrValue />
        <InfoRow
          label="الراوترات المدعومة"
          value="ZTE H188A / H168N / H108N"
          ltrValue
        />
        <InfoRow
          label="تحديث الفيرموير"
          value="تلقائي عبر TR-069 (Vodafone)"
        />
        <p className="text-[11.5px] text-[var(--on-surface-variant)] leading-[18px] mt-2 pt-2 border-t border-[var(--outline-variant)]/60">
          ملخص المزايا الفعلية على ZTE H188A: إدارة 2.4/5 GHz ووضع 802.11b لتوفير
          الباقة، شبكة الضيوف، تصفية MAC (حظر / مسموح فقط)، تغيير DNS وNextDNS،
          حجز IP ثابت، إعادة ربط WAN وإعادة التشغيل.
        </p>
      </ElevatedSectionCard>
    </div>
  );
}
