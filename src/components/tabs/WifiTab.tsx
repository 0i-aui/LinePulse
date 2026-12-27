import React, { useEffect, useMemo, useState } from 'react';
import {
  Copy,
  Eye,
  EyeOff,
  Gauge,
  Radio,
  Save,
  Share2,
  Signal,
  Smartphone,
  Wifi,
} from 'lucide-react';
import {
  NetworkValidators,
  RouterSnapshot,
  WifiUpdate,
} from '../../data/routerModels';
import { ZteH188aParser } from '../../data/zteH188aParser';
import { NetworkDiagnostics } from '../../data/networkDiagnostics';
import {
  AlertBanner,
  ElevatedSectionCard,
  LtrTextField,
  StatusPill,
  SwitchToggle,
} from '../RouterComponents';

const SPEED_OPTIONS: Array<number | null> = [null, 2, 5, 10, 15, 25];
const CHANNEL_24G_OPTIONS = [
  'Auto',
  ...Array.from({ length: 13 }, (_, i) => String(i + 1)),
];
const RECOMMENDED_24G_CHANNELS = new Set(['1', '6', '11']);
const CHANNEL_5G_OPTIONS = [
  'Auto',
  '36',
  '40',
  '44',
  '48',
  '149',
  '153',
  '157',
  '161',
];
const POWER_OPTIONS = [20, 40, 60, 80, 100];

function nearestPower(percent: number): number {
  return POWER_OPTIONS.reduce((best, cur) =>
    Math.abs(cur - percent) < Math.abs(best - percent) ? cur : best,
  );
}

interface WifiTabProps {
  snapshot: RouterSnapshot | null;
  isBusy: boolean;
  saveSuccessCount: number;
  onCopiedMessage: (msg: string) => void;
  onSaveWifi: (update: WifiUpdate) => void;
}

export function WifiTab({
  snapshot,
  isBusy,
  saveSuccessCount,
  onCopiedMessage,
  onSaveWifi,
}: WifiTabProps) {
  const wifi = snapshot?.wifi ?? null;

  const [ssid, setSsid] = useState(wifi?.ssid ?? '');
  const [newPassword, setNewPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [wifiEnabled, setWifiEnabled] = useState(wifi?.enabled ?? true);
  const [hiddenSsid, setHiddenSsid] = useState(wifi?.hidden ?? false);
  const [selectedChannel, setSelectedChannel] = useState(
    wifi?.channel ?? 'Auto',
  );
  const [selectedPower, setSelectedPower] = useState(
    nearestPower(wifi?.signalPercent ?? 100),
  );

  const [ssid5g, setSsid5g] = useState(wifi?.ssid5g ?? '');
  const [enabled5g, setEnabled5g] = useState(wifi?.enabled5g ?? false);
  const [selectedChannel5g, setSelectedChannel5g] = useState(
    wifi?.channel5g ?? 'Auto',
  );
  const [hidden5g, setHidden5g] = useState(wifi?.hidden5g ?? false);
  const [password5g, setPassword5g] = useState('');
  const [showPassword5g, setShowPassword5g] = useState(false);

  const [maxDevices, setMaxDevices] = useState(wifi?.maxDevices ?? 32);
  const [selectedSpeedLimit, setSelectedSpeedLimit] = useState<number | null>(
    wifi?.speedLimitMbps ?? null,
  );

  useEffect(() => {
    if (!wifi) return;
    setSsid(wifi.ssid);
    setWifiEnabled(wifi.enabled);
    setHiddenSsid(wifi.hidden);
    setSelectedChannel(wifi.channel);
    setSelectedPower(nearestPower(wifi.signalPercent));
    setSsid5g(wifi.ssid5g ?? '');
    setEnabled5g(wifi.enabled5g);
    setSelectedChannel5g(wifi.channel5g);
    setHidden5g(wifi.hidden5g);
    setMaxDevices(wifi.maxDevices);
    setSelectedSpeedLimit(wifi.speedLimitMbps);
  }, [
    wifi?.ssid,
    wifi?.enabled,
    wifi?.hidden,
    wifi?.channel,
    wifi?.signalPercent,
    wifi?.ssid5g,
    wifi?.enabled5g,
    wifi?.channel5g,
    wifi?.hidden5g,
    wifi?.maxDevices,
    wifi?.speedLimitMbps,
  ]);

  useEffect(() => {
    if (saveSuccessCount > 0) {
      setNewPassword('');
      setPassword5g('');
    }
  }, [saveSuccessCount]);

  const show5gSection =
    wifi?.ssid5g !== null && wifi?.ssid5g !== undefined
      ? true
      : snapshot?.isMockData === true;
  const initialPower = nearestPower(wifi?.signalPercent ?? 100);

  const ssidBytes = NetworkValidators.utf8ByteLength(ssid);
  const ssidValid = NetworkValidators.isValidSsid(ssid);
  const passValid =
    newPassword.length === 0 ||
    NetworkValidators.isValidWifiPassword(newPassword);
  const ssid5gBytes = NetworkValidators.utf8ByteLength(ssid5g);
  const ssid5gValid =
    !show5gSection ||
    ssid5g.trim() === '' ||
    NetworkValidators.isValidSsid(ssid5g);
  const pass5gValid =
    password5g.length === 0 ||
    NetworkValidators.isValidWifiPassword(password5g);

  const hasUnsavedChanges = useMemo(() => {
    if (!wifi) return false;
    return (
      ssid !== wifi.ssid ||
      newPassword.length > 0 ||
      wifiEnabled !== wifi.enabled ||
      hiddenSsid !== wifi.hidden ||
      selectedChannel.toLowerCase() !== wifi.channel.toLowerCase() ||
      selectedPower !== initialPower ||
      (show5gSection && ssid5g !== (wifi.ssid5g ?? '')) ||
      (show5gSection && enabled5g !== wifi.enabled5g) ||
      (show5gSection &&
        selectedChannel5g.toLowerCase() !== wifi.channel5g.toLowerCase()) ||
      (show5gSection && hidden5g !== wifi.hidden5g) ||
      password5g.length > 0 ||
      maxDevices !== wifi.maxDevices ||
      selectedSpeedLimit !== wifi.speedLimitMbps
    );
  }, [
    wifi,
    ssid,
    newPassword,
    wifiEnabled,
    hiddenSsid,
    selectedChannel,
    selectedPower,
    initialPower,
    show5gSection,
    ssid5g,
    enabled5g,
    selectedChannel5g,
    hidden5g,
    password5g,
    maxDevices,
    selectedSpeedLimit,
  ]);

  const canSave =
    !isBusy &&
    snapshot !== null &&
    ssidValid &&
    passValid &&
    ssid5gValid &&
    pass5gValid;

  const resetChanges = () => {
    if (!wifi) return;
    setSsid(wifi.ssid);
    setNewPassword('');
    setWifiEnabled(wifi.enabled);
    setHiddenSsid(wifi.hidden);
    setSelectedChannel(wifi.channel);
    setSelectedPower(initialPower);
    setSsid5g(wifi.ssid5g ?? '');
    setEnabled5g(wifi.enabled5g);
    setSelectedChannel5g(wifi.channel5g);
    setHidden5g(wifi.hidden5g);
    setPassword5g('');
    setMaxDevices(wifi.maxDevices);
    setSelectedSpeedLimit(wifi.speedLimitMbps);
  };

  return (
    <div className="space-y-3.5 pb-6">
      {hasUnsavedChanges && (
        <AlertBanner
          icon={Save}
          title="لديك تعديلات غير محفوظة"
          message="اضغط حفظ بالأسفل لتطبيق الإعدادات على الراوتر."
          backgroundColor="var(--warning-container)"
          color="var(--on-warning-container)"
          action={
            <button
              type="button"
              onClick={resetChanges}
              className="px-3 py-1.5 rounded-full text-[12.5px] font-bold hover:bg-black/5 cursor-pointer whitespace-nowrap"
            >
              تراجع
            </button>
          }
        />
      )}

      {/* Band Overview */}
      {wifi && (
        <div className="flex flex-wrap items-center gap-2">
          <StatusPill
            text={wifiEnabled ? '2.4 GHz مفعّل' : '2.4 GHz معطّل'}
            backgroundColor={
              wifiEnabled
                ? 'var(--tertiary-container)'
                : 'var(--surface-container-high)'
            }
            color={
              wifiEnabled
                ? 'var(--on-tertiary-container)'
                : 'var(--on-surface-variant)'
            }
            dotColor={wifiEnabled ? 'var(--tertiary)' : undefined}
          />
          {show5gSection && (
            <StatusPill
              text={enabled5g ? '5 GHz مفعّل' : '5 GHz معطّل'}
              backgroundColor={
                enabled5g
                  ? 'var(--secondary-container)'
                  : 'var(--surface-container-high)'
              }
              color={
                enabled5g
                  ? 'var(--on-secondary-container)'
                  : 'var(--on-surface-variant)'
              }
              dotColor={enabled5g ? 'var(--secondary)' : undefined}
            />
          )}
        </div>
      )}

      {/* 2.4 GHz Card */}
      <ElevatedSectionCard
        title="شبكة 2.4 GHz"
        icon={Wifi}
        trailing={
          <SwitchToggle
            checked={wifiEnabled}
            onChange={setWifiEnabled}
            ariaLabel="تفعيل شبكة 2.4 GHz"
          />
        }
      >
        <p className="text-[12px] text-[var(--on-surface-variant)] mb-3">
          القناة:{' '}
          {selectedChannel.toLowerCase() === 'auto'
            ? 'تلقائي'
            : `Ch ${selectedChannel}`}{' '}
          • قوة الإشارة: {selectedPower}%
        </p>

        <div className="space-y-3">
          <LtrTextField
            value={ssid}
            onChange={setSsid}
            label="اسم الشبكة (SSID)"
            isError={!ssidValid}
            supportingText={
              !ssidValid
                ? `يجب أن يكون بين 1 و32 بايت UTF-8 (الحالي: ${ssidBytes})`
                : `${ssidBytes} / 32 بايت`
            }
          />

          <LtrTextField
            value={newPassword}
            onChange={setNewPassword}
            label="كلمة سر جديدة (اختياري)"
            type={showPassword ? 'text' : 'password'}
            isError={!passValid}
            supportingText={
              !passValid
                ? `يجب أن تكون بين 8 و63 حرفًا (الحالي: ${newPassword.length})`
                : 'اتركها فارغة للإبقاء على كلمة السر الحالية'
            }
            trailing={
              <button
                type="button"
                aria-label={showPassword ? 'إخفاء كلمة السر' : 'إظهار كلمة السر'}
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

          <div className="flex items-center justify-between gap-3 pt-1">
            <div className="min-w-0">
              <div className="text-[13.5px] font-medium text-[var(--on-surface)]">
                إخفاء اسم الشبكة (Hidden SSID)
              </div>
              <div className="text-[12px] text-[var(--on-surface-variant)]">
                لن تظهر الشبكة تلقائيًا في قائمة البحث
              </div>
            </div>
            <SwitchToggle
              checked={hiddenSsid}
              onChange={setHiddenSsid}
              ariaLabel="إخفاء اسم شبكة 2.4 GHz"
            />
          </div>
        </div>

        <hr className="my-3.5 border-[var(--outline-variant)]" />

        <div className="text-[13.5px] font-semibold text-[var(--on-surface)] mb-2">
          قناة البث (يفضل 1 أو 6 أو 11)
        </div>
        <div className="flex gap-2 overflow-x-auto no-scrollbar pb-1">
          {CHANNEL_24G_OPTIONS.map((ch) => {
            const selected =
              selectedChannel.toLowerCase() === ch.toLowerCase();
            const isBest = RECOMMENDED_24G_CHANNELS.has(ch);
            return (
              <button
                key={ch}
                type="button"
                onClick={() => setSelectedChannel(ch)}
                className={`px-3.5 py-2 rounded-[12px] text-[12.5px] font-semibold border whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                    : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                }`}
              >
                {ch === 'Auto' ? 'تلقائي' : isBest ? `Ch ${ch} ★` : `Ch ${ch}`}
              </button>
            );
          })}
        </div>

        <div className="mt-3.5 flex items-center gap-1.5 text-[13.5px] font-semibold text-[var(--on-surface)] mb-2">
          <Signal className="w-[18px] h-[18px] text-[var(--primary)]" />
          <span>قوة البث (Tx Power)</span>
        </div>
        <div className="flex flex-wrap gap-2">
          {POWER_OPTIONS.map((power) => {
            const selected = selectedPower === power;
            return (
              <button
                key={power}
                type="button"
                onClick={() => setSelectedPower(power)}
                className={`px-3.5 py-1.5 rounded-[12px] font-mono-tabular text-[12.5px] font-semibold border transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                    : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                }`}
              >
                {power}%
              </button>
            );
          })}
        </div>

        <div className="grid grid-cols-2 gap-2 mt-3.5">
          <button
            type="button"
            disabled={!ssid.trim()}
            onClick={async () => {
              const escapedSsid = ZteH188aParser.escapeWifiQrField(ssid.trim());
              const payload = newPassword
                ? `WIFI:T:WPA;S:${escapedSsid};P:${ZteH188aParser.escapeWifiQrField(
                    newPassword,
                  )};H:${hiddenSsid};;`
                : `SSID: ${ssid.trim()}`;
              await NetworkDiagnostics.copyToClipboard(payload);
              onCopiedMessage(
                newPassword
                  ? 'تم نسخ بيانات الواي فاي بصيغة QR'
                  : 'تم نسخ اسم الشبكة',
              );
            }}
            className="h-11 rounded-full border border-[var(--outline)] text-[13px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-1.5 hover:bg-[var(--surface-container-high)] cursor-pointer disabled:opacity-40"
          >
            <Copy className="w-4 h-4" />
            <span>{newPassword ? 'نسخ (QR)' : 'نسخ الاسم'}</span>
          </button>
          <button
            type="button"
            disabled={!ssid.trim()}
            onClick={async () => {
              const shareText = newPassword
                ? `الشبكة: ${ssid.trim()}\nكلمة السر: ${newPassword}`
                : `الشبكة: ${ssid.trim()}`;
              if (navigator.share) {
                try {
                  await navigator.share({
                    title: 'بيانات الواي فاي',
                    text: shareText,
                  });
                  return;
                } catch {
                  // Fall back to clipboard
                }
              }
              await NetworkDiagnostics.copyToClipboard(shareText);
              onCopiedMessage('تم نسخ بيانات الواي فاي للمشاركة.');
            }}
            className="h-11 rounded-full border border-[var(--outline)] text-[13px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-1.5 hover:bg-[var(--surface-container-high)] cursor-pointer disabled:opacity-40"
          >
            <Share2 className="w-4 h-4" />
            <span>مشاركة</span>
          </button>
        </div>
      </ElevatedSectionCard>

      {/* 5 GHz Card */}
      {show5gSection && (
        <ElevatedSectionCard
          title="شبكة 5 GHz (السرعة العالية)"
          icon={Radio}
          trailing={
            <SwitchToggle
              checked={enabled5g}
              onChange={setEnabled5g}
              ariaLabel="تفعيل شبكة 5 GHz"
            />
          }
        >
          <p className="text-[12px] text-[var(--on-surface-variant)]">
            مناسبة للألعاب والبث القريب • القناة:{' '}
            {selectedChannel5g.toLowerCase() === 'auto'
              ? 'تلقائي'
              : `Ch ${selectedChannel5g}`}
          </p>

          {enabled5g && (
            <div className="mt-3 space-y-3">
              <LtrTextField
                value={ssid5g}
                onChange={setSsid5g}
                label="اسم شبكة 5 GHz"
                isError={!ssid5gValid}
                supportingText={
                  !ssid5gValid
                    ? `يجب أن يكون بين 1 و32 بايت UTF-8 (الحالي: ${ssid5gBytes})`
                    : `${ssid5gBytes} / 32 بايت`
                }
              />
              <LtrTextField
                value={password5g}
                onChange={setPassword5g}
                label="كلمة سر 5 GHz (اختياري)"
                type={showPassword5g ? 'text' : 'password'}
                isError={!pass5gValid}
                supportingText={
                  !pass5gValid
                    ? `يجب أن تكون بين 8 و63 حرفًا (الحالي: ${password5g.length})`
                    : null
                }
                trailing={
                  <button
                    type="button"
                    aria-label={
                      showPassword5g ? 'إخفاء كلمة السر' : 'إظهار كلمة السر'
                    }
                    onClick={() => setShowPassword5g((v) => !v)}
                    className="w-9 h-9 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
                  >
                    {showPassword5g ? (
                      <EyeOff className="w-4 h-4" />
                    ) : (
                      <Eye className="w-4 h-4" />
                    )}
                  </button>
                }
              />
              <div className="flex items-center justify-between gap-3">
                <span className="text-[13.5px] font-medium text-[var(--on-surface)]">
                  إخفاء شبكة 5 GHz (Hidden SSID)
                </span>
                <SwitchToggle
                  checked={hidden5g}
                  onChange={setHidden5g}
                  ariaLabel="إخفاء شبكة 5 GHz"
                />
              </div>
              <div>
                <div className="text-[13.5px] font-semibold text-[var(--on-surface)] mb-2">
                  قناة 5 GHz
                </div>
                <div className="flex gap-2 overflow-x-auto no-scrollbar pb-1">
                  {CHANNEL_5G_OPTIONS.map((ch) => {
                    const selected =
                      selectedChannel5g.toLowerCase() === ch.toLowerCase();
                    return (
                      <button
                        key={ch}
                        type="button"
                        onClick={() => setSelectedChannel5g(ch)}
                        className={`px-3.5 py-2 rounded-[12px] text-[12.5px] font-semibold border whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                          selected
                            ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                            : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                        }`}
                      >
                        {ch === 'Auto' ? 'تلقائي' : `Ch ${ch}`}
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>
          )}
        </ElevatedSectionCard>
      )}

      {/* Limits Card */}
      <ElevatedSectionCard title="حد الأجهزة والسرعة" icon={Gauge}>
        <div className="flex items-center justify-between gap-2 mb-3">
          <div className="flex items-center gap-1.5 text-[13.5px] text-[var(--on-surface)]">
            <Smartphone className="w-[18px] h-[18px] text-[var(--on-surface-variant)]" />
            <span>الحد الأقصى للأجهزة المتصلة</span>
          </div>
          <StatusPill
            text={`${maxDevices} جهاز`}
            backgroundColor="var(--primary-container)"
            color="var(--on-primary-container)"
          />
        </div>
        <input
          type="range"
          min={1}
          max={64}
          step={1}
          value={maxDevices}
          onChange={(e) => setMaxDevices(Number(e.target.value))}
          className="w-full oneui-slider"
          aria-label="الحد الأقصى للأجهزة المتصلة"
        />

        <hr className="my-3.5 border-[var(--outline-variant)]" />

        <div className="text-[13.5px] font-semibold text-[var(--on-surface)] mb-2">
          تحديد سرعة الواي فاي
        </div>
        <div className="flex flex-wrap gap-2">
          {SPEED_OPTIONS.map((limit) => {
            const selected = selectedSpeedLimit === limit;
            return (
              <button
                key={limit === null ? 'unlimited' : limit}
                type="button"
                onClick={() => setSelectedSpeedLimit(limit)}
                className={`px-3.5 py-1.5 rounded-[12px] text-[12.5px] font-semibold border transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                    : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                }`}
              >
                {limit === null ? 'بدون حد' : `${limit} Mbps`}
              </button>
            );
          })}
        </div>
      </ElevatedSectionCard>

      {/* Save Action */}
      <button
        type="button"
        disabled={!canSave}
        onClick={() =>
          onSaveWifi({
            ssid,
            password: newPassword || null,
            maxDevices,
            speedLimitMbps: selectedSpeedLimit,
            enabled: wifiEnabled,
            signalPercent: selectedPower,
            channel: selectedChannel,
            hidden: hiddenSsid,
            ssid5g: ssid5g.trim() || null,
            password5g: password5g || null,
            enabled5g,
            channel5g: selectedChannel5g,
            hidden5g,
          })
        }
        className="w-full h-[52px] rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[14px] font-bold flex items-center justify-center gap-2 hover:opacity-92 transition-opacity disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
      >
        <Save className="w-[18px] h-[18px]" />
        <span>حفظ إعدادات الواي فاي</span>
      </button>
    </div>
  );
}
