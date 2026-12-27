import React, { useEffect, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Copy,
  ExternalLink,
  Eye,
  EyeOff,
  Link2,
  RefreshCw,
  Shield,
  ShieldCheck,
} from 'lucide-react';
import {
  NetworkValidators,
  NEXTDNS_DEFAULT_PRIMARY,
  NEXTDNS_DEFAULT_SECONDARY,
  NextDnsConfig,
  NextDnsTestResult,
  RouterSnapshot,
} from '../../data/routerModels';
import { NetworkDiagnostics } from '../../data/networkDiagnostics';
import {
  AlertBanner,
  ElevatedSectionCard,
  formatTimeShort,
  LtrTextField,
  StatusPill,
  SwitchToggle,
} from '../RouterComponents';

interface NextDnsCardProps {
  config: NextDnsConfig;
  hasLinkToken: boolean;
  snapshot: RouterSnapshot | null;
  isBusy: boolean;
  isLinking: boolean;
  onSaveConfig: (next: NextDnsConfig) => void;
  onSaveLinkToken: (token: string) => void;
  onClearLinkToken: () => void;
  onApplyToRouter: (primary: string, secondary: string) => void;
  onLinkNow: (profileId: string, tokenOverride?: string) => void;
  onMessage: (msg: string) => void;
}

function parseLinkIpInput(raw: string): { profileId?: string; token: string } {
  const trimmed = raw.trim();
  const match =
    /^https:\/\/link-ip\.nextdns\.io\/([a-z0-9]{6})\/([a-zA-Z0-9_-]{8,128})\/?$/i.exec(
      trimmed,
    );
  if (match) {
    return { profileId: match[1].toLowerCase(), token: match[2] };
  }
  return { token: trimmed };
}

export function NextDnsCard({
  config,
  hasLinkToken,
  snapshot,
  isBusy,
  isLinking,
  onSaveConfig,
  onSaveLinkToken,
  onClearLinkToken,
  onApplyToRouter,
  onLinkNow,
  onMessage,
}: NextDnsCardProps) {
  const [profileId, setProfileId] = useState(config.profileId);
  const [primaryIpv4, setPrimaryIpv4] = useState(config.primaryIpv4);
  const [secondaryIpv4, setSecondaryIpv4] = useState(config.secondaryIpv4);
  const [autoLink, setAutoLink] = useState(config.autoLinkOnIpChange);
  const [tokenInput, setTokenInput] = useState('');
  const [showToken, setShowToken] = useState(false);

  const [isTesting, setIsTesting] = useState(false);
  const [testResult, setTestResult] = useState<NextDnsTestResult | null>(null);
  const [testError, setTestError] = useState<string | null>(null);

  useEffect(() => {
    setProfileId(config.profileId);
    setPrimaryIpv4(config.primaryIpv4);
    setSecondaryIpv4(config.secondaryIpv4);
    setAutoLink(config.autoLinkOnIpChange);
  }, [
    config.profileId,
    config.primaryIpv4,
    config.secondaryIpv4,
    config.autoLinkOnIpChange,
  ]);

  const cleanProfile = profileId.trim().toLowerCase();
  const profileValid = !cleanProfile || /^[a-z0-9]{6}$/.test(cleanProfile);
  const primaryValid = NetworkValidators.isValidIpv4(primaryIpv4);
  const secondaryValid =
    !secondaryIpv4.trim() || NetworkValidators.isValidIpv4(secondaryIpv4);

  const isRouterOnNextDns =
    Boolean(snapshot) &&
    (snapshot?.primaryDns === primaryIpv4.trim() ||
      snapshot?.primaryDns === NEXTDNS_DEFAULT_PRIMARY ||
      Boolean(snapshot?.primaryDns?.startsWith('45.90.28.')) ||
      Boolean(snapshot?.primaryDns?.startsWith('45.90.30.')));

  const handleTokenChange = (val: string) => {
    const parsed = parseLinkIpInput(val);
    if (parsed.profileId) {
      setProfileId(parsed.profileId);
      setTokenInput(parsed.token);
      onMessage('تم استخراج Profile ID ورمز Linked IP من الرابط تلقائيًا.');
    } else {
      setTokenInput(val);
    }
  };

  const persistDraft = () => {
    onSaveConfig({
      ...config,
      profileId: /^[a-z0-9]{6}$/.test(cleanProfile) ? cleanProfile : '',
      primaryIpv4: primaryValid ? primaryIpv4.trim() : NEXTDNS_DEFAULT_PRIMARY,
      secondaryIpv4:
        secondaryIpv4.trim() && secondaryValid
          ? secondaryIpv4.trim()
          : NEXTDNS_DEFAULT_SECONDARY,
      autoLinkOnIpChange: autoLink,
    });
    if (tokenInput.trim()) {
      const parsed = parseLinkIpInput(tokenInput);
      onSaveLinkToken(parsed.token);
      setTokenInput('');
    }
  };

  const handleApplyAndSave = () => {
    persistDraft();
    onApplyToRouter(primaryIpv4.trim(), secondaryIpv4.trim());
  };

  const handleLinkClick = () => {
    const parsed = tokenInput.trim() ? parseLinkIpInput(tokenInput) : null;
    const effectiveProfile = parsed?.profileId || cleanProfile;
    const effectiveToken = parsed?.token;
    if (!/^[a-z0-9]{6}$/.test(effectiveProfile)) {
      onMessage('أدخل NextDNS Profile ID صحيحًا (6 أحرف أو أرقام).');
      return;
    }
    onSaveConfig({
      ...config,
      profileId: effectiveProfile,
      primaryIpv4: primaryValid ? primaryIpv4.trim() : NEXTDNS_DEFAULT_PRIMARY,
      secondaryIpv4:
        secondaryIpv4.trim() && secondaryValid
          ? secondaryIpv4.trim()
          : NEXTDNS_DEFAULT_SECONDARY,
      autoLinkOnIpChange: autoLink,
    });
    if (effectiveToken) {
      onSaveLinkToken(effectiveToken);
      setTokenInput('');
    }
    onLinkNow(effectiveProfile, effectiveToken);
  };

  const handleVerify = async () => {
    setIsTesting(true);
    setTestError(null);
    setTestResult(null);
    try {
      const res = await NetworkDiagnostics.testNextDnsClient();
      setTestResult(res);
    } catch (err) {
      setTestError(
        err instanceof Error
          ? err.message
          : 'تعذر التحقق من NextDNS مباشرة من المتصفح.',
      );
    } finally {
      setIsTesting(false);
    }
  };

  const dohUrl = cleanProfile && profileValid ? `https://dns.nextdns.io/${cleanProfile}` : '';
  const dotHost = cleanProfile && profileValid ? `${cleanProfile}.dns.nextdns.io` : '';

  const profileMismatch =
    testResult?.status === 'ok' &&
    cleanProfile &&
    profileValid &&
    testResult.profile &&
    testResult.profile.toLowerCase() !== cleanProfile;

  return (
    <ElevatedSectionCard
      title="تحويل الراوتر إلى NextDNS"
      icon={Shield}
      trailing={
        <StatusPill
          text={isRouterOnNextDns ? 'مفعّل على الراوتر' : 'إعداد كامل'}
          backgroundColor={
            isRouterOnNextDns
              ? 'var(--tertiary-container)'
              : 'var(--primary-container)'
          }
          color={
            isRouterOnNextDns
              ? 'var(--on-tertiary-container)'
              : 'var(--on-primary-container)'
          }
          dotColor={isRouterOnNextDns ? 'var(--tertiary)' : undefined}
        />
      }
    >
      <p className="text-[12px] text-[var(--on-surface-variant)] leading-[19px] mb-3">
        حوّل راوتر H188A إلى حسابك في NextDNS مع دعم ربط الـ IP الديناميكي
        (Linked IP) لفودافون، والتحقق الفوري من توجيه الطلبات.
      </p>

      {/* Step 1: Profile & IPv4 Servers */}
      <div className="space-y-2.5">
        <LtrTextField
          value={profileId}
          onChange={(v) => setProfileId(v.toLowerCase().slice(0, 6))}
          label="NextDNS Profile ID (6 أحرف/أرقام)"
          placeholder="abc123"
          isError={!profileValid}
          supportingText={
            !profileValid
              ? 'يجب أن يتكون من 6 أحرف إنجليزية أو أرقام (مثال: a1b2c3)'
              : null
          }
        />

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
          <LtrTextField
            value={primaryIpv4}
            onChange={setPrimaryIpv4}
            label="IPv4 الأساسي (من صفحة Setup)"
            inputMode="decimal"
            placeholder={NEXTDNS_DEFAULT_PRIMARY}
            isError={!primaryValid}
          />
          <LtrTextField
            value={secondaryIpv4}
            onChange={setSecondaryIpv4}
            label="IPv4 الاحتياطي"
            inputMode="decimal"
            placeholder={NEXTDNS_DEFAULT_SECONDARY}
            isError={!secondaryValid}
          />
        </div>

        <button
          type="button"
          disabled={isBusy || !snapshot || !primaryValid || !secondaryValid}
          onClick={handleApplyAndSave}
          className="w-full h-12 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[13.5px] font-bold flex items-center justify-center gap-2 hover:opacity-92 disabled:opacity-40 cursor-pointer"
        >
          <ShieldCheck className="w-[18px] h-[18px]" />
          <span>
            {snapshot
              ? 'تحويل الراوتر إلى NextDNS الآن'
              : 'اتصل بالراوتر لتطبيق NextDNS'}
          </span>
        </button>
      </div>

      {/* Step 2: Linked IP Dynamic Sync */}
      <div className="mt-4 pt-3.5 border-t border-[var(--outline-variant)]/70 space-y-2.5">
        <div className="flex items-center justify-between gap-2">
          <span className="text-[13px] font-bold text-[var(--on-surface)] inline-flex items-center gap-1.5">
            <Link2 className="w-4 h-4 text-[var(--primary)]" />
            <span>ربط الـ IP المتغير (Linked IP)</span>
          </span>
          {hasLinkToken && (
            <button
              type="button"
              onClick={onClearLinkToken}
              className="text-[11.5px] font-bold text-[var(--error)] hover:opacity-80 cursor-pointer"
            >
              مسح الرمز
            </button>
          )}
        </div>

        <LtrTextField
          value={tokenInput}
          onChange={handleTokenChange}
          label={
            hasLinkToken
              ? 'الرمز محفوظ بالذاكرة (ألصق رابطًا جديدًا للتغيير)'
              : 'ألصق رابط link-ip.nextdns.io أو رمز الربط'
          }
          placeholder="https://link-ip.nextdns.io/abc123/..."
          type={showToken ? 'text' : 'password'}
          trailing={
            <button
              type="button"
              aria-label={showToken ? 'إخفاء الرمز' : 'إظهار الرمز'}
              onClick={() => setShowToken((v) => !v)}
              className="w-9 h-9 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
            >
              {showToken ? (
                <EyeOff className="w-4 h-4" />
              ) : (
                <Eye className="w-4 h-4" />
              )}
            </button>
          }
        />

        <div className="flex items-center justify-between gap-3">
          <span className="text-[12.5px] text-[var(--on-surface)]">
            تحديث Linked IP تلقائيًا عند تغيّر WAN IP
          </span>
          <SwitchToggle
            checked={autoLink}
            onChange={(checked) => {
              setAutoLink(checked);
              onSaveConfig({
                ...config,
                profileId: /^[a-z0-9]{6}$/.test(cleanProfile) ? cleanProfile : '',
                primaryIpv4: primaryValid
                  ? primaryIpv4.trim()
                  : NEXTDNS_DEFAULT_PRIMARY,
                secondaryIpv4:
                  secondaryIpv4.trim() && secondaryValid
                    ? secondaryIpv4.trim()
                    : NEXTDNS_DEFAULT_SECONDARY,
                autoLinkOnIpChange: checked,
              });
            }}
            ariaLabel="تحديث Linked IP تلقائيًا"
          />
        </div>

        {config.lastLinkedAtMs && (
          <div className="rounded-[12px] bg-[var(--surface-container-high)] px-3 py-2 flex items-center justify-between text-[11.5px]">
            <span className="text-[var(--on-surface-variant)]">
              آخر ربط ناجح:{' '}
              <strong dir="ltr" className="font-mono-tabular text-[var(--on-surface)]">
                {config.lastLinkedIp || 'تم'}
              </strong>
            </span>
            <span dir="ltr" className="font-mono-tabular text-[var(--on-surface-variant)]">
              {formatTimeShort(config.lastLinkedAtMs)}
            </span>
          </div>
        )}

        <div className="grid grid-cols-2 gap-2">
          <button
            type="button"
            disabled={isLinking || (!hasLinkToken && !tokenInput.trim())}
            onClick={handleLinkClick}
            className="h-11 rounded-full border border-[var(--primary)] text-[var(--primary)] text-[12.5px] font-bold flex items-center justify-center gap-1.5 hover:bg-[var(--primary-container)]/40 disabled:opacity-40 cursor-pointer"
          >
            <RefreshCw className={`w-4 h-4 ${isLinking ? 'animate-spin' : ''}`} />
            <span>{isLinking ? 'جارٍ الربط…' : 'ربط IP الآن'}</span>
          </button>
          <button
            type="button"
            onClick={() => {
              persistDraft();
              onMessage('تم حفظ إعدادات NextDNS.');
            }}
            className="h-11 rounded-full border border-[var(--outline)] text-[12.5px] font-semibold text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            حفظ الإعدادات
          </button>
        </div>

        <p className="text-[11px] text-[var(--on-surface-variant)] leading-[16px]">
          يُحفظ رمز Linked IP في ذاكرة الجلسة فقط ولا يُكتب على القرص. لأن
          الراوتر يستخدم IPv4 العادي (port 53)، ربط الـ IP يضمن تطبيق فلاترك
          وحسابك فورًا.
        </p>
      </div>

      {/* Step 3: Live Verification via test.nextdns.io */}
      <div className="mt-4 pt-3.5 border-t border-[var(--outline-variant)]/70 space-y-2.5">
        <button
          type="button"
          disabled={isTesting}
          onClick={handleVerify}
          className="w-full h-11 rounded-full border border-[var(--outline)] text-[13px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-2 hover:bg-[var(--surface-container-high)] disabled:opacity-50 cursor-pointer"
        >
          <ShieldCheck className="w-4 h-4" />
          <span>
            {isTesting ? 'جارٍ التحقق من NextDNS…' : 'تحقق من عمل NextDNS الآن'}
          </span>
        </button>

        {testError && (
          <div className="text-[12px] text-[var(--error)]">{testError}</div>
        )}

        {testResult && (
          <AlertBanner
            icon={
              testResult.status === 'ok' && !profileMismatch
                ? CheckCircle2
                : AlertTriangle
            }
            title={
              testResult.status === 'ok'
                ? profileMismatch
                  ? 'يعمل NextDNS لكن على ملف مختلف!'
                  : 'NextDNS يعمل بنجاح'
                : 'الشبكة لا تستخدم NextDNS حاليًا'
            }
            message={
              testResult.status === 'ok'
                ? `البروتوكول: ${testResult.protocol || '—'} • الملف: ${testResult.profile || 'غير محدد'} • الخادم: ${testResult.server || '—'}`
                : 'تأكد من تطبيق عناوين IPv4 على الراوتر وتحديث Linked IP ثم أعد المحاولة.'
            }
            backgroundColor={
              testResult.status === 'ok' && !profileMismatch
                ? 'var(--tertiary-container)'
                : 'var(--warning-container)'
            }
            color={
              testResult.status === 'ok' && !profileMismatch
                ? 'var(--on-tertiary-container)'
                : 'var(--on-warning-container)'
            }
          />
        )}
      </div>

      {/* Step 4: Encrypted DoH/DoT endpoints for phones & PCs */}
      {dohUrl && dotHost && (
        <div className="mt-4 pt-3.5 border-t border-[var(--outline-variant)]/70 space-y-2">
          <div className="text-[12px] font-bold text-[var(--on-surface)]">
            عناوين التشفير للأجهزة (DoT / DoH):
          </div>
          <div className="rounded-[12px] bg-[var(--surface-container-high)] px-3 py-2 flex items-center justify-between gap-2">
            <div className="min-w-0">
              <div className="text-[10.5px] text-[var(--on-surface-variant)]">
                Private DNS (Android / DoT)
              </div>
              <div dir="ltr" className="font-mono-tabular text-[12px] text-[var(--on-surface)] truncate">
                {dotHost}
              </div>
            </div>
            <button
              type="button"
              aria-label="نسخ عنوان DoT"
              onClick={async () => {
                await NetworkDiagnostics.copyToClipboard(dotHost);
                onMessage('تم نسخ عنوان Private DNS (DoT).');
              }}
              className="w-9 h-9 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container)] cursor-pointer shrink-0"
            >
              <Copy className="w-4 h-4" />
            </button>
          </div>
          <div className="rounded-[12px] bg-[var(--surface-container-high)] px-3 py-2 flex items-center justify-between gap-2">
            <div className="min-w-0">
              <div className="text-[10.5px] text-[var(--on-surface-variant)]">
                DNS-over-HTTPS (DoH)
              </div>
              <div dir="ltr" className="font-mono-tabular text-[12px] text-[var(--on-surface)] truncate">
                {dohUrl}
              </div>
            </div>
            <button
              type="button"
              aria-label="نسخ عنوان DoH"
              onClick={async () => {
                await NetworkDiagnostics.copyToClipboard(dohUrl);
                onMessage('تم نسخ عنوان DoH.');
              }}
              className="w-9 h-9 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container)] cursor-pointer shrink-0"
            >
              <Copy className="w-4 h-4" />
            </button>
          </div>
        </div>
      )}

      {/* Helpful external links */}
      <div className="grid grid-cols-2 gap-2 mt-3.5">
        <a
          href="https://my.nextdns.io/"
          target="_blank"
          rel="noopener noreferrer"
          className="h-10 rounded-full border border-[var(--outline-variant)] text-[12px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-1.5 hover:bg-[var(--surface-container-high)]"
        >
          <ExternalLink className="w-3.5 h-3.5" />
          <span>لوحة NextDNS</span>
        </a>
        <a
          href="https://test.nextdns.io/"
          target="_blank"
          rel="noopener noreferrer"
          className="h-10 rounded-full border border-[var(--outline-variant)] text-[12px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-1.5 hover:bg-[var(--surface-container-high)]"
        >
          <ExternalLink className="w-3.5 h-3.5" />
          <span>صفحة الفحص الرسمية</span>
        </a>
      </div>
    </ElevatedSectionCard>
  );
}
