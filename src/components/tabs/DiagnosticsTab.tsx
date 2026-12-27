import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Activity,
  Gauge,
  Globe,
  Search,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import {
  DNS_PRESETS,
  NetworkValidators,
  NextDnsConfig,
  RouterSnapshot,
} from '../../data/routerModels';
import {
  DnsLookupResult,
  NetworkDiagnostics,
  PingTargetResult,
  PortScanResult,
  SpeedTestResult,
} from '../../data/networkDiagnostics';
import {
  ElevatedSectionCard,
  LtrTextField,
  StatusPill,
} from '../RouterComponents';
import {
  ContinuousPingCard,
  SecurityAuditCard,
  TracerouteCard,
} from './AdvancedDiagnosticsCards';
import { NextDnsCard } from './NextDnsCard';

interface DiagnosticsTabProps {
  gatewayIp: string;
  snapshot: RouterSnapshot | null;
  hasTrustedDevices: boolean;
  isBusy: boolean;
  pingResults: PingTargetResult[];
  isPinging: boolean;
  nextDnsConfig: NextDnsConfig;
  hasNextDnsToken: boolean;
  isLinkingNextDns: boolean;
  onRunPing: () => void;
  onApplyDns: (primary: string, secondary: string) => void;
  onSaveNextDnsConfig: (next: NextDnsConfig) => void;
  onSaveNextDnsToken: (token: string) => void;
  onClearNextDnsToken: () => void;
  onLinkNextDnsNow: (profileId: string, tokenOverride?: string) => void;
  onMessage: (msg: string) => void;
}

const DNS_RECORD_TYPES = ['A', 'AAAA', 'MX', 'NS', 'TXT', 'CNAME'];

export function DiagnosticsTab({
  gatewayIp,
  snapshot,
  hasTrustedDevices,
  isBusy,
  pingResults,
  isPinging,
  nextDnsConfig,
  hasNextDnsToken,
  isLinkingNextDns,
  onRunPing,
  onApplyDns,
  onSaveNextDnsConfig,
  onSaveNextDnsToken,
  onClearNextDnsToken,
  onLinkNextDnsNow,
  onMessage,
}: DiagnosticsTabProps) {
  // DNS Config
  const [primaryDns, setPrimaryDns] = useState(
    snapshot?.primaryDns && snapshot.primaryDns !== '—'
      ? snapshot.primaryDns
      : '',
  );
  const [secondaryDns, setSecondaryDns] = useState(
    snapshot?.secondaryDns && snapshot.secondaryDns !== '—'
      ? snapshot.secondaryDns
      : '',
  );

  useEffect(() => {
    if (snapshot?.primaryDns && snapshot.primaryDns !== '—') {
      setPrimaryDns(snapshot.primaryDns);
    }
    if (snapshot?.secondaryDns && snapshot.secondaryDns !== '—') {
      setSecondaryDns(snapshot.secondaryDns);
    }
  }, [snapshot?.primaryDns, snapshot?.secondaryDns]);

  const primaryValid =
    !primaryDns.trim() || NetworkValidators.isValidIpv4(primaryDns);
  const secondaryValid =
    !secondaryDns.trim() || NetworkValidators.isValidIpv4(secondaryDns);

  const fastestDnsResult = useMemo(() => {
    const reachable = pingResults.filter(
      (r) => r.dnsPreset !== null && r.reachable && r.latencyMs !== null,
    );
    if (reachable.length === 0) return null;
    return reachable.reduce((best, cur) =>
      (cur.latencyMs ?? Infinity) < (best.latencyMs ?? Infinity) ? cur : best,
    );
  }, [pingResults]);

  // Speed Test (Real Cloudflare download & ping/jitter)
  const [isSpeedTesting, setIsSpeedTesting] = useState(false);
  const [speedPhase, setSpeedPhase] = useState('');
  const [speedProgress, setSpeedProgress] = useState(0);
  const [liveMbps, setLiveMbps] = useState(0);
  const [speedResult, setSpeedResult] = useState<SpeedTestResult | null>(null);
  const [speedError, setSpeedError] = useState<string | null>(null);
  const speedAbortRef = useRef<AbortController | null>(null);

  const handleSpeedTest = async () => {
    if (isSpeedTesting) {
      speedAbortRef.current?.abort();
      setIsSpeedTesting(false);
      return;
    }
    const controller = new AbortController();
    speedAbortRef.current = controller;
    setIsSpeedTesting(true);
    setSpeedError(null);
    setSpeedProgress(5);
    setLiveMbps(0);
    try {
      const res = await NetworkDiagnostics.runSpeedTest(
        (phase, pct, mbps) => {
          setSpeedPhase(phase);
          setSpeedProgress(pct);
          if (mbps > 0) setLiveMbps(mbps);
        },
        controller.signal,
      );
      setSpeedResult(res);
      onMessage(`سرعة التنزيل الفعلية: ${res.downloadMbps} Mbps`);
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') return;
      setSpeedError(
        err instanceof Error
          ? err.message
          : 'تعذر الوصول لخادم اختبار السرعة.',
      );
    } finally {
      setIsSpeedTesting(false);
    }
  };

  // DNS Lookup Tool
  const [lookupDomain, setLookupDomain] = useState('cloudflare.com');
  const [lookupType, setLookupType] = useState('A');
  const [isLookingUp, setIsLookingUp] = useState(false);
  const [lookupResult, setLookupResult] = useState<DnsLookupResult | null>(
    null,
  );
  const [lookupError, setLookupError] = useState<string | null>(null);

  const handleDnsLookup = async () => {
    if (!lookupDomain.trim() || isLookingUp) return;
    setIsLookingUp(true);
    setLookupError(null);
    setLookupResult(null);
    try {
      const res = await NetworkDiagnostics.dnsLookup(
        lookupDomain.trim(),
        lookupType,
      );
      setLookupResult(res);
    } catch (err) {
      setLookupError(
        err instanceof Error ? err.message : 'تعذر تنفيذ استعلام DNS.',
      );
    } finally {
      setIsLookingUp(false);
    }
  };

  // Security Port Scanner
  const [scanTargetIp, setScanTargetIp] = useState(gatewayIp);
  const [isScanning, setIsScanning] = useState(false);
  const [scanResult, setScanResult] = useState<PortScanResult | null>(null);
  const [scanError, setScanError] = useState<string | null>(null);

  useEffect(() => {
    setScanTargetIp(gatewayIp);
  }, [gatewayIp]);

  const handlePortScan = async () => {
    if (isScanning) return;
    setIsScanning(true);
    setScanError(null);
    setScanResult(null);
    try {
      const res = await NetworkDiagnostics.scanPorts(
        gatewayIp,
        scanTargetIp.trim() || gatewayIp,
      );
      setScanResult(res);
    } catch (err) {
      setScanError(
        err instanceof Error ? err.message : 'تعذر تنفيذ فحص المنافذ.',
      );
    } finally {
      setIsScanning(false);
    }
  };

  return (
    <div className="space-y-3.5 pb-6">
      {/* 0. Router Security Audit Score */}
      <SecurityAuditCard
        snapshot={snapshot}
        lastPortScan={scanResult}
        hasTrustedDevices={hasTrustedDevices}
      />

      {/* 1. Real Internet Speed Test */}
      <ElevatedSectionCard title="اختبار سرعة الإنترنت الفعلي" icon={Gauge}>
        <p className="text-[12px] text-[var(--on-surface-variant)] mb-3">
          يقيس سرعة التنزيل الفعلية والـ Ping والـ Jitter عبر خوادم Cloudflare
          العالمية.
        </p>

        <div className="rounded-[18px] bg-[var(--surface-container-high)] p-4 flex flex-col items-center text-center">
          <div
            dir="ltr"
            className="font-mono-tabular text-[36px] font-bold leading-none text-[var(--primary)]"
          >
            {isSpeedTesting
              ? liveMbps > 0
                ? liveMbps.toFixed(1)
                : '...'
              : speedResult
                ? speedResult.downloadMbps.toFixed(1)
                : '—'}
          </div>
          <div className="font-mono-tabular text-[12px] text-[var(--on-surface-variant)] mt-1">
            Mbps التنزيل
          </div>

          {(isSpeedTesting || speedResult) && (
            <div className="grid grid-cols-2 gap-3 w-full mt-3.5 pt-3 border-t border-[var(--outline-variant)]">
              <div>
                <div className="text-[11px] text-[var(--on-surface-variant)]">
                  Ping
                </div>
                <div
                  dir="ltr"
                  className="font-mono-tabular text-[15px] font-bold text-[var(--on-surface)]"
                >
                  {speedResult ? `${speedResult.pingMs} ms` : '—'}
                </div>
              </div>
              <div>
                <div className="text-[11px] text-[var(--on-surface-variant)]">
                  Jitter
                </div>
                <div
                  dir="ltr"
                  className="font-mono-tabular text-[15px] font-bold text-[var(--on-surface)]"
                >
                  {speedResult ? `${speedResult.jitterMs} ms` : '—'}
                </div>
              </div>
            </div>
          )}

          {isSpeedTesting && (
            <div className="w-full mt-3">
              <div className="w-full h-2 rounded-full bg-[var(--surface-container-highest)] overflow-hidden">
                <div
                  className="h-full bg-[var(--primary)] rounded-full transition-all duration-300"
                  style={{ width: `${speedProgress}%` }}
                />
              </div>
              <div className="text-[11.5px] text-[var(--on-surface-variant)] mt-1">
                {speedPhase}
              </div>
            </div>
          )}
        </div>

        {speedError && (
          <div className="mt-2.5 text-[12px] text-[var(--error)]">
            {speedError}
          </div>
        )}

        <button
          type="button"
          onClick={handleSpeedTest}
          className="mt-3 w-full h-12 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[14px] font-bold hover:opacity-92 transition-opacity cursor-pointer"
        >
          {isSpeedTesting ? 'إيقاف الاختبار' : 'بدء اختبار السرعة'}
        </button>
      </ElevatedSectionCard>

      {/* 2. Real TCP Ping & Fastest DNS Benchmark */}
      <ElevatedSectionCard
        title="فحص الاستجابة وأسرع DNS (TCP)"
        icon={Activity}
      >
        <p className="text-[12px] text-[var(--on-surface-variant)]">
          قياس زمن الوصول الحقيقي عبر TCP للراوتر وخوادم DNS العالمية لاختيار
          الأسرع لألعابك وتصفحك.
        </p>

        {pingResults.length > 0 && (
          <div className="mt-3 space-y-2.5">
            {pingResults.map((res) => (
              <PingResultRow key={`${res.label}-${res.host}`} result={res} />
            ))}
          </div>
        )}

        {fastestDnsResult?.dnsPreset &&
          fastestDnsResult.latencyMs !== null && (
            <button
              type="button"
              disabled={isBusy || isPinging || !snapshot}
              onClick={() => {
                const best = fastestDnsResult.dnsPreset!;
                setPrimaryDns(best.primary);
                setSecondaryDns(best.secondary);
                onApplyDns(best.primary, best.secondary);
              }}
              className="mt-3 w-full h-12 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[13.5px] font-bold hover:opacity-92 disabled:opacity-40 cursor-pointer"
            >
              تطبيق الأسرع على الراوتر: {fastestDnsResult.dnsPreset.name} (
              {fastestDnsResult.latencyMs} ms)
            </button>
          )}

        <button
          type="button"
          disabled={isPinging}
          onClick={onRunPing}
          className="mt-2.5 w-full h-12 rounded-full border border-[var(--outline)] text-[13.5px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-2 hover:bg-[var(--surface-container-high)] cursor-pointer disabled:opacity-60"
        >
          {isPinging ? (
            <>
              <span className="w-4 h-4 rounded-full border-2 border-[var(--surface-container-highest)] border-t-[var(--primary)] animate-spin" />
              <span>جارٍ الفحص…</span>
            </>
          ) : (
            <>
              <Activity className="w-[18px] h-[18px]" />
              <span>بدء فحص الاستجابة</span>
            </>
          )}
        </button>
      </ElevatedSectionCard>

      {/* 2b. Continuous Ping & Packet Loss Monitor */}
      <ContinuousPingCard gatewayIp={gatewayIp} />

      {/* 2c. Real Traceroute */}
      <TracerouteCard />

      {/* 2d. Full NextDNS Router Integration */}
      <NextDnsCard
        config={nextDnsConfig}
        hasLinkToken={hasNextDnsToken}
        snapshot={snapshot}
        isBusy={isBusy}
        isLinking={isLinkingNextDns}
        onSaveConfig={onSaveNextDnsConfig}
        onSaveLinkToken={onSaveNextDnsToken}
        onClearLinkToken={onClearNextDnsToken}
        onApplyToRouter={(primary, secondary) => {
          setPrimaryDns(primary);
          setSecondaryDns(secondary);
          onApplyDns(primary, secondary);
        }}
        onLinkNow={onLinkNextDnsNow}
        onMessage={onMessage}
      />

      {/* 3. Router Chef DNS Presets & Family Filters */}
      <ElevatedSectionCard title="إعدادات DNS العائلية والألعاب" icon={Globe}>
        <p className="text-[12px] text-[var(--on-surface-variant)] mb-3">
          اختر مزود DNS لحجب المواقع الضارة أو تقليل الإعلانات أو تحسين الألعاب:
        </p>

        <div className="grid grid-cols-2 gap-2">
          {DNS_PRESETS.map((preset) => {
            const selected = primaryDns.trim() === preset.primary;
            return (
              <button
                key={preset.id}
                type="button"
                onClick={() => {
                  setPrimaryDns(preset.primary);
                  setSecondaryDns(preset.secondary);
                }}
                className={`rounded-[18px] p-3 text-right border transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] border-[var(--primary)] border-[1.5px]'
                    : 'bg-[var(--surface-container-high)] border-[var(--card-border)] hover:opacity-90'
                }`}
              >
                <div className="flex items-center justify-between gap-1.5">
                  <span
                    className={`text-[13px] font-bold truncate ${
                      selected
                        ? 'text-[var(--on-primary-container)]'
                        : 'text-[var(--on-surface)]'
                    }`}
                  >
                    {preset.name}
                  </span>
                  <StatusPill
                    text={preset.badge}
                    backgroundColor={
                      selected
                        ? 'color-mix(in srgb, var(--primary) 16%, transparent)'
                        : 'var(--surface-container)'
                    }
                    color={
                      selected
                        ? 'var(--primary)'
                        : 'var(--on-surface-variant)'
                    }
                  />
                </div>
                <div
                  dir="ltr"
                  className="font-mono-tabular text-[11px] mt-1 text-right"
                  style={{
                    color: selected
                      ? 'var(--primary)'
                      : 'var(--on-surface-variant)',
                  }}
                >
                  {preset.primary}
                </div>
                <div
                  className={`text-[11px] mt-1 leading-[15px] line-clamp-2 ${
                    selected
                      ? 'text-[var(--on-primary-container)]/85'
                      : 'text-[var(--on-surface-variant)]'
                  }`}
                >
                  {preset.description}
                </div>
              </button>
            );
          })}
        </div>

        <div className="mt-3 space-y-2.5">
          <LtrTextField
            value={primaryDns}
            onChange={setPrimaryDns}
            label="DNS الأساسي"
            inputMode="decimal"
            isError={!primaryValid}
            supportingText={!primaryValid ? 'صيغة IPv4 غير صالحة' : null}
          />
          <LtrTextField
            value={secondaryDns}
            onChange={setSecondaryDns}
            label="DNS الاحتياطي (اختياري)"
            inputMode="decimal"
            isError={!secondaryValid}
            supportingText={!secondaryValid ? 'صيغة IPv4 غير صالحة' : null}
          />
          <button
            type="button"
            disabled={
              isBusy ||
              !snapshot ||
              !primaryDns.trim() ||
              !primaryValid ||
              !secondaryValid
            }
            onClick={() => onApplyDns(primaryDns.trim(), secondaryDns.trim())}
            className="w-full h-12 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[14px] font-bold hover:opacity-92 transition-opacity disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
          >
            {snapshot
              ? 'تطبيق إعدادات DNS على الراوتر'
              : 'اتصل بالراوتر أولًا لتطبيق DNS'}
          </button>
        </div>
      </ElevatedSectionCard>

      {/* 4. Fing-style Security Port Scanner */}
      <ElevatedSectionCard
        title="فحص أمان ومنافذ الشبكة (Port Scan)"
        icon={ShieldAlert}
      >
        <p className="text-[12px] text-[var(--on-surface-variant)] mb-3">
          يفحص المنافذ الحساسة (مثل Telnet 23 وFTP 21 وTR-069 7547) على الراوتر
          أو أي جهاز ضمن نفس الشبكة المحلية.
        </p>

        <LtrTextField
          value={scanTargetIp}
          onChange={setScanTargetIp}
          label="عنوان الجهاز المراد فحصه (LAN IP)"
          inputMode="decimal"
          placeholder={gatewayIp}
        />

        {scanError && (
          <div className="mt-2 text-[12px] text-[var(--error)]">
            {scanError}
          </div>
        )}

        {scanResult && (
          <div className="mt-3 space-y-2">
            <div className="flex items-center justify-between text-[12px] mb-1">
              <span className="font-semibold text-[var(--on-surface)]">
                المنافذ المفتوحة: {scanResult.openCount} /{' '}
                {scanResult.ports.length}
              </span>
              <span dir="ltr" className="font-mono-tabular text-[var(--on-surface-variant)]">
                {scanResult.targetIp}
              </span>
            </div>
            {scanResult.openCount === 0 ? (
              <div className="rounded-[14px] bg-[var(--surface-container-high)] p-3 flex items-center gap-2 text-[12.5px] text-[var(--on-surface-variant)]">
                <ShieldCheck className="w-5 h-5 text-[var(--tertiary)] shrink-0" />
                <span>لم يتم العثور على منافذ مفتوحة (أو الجهاز غير قابل للوصول من الخادم الحالي).</span>
              </div>
            ) : (
              <div className="space-y-1.5">
                {scanResult.ports
                  .filter((p) => p.open)
                  .map((p) => {
                    const color =
                      p.risk === 'high'
                        ? 'var(--error)'
                        : p.risk === 'medium'
                          ? 'var(--warning)'
                          : 'var(--tertiary)';
                    return (
                      <div
                        key={p.port}
                        className="rounded-[14px] bg-[var(--surface-container-high)] px-3 py-2.5 flex items-start justify-between gap-2"
                      >
                        <div className="min-w-0">
                          <div className="text-[13px] font-bold text-[var(--on-surface)]">
                            منفذ <span className="font-mono-tabular">{p.port}</span> ({p.service})
                          </div>
                          <div className="text-[11.5px] text-[var(--on-surface-variant)] mt-0.5">
                            {p.note}
                          </div>
                        </div>
                        <StatusPill
                          text={
                            p.risk === 'high'
                              ? 'خطير'
                              : p.risk === 'medium'
                                ? 'متوسط'
                                : 'طبيعي'
                          }
                          backgroundColor={`color-mix(in srgb, ${color} 15%, transparent)`}
                          color={color}
                        />
                      </div>
                    );
                  })}
              </div>
            )}
          </div>
        )}

        <button
          type="button"
          disabled={isScanning}
          onClick={handlePortScan}
          className="mt-3 w-full h-12 rounded-full border border-[var(--outline)] text-[13.5px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-2 hover:bg-[var(--surface-container-high)] cursor-pointer disabled:opacity-50"
        >
          {isScanning ? (
            <>
              <span className="w-4 h-4 rounded-full border-2 border-[var(--surface-container-highest)] border-t-[var(--primary)] animate-spin" />
              <span>جارٍ فحص المنافذ…</span>
            </>
          ) : (
            <>
              <ShieldAlert className="w-[18px] h-[18px]" />
              <span>بدء فحص أمان المنافذ</span>
            </>
          )}
        </button>
      </ElevatedSectionCard>

      {/* 5. Fing-style DNS Lookup Tool */}
      <ElevatedSectionCard title="استعلام DNS (DNS Lookup)" icon={Search}>
        <p className="text-[12px] text-[var(--on-surface-variant)] mb-3">
          استعلم عن سجلات أي نطاق (A / AAAA / MX / NS / TXT / CNAME) وتأكد من
          سرعة استجابة الـ DNS.
        </p>

        <LtrTextField
          value={lookupDomain}
          onChange={setLookupDomain}
          label="اسم النطاق (Domain)"
          placeholder="google.com"
        />

        <div className="flex flex-wrap gap-1.5 mt-2.5">
          {DNS_RECORD_TYPES.map((type) => {
            const selected = lookupType === type;
            return (
              <button
                key={type}
                type="button"
                onClick={() => setLookupType(type)}
                className={`px-3 py-1.5 rounded-[10px] font-mono-tabular text-[12px] font-semibold border transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                    : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                }`}
              >
                {type}
              </button>
            );
          })}
        </div>

        {lookupError && (
          <div className="mt-2.5 text-[12px] text-[var(--error)]">
            {lookupError}
          </div>
        )}

        {lookupResult && (
          <div className="mt-3 rounded-[14px] bg-[var(--surface-container-high)] p-3">
            <div className="flex items-center justify-between text-[12px] mb-2">
              <span dir="ltr" className="font-mono-tabular font-bold text-[var(--on-surface)]">
                {lookupResult.domain} ({lookupResult.recordType})
              </span>
              <StatusPill
                text={`${lookupResult.latencyMs} ms`}
                backgroundColor="var(--tertiary-container)"
                color="var(--on-tertiary-container)"
                monospace
              />
            </div>
            <div className="space-y-1">
              {lookupResult.records.map((rec, i) => (
                <div
                  key={i}
                  dir="ltr"
                  className="font-mono-tabular text-[12px] text-[var(--on-surface-variant)] break-all bg-[var(--surface-container)] rounded-[8px] px-2.5 py-1.5"
                >
                  {rec}
                </div>
              ))}
            </div>
          </div>
        )}

        <button
          type="button"
          disabled={isLookingUp || !lookupDomain.trim()}
          onClick={handleDnsLookup}
          className="mt-3 w-full h-12 rounded-full border border-[var(--outline)] text-[13.5px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-2 hover:bg-[var(--surface-container-high)] cursor-pointer disabled:opacity-50"
        >
          {isLookingUp ? (
            <>
              <span className="w-4 h-4 rounded-full border-2 border-[var(--surface-container-highest)] border-t-[var(--primary)] animate-spin" />
              <span>جارٍ الاستعلام…</span>
            </>
          ) : (
            <>
              <Search className="w-[18px] h-[18px]" />
              <span>تنفيذ استعلام DNS</span>
            </>
          )}
        </button>
      </ElevatedSectionCard>
    </div>
  );
}

function PingResultRow({ result }: { result: PingTargetResult }) {
  const latency = result.latencyMs;
  const color =
    !result.reachable || latency === null
      ? 'var(--error)'
      : latency < 40
        ? 'var(--tertiary)'
        : latency < 120
          ? 'var(--warning)'
          : 'var(--error)';
  const pct =
    !result.reachable || latency === null
      ? 0
      : Math.min(100, Math.max(6, (latency / 200) * 100));

  return (
    <div className="space-y-1">
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-1.5 min-w-0">
          <span
            className="w-2 h-2 rounded-full shrink-0"
            style={{ backgroundColor: color }}
          />
          <span className="text-[13px] font-semibold text-[var(--on-surface)] truncate">
            {result.label}
          </span>
          <span
            dir="ltr"
            className="font-mono-tabular text-[11px] text-[var(--on-surface-variant)] truncate"
          >
            ({result.host})
          </span>
        </div>
        <StatusPill
          text={
            result.reachable && latency !== null ? `${latency} ms` : 'غير متاح'
          }
          backgroundColor={`color-mix(in srgb, ${color} 14%, transparent)`}
          color={color}
          monospace={result.reachable}
        />
      </div>
      <div className="w-full h-1.5 rounded-full bg-[var(--surface-container-highest)] overflow-hidden">
        <div
          className="h-full rounded-full transition-all duration-300"
          style={{ width: `${pct}%`, backgroundColor: color }}
        />
      </div>
    </div>
  );
}
