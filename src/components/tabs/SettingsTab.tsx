import React, { useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  ExternalLink,
  Eye,
  EyeOff,
  Info,
  Monitor,
  Moon,
  Palette,
  Power,
  Router,
  Shield,
  Sun,
} from 'lucide-react';
import {
  APP_VERSION,
  AUTO_REFRESH_OPTIONS_SECONDS,
  DEFAULT_GATEWAY_IP,
  NetworkValidators,
  RouterConnectionSettings,
  SUPPORTED_GATEWAY_IPS,
  THEME_MODE_LABELS,
  ThemeMode,
} from '../../data/routerModels';
import {
  AlertBanner,
  ElevatedSectionCard,
  InfoRow,
  LtrTextField,
  SwitchToggle,
} from '../RouterComponents';

interface SettingsTabProps {
  connectionSettings: RouterConnectionSettings;
  isBusy: boolean;
  testResultMessage: string | null;
  testResultIsSuccess: boolean | null;
  aliasCount: number;
  onSaveAndTest: (
    gatewayIp: string,
    username: string,
    newPassword: string | null,
    useDemoMode: boolean,
  ) => void;
  onTestConnection: (
    gatewayIp: string,
    username: string,
    typedPassword: string | null,
    useDemoMode: boolean,
  ) => void;
  onThemeModeChange: (mode: ThemeMode) => void;
  onAmoledBlackChange: (enabled: boolean) => void;
  onAutoRefreshChange: (seconds: number) => void;
  onEditQuota: () => void;
  onClearAliases: () => void;
  onClearPassword: () => void;
  onRebootClick: () => void;
}

export function SettingsTab({
  connectionSettings,
  isBusy,
  testResultMessage,
  testResultIsSuccess,
  aliasCount,
  onSaveAndTest,
  onTestConnection,
  onThemeModeChange,
  onAmoledBlackChange,
  onAutoRefreshChange,
  onEditQuota,
  onClearAliases,
  onClearPassword,
  onRebootClick,
}: SettingsTabProps) {
  const [useDemoMode, setUseDemoMode] = useState(
    connectionSettings.useDemoMode,
  );
  const [gatewayIp, setGatewayIp] = useState(connectionSettings.gatewayIp);
  const [username, setUsername] = useState(connectionSettings.username);
  const [passwordInput, setPasswordInput] = useState('');
  const [showPassword, setShowPassword] = useState(false);

  useEffect(() => {
    setUseDemoMode(connectionSettings.useDemoMode);
    setGatewayIp(connectionSettings.gatewayIp);
    setUsername(connectionSettings.username);
  }, [
    connectionSettings.useDemoMode,
    connectionSettings.gatewayIp,
    connectionSettings.username,
  ]);

  const gatewayValid = NetworkValidators.isSupportedGatewayIp(gatewayIp);
  const targetIp = NetworkValidators.isValidIpv4(gatewayIp.trim())
    ? gatewayIp.trim()
    : DEFAULT_GATEWAY_IP;

  return (
    <div className="space-y-3.5 pb-6">
      {/* Connection Settings */}
      <ElevatedSectionCard title="الاتصال براوتر H188A" icon={Router}>
        <div
          className="rounded-[18px] px-3.5 py-2.5 flex items-center justify-between gap-3"
          style={{
            backgroundColor: useDemoMode
              ? 'var(--warning-container)'
              : 'var(--tertiary-container)',
            color: useDemoMode
              ? 'var(--on-warning-container)'
              : 'var(--on-tertiary-container)',
          }}
        >
          <div className="min-w-0">
            <div className="text-[13.5px] font-bold">
              وضع المعاينة التجريبي (Demo)
            </div>
            <div className="text-[12px] opacity-85">
              {useDemoMode
                ? 'يعرض بيانات تجريبية آمنة بدون راوتر'
                : 'الاتصال المباشر بالراوتر عبر LAN'}
            </div>
          </div>
          <SwitchToggle
            checked={useDemoMode}
            onChange={setUseDemoMode}
            ariaLabel="وضع المعاينة التجريبي"
          />
        </div>

        {!useDemoMode && (
          <div className="mt-3 space-y-3">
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
                لأسباب أمنية، HTTP المحلي متاح فقط للعناوين المحلية التالية:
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
              label="اسم المستخدم (مثل vodafone)"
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
        )}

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
            disabled={isBusy || (!useDemoMode && !gatewayValid)}
            onClick={() => {
              onSaveAndTest(
                gatewayIp.trim(),
                username.trim(),
                passwordInput || null,
                useDemoMode,
              );
              setPasswordInput('');
            }}
            className="flex-1 h-12 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[13.5px] font-bold hover:opacity-92 disabled:opacity-40 cursor-pointer"
          >
            {useDemoMode ? 'حفظ وضع المعاينة' : 'حفظ واتصال'}
          </button>
          <button
            type="button"
            disabled={isBusy || (!useDemoMode && !gatewayValid)}
            onClick={() =>
              onTestConnection(
                gatewayIp.trim(),
                username.trim(),
                passwordInput || null,
                useDemoMode,
              )
            }
            className="px-6 h-12 rounded-full border border-[var(--outline)] text-[13.5px] font-semibold text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] disabled:opacity-40 cursor-pointer"
          >
            اختبار
          </button>
        </div>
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

      {/* Auto-Refresh & Quota Preferences */}
      <ElevatedSectionCard title="المراقبة والتحديث التلقائي" icon={Router}>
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
            className="h-12 rounded-full border border-[var(--outline)] text-[13px] font-semibold text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            إعدادات الباقة
          </button>
          <button
            type="button"
            disabled={aliasCount === 0}
            onClick={onClearAliases}
            className="h-12 rounded-full border border-[var(--outline)] text-[13px] font-semibold text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
          >
            مسح الأسماء ({aliasCount})
          </button>
        </div>
      </ElevatedSectionCard>

      {/* System Actions */}
      <ElevatedSectionCard title="إجراءات النظام" icon={Power}>
        <button
          type="button"
          disabled={isBusy}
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

      {/* About App */}
      <ElevatedSectionCard title="حول التطبيق" icon={Info}>
        <InfoRow label="الإصدار" value={APP_VERSION} ltrValue />
        <InfoRow
          label="الجهاز المستهدف"
          value="Vodafone ZTE ZXHN H188A"
          ltrValue
        />
        <InfoRow label="الفيرموير" value="H188A V2.1.1P9N3_VDF" ltrValue />
      </ElevatedSectionCard>
    </div>
  );
}
