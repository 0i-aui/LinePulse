import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Activity,
  CheckCircle2,
  GitBranch,
  Play,
  ShieldCheck,
  Square,
  AlertTriangle,
  XCircle,
} from 'lucide-react';
import { DNS_PRESETS, RouterSnapshot } from '../../data/routerModels';
import {
  NetworkDiagnostics,
  PortScanResult,
  SecurityAuditCheck,
  TracerouteResult,
} from '../../data/networkDiagnostics';
import {
  ElevatedSectionCard,
  HealthScoreRing,
  LtrTextField,
  StatusPill,
} from '../RouterComponents';

interface PingSample {
  seq: number;
  latencyMs: number | null;
  reachable: boolean;
}

const MAX_SAMPLES = 30;

export function ContinuousPingCard({ gatewayIp }: { gatewayIp: string }) {
  const targets = useMemo(
    () => [
      { label: 'الراوتر المحلي', host: gatewayIp },
      { label: 'Cloudflare', host: '1.1.1.1' },
      { label: 'Google DNS', host: '8.8.8.8' },
      { label: 'Quad9', host: '9.9.9.9' },
      { label: 'NextDNS', host: '45.90.28.0' },
    ],
    [gatewayIp],
  );

  const [selectedHost, setSelectedHost] = useState('1.1.1.1');
  const [isRunning, setIsRunning] = useState(false);
  const [samples, setSamples] = useState<PingSample[]>([]);
  const [error, setError] = useState<string | null>(null);
  const timerRef = useRef<number | null>(null);
  const seqRef = useRef(0);
  const activeRef = useRef(false);

  const stop = () => {
    activeRef.current = false;
    setIsRunning(false);
    if (timerRef.current !== null) {
      window.clearTimeout(timerRef.current);
      timerRef.current = null;
    }
  };

  useEffect(() => () => stop(), []);

  const probeLoop = async (host: string) => {
    if (!activeRef.current) return;
    seqRef.current += 1;
    const seq = seqRef.current;
    try {
      const res = await NetworkDiagnostics.singlePing(host);
      if (!activeRef.current) return;
      setSamples((prev) =>
        [
          ...prev,
          { seq, latencyMs: res.latencyMs, reachable: res.reachable },
        ].slice(-MAX_SAMPLES),
      );
      setError(null);
    } catch (err) {
      if (!activeRef.current) return;
      setSamples((prev) =>
        [...prev, { seq, latencyMs: null, reachable: false }].slice(
          -MAX_SAMPLES,
        ),
      );
      setError(err instanceof Error ? err.message : 'تعذر إرسال النبضة.');
    }
    if (activeRef.current) {
      timerRef.current = window.setTimeout(() => {
        void probeLoop(host);
      }, 1200);
    }
  };

  const toggle = () => {
    if (isRunning) {
      stop();
      return;
    }
    seqRef.current = 0;
    setSamples([]);
    setError(null);
    activeRef.current = true;
    setIsRunning(true);
    void probeLoop(selectedHost);
  };

  const stats = useMemo(() => {
    const sent = samples.length;
    const ok = samples
      .filter((s) => s.reachable && s.latencyMs !== null)
      .map((s) => s.latencyMs as number);
    const lost = sent - ok.length;
    const lossPct = sent > 0 ? Math.round((lost / sent) * 100) : 0;
    const min = ok.length > 0 ? Math.min(...ok) : null;
    const max = ok.length > 0 ? Math.max(...ok) : null;
    const avg =
      ok.length > 0
        ? Math.round(ok.reduce((a, b) => a + b, 0) / ok.length)
        : null;
    let jitterSum = 0;
    for (let i = 1; i < ok.length; i++) {
      jitterSum += Math.abs(ok[i] - ok[i - 1]);
    }
    const jitter = ok.length > 1 ? Math.round(jitterSum / (ok.length - 1)) : 0;
    return { sent, lost, lossPct, min, avg, max, jitter };
  }, [samples]);

  // SVG chart coordinates
  const chartW = 320;
  const chartH = 74;
  const maxVal = Math.max(
    40,
    ...samples.map((s) => (s.latencyMs !== null ? s.latencyMs : 0)),
  );
  const pathPoints = samples
    .map((s, idx) => {
      const x =
        samples.length <= 1 ? chartW : (idx / (samples.length - 1)) * chartW;
      const y =
        s.reachable && s.latencyMs !== null
          ? chartH - 8 - (s.latencyMs / maxVal) * (chartH - 18)
          : chartH - 4;
      return `${idx === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`;
    })
    .join(' ');

  return (
    <ElevatedSectionCard
      title="Ping مستمر للألعاب وثبات الخط"
      icon={Activity}
    >
      <p className="text-[12px] text-[var(--on-surface-variant)] mb-2.5">
        يراقب زمن الاستجابة ونسبة فقدان الحزم (Packet Loss) والتذبذب (Jitter)
        بشكل لحظي.
      </p>

      <div className="flex flex-wrap gap-1.5 mb-3">
        {targets.map((t) => {
          const selected = selectedHost === t.host;
          return (
            <button
              key={t.host}
              type="button"
              disabled={isRunning}
              onClick={() => setSelectedHost(t.host)}
              className={`px-3 py-1.5 rounded-[10px] text-[12px] font-semibold border transition-colors cursor-pointer disabled:opacity-50 ${
                selected
                  ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                  : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
              }`}
            >
              {t.label}
            </button>
          );
        })}
      </div>

      {samples.length > 0 && (
        <div className="rounded-[16px] bg-[var(--surface-container-high)] p-3 space-y-2.5">
          <svg
            viewBox={`0 0 ${chartW} ${chartH}`}
            className="w-full h-[78px] overflow-visible"
            aria-label="رسم بياني لزمن الاستجابة"
          >
            {samples.length >= 2 && (
              <path
                d={pathPoints}
                fill="none"
                stroke="var(--primary)"
                strokeWidth="2.5"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            )}
            {samples.map((s, idx) => {
              const x =
                samples.length <= 1
                  ? chartW / 2
                  : (idx / (samples.length - 1)) * chartW;
              const y =
                s.reachable && s.latencyMs !== null
                  ? chartH - 8 - (s.latencyMs / maxVal) * (chartH - 18)
                  : chartH - 4;
              return (
                <circle
                  key={s.seq}
                  cx={x}
                  cy={y}
                  r={s.reachable ? 2.5 : 3.5}
                  fill={s.reachable ? 'var(--primary)' : 'var(--error)'}
                />
              );
            })}
          </svg>

          <div className="grid grid-cols-4 gap-2 text-center pt-2 border-t border-[var(--outline-variant)]/60">
            <div>
              <div className="text-[10.5px] text-[var(--on-surface-variant)]">
                أدنى / متوسط
              </div>
              <div
                dir="ltr"
                className="font-mono-tabular text-[12px] font-bold text-[var(--on-surface)]"
              >
                {stats.min !== null ? `${stats.min}/${stats.avg}` : '—'} ms
              </div>
            </div>
            <div>
              <div className="text-[10.5px] text-[var(--on-surface-variant)]">
                أعلى
              </div>
              <div
                dir="ltr"
                className="font-mono-tabular text-[12px] font-bold text-[var(--on-surface)]"
              >
                {stats.max !== null ? `${stats.max} ms` : '—'}
              </div>
            </div>
            <div>
              <div className="text-[10.5px] text-[var(--on-surface-variant)]">
                Jitter
              </div>
              <div
                dir="ltr"
                className="font-mono-tabular text-[12px] font-bold text-[var(--on-surface)]"
              >
                {stats.jitter} ms
              </div>
            </div>
            <div>
              <div className="text-[10.5px] text-[var(--on-surface-variant)]">
                فقدان
              </div>
              <div
                dir="ltr"
                className="font-mono-tabular text-[12px] font-bold"
                style={{
                  color:
                    stats.lossPct > 5
                      ? 'var(--error)'
                      : stats.lossPct > 0
                        ? 'var(--warning)'
                        : 'var(--tertiary)',
                }}
              >
                {stats.lossPct}%
              </div>
            </div>
          </div>
        </div>
      )}

      {error && (
        <div className="mt-2 text-[12px] text-[var(--error)]">{error}</div>
      )}

      <button
        type="button"
        onClick={toggle}
        className={`mt-3 w-full h-11 rounded-full text-[13.5px] font-bold flex items-center justify-center gap-2 cursor-pointer transition-opacity hover:opacity-92 ${
          isRunning
            ? 'bg-[var(--error)] text-[var(--on-error)]'
            : 'border border-[var(--outline)] text-[var(--on-surface)] hover:bg-[var(--surface-container-high)]'
        }`}
      >
        {isRunning ? (
          <>
            <Square className="w-4 h-4" />
            <span>إيقاف المراقبة ({stats.sent} نبضة)</span>
          </>
        ) : (
          <>
            <Play className="w-4 h-4" />
            <span>بدء مراقبة Ping المستمرة</span>
          </>
        )}
      </button>
    </ElevatedSectionCard>
  );
}

export function TracerouteCard() {
  const [target, setTarget] = useState('cloudflare.com');
  const [isRunning, setIsRunning] = useState(false);
  const [result, setResult] = useState<TracerouteResult | null>(null);
  const [error, setError] = useState<string | null>(null);

  const handleRun = async () => {
    if (!target.trim() || isRunning) return;
    setIsRunning(true);
    setError(null);
    setResult(null);
    try {
      const res = await NetworkDiagnostics.traceroute(target.trim());
      setResult(res);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'تعذر تتبع المسار.');
    } finally {
      setIsRunning(false);
    }
  };

  return (
    <ElevatedSectionCard title="تتبع المسار (Traceroute)" icon={GitBranch}>
      <p className="text-[12px] text-[var(--on-surface-variant)] mb-3">
        يعرض القفزات (Hops) بين شبكتك والوجهة لتحديد مكان البطء بدقة.
      </p>

      <LtrTextField
        value={target}
        onChange={setTarget}
        label="النطاق أو عنوان IPv4 العام"
        placeholder="cloudflare.com"
      />

      {error && (
        <div className="mt-2.5 rounded-[12px] bg-[var(--surface-container-high)] p-2.5 text-[12px] text-[var(--warning)] leading-[18px]">
          {error}
        </div>
      )}

      {result && (
        <div className="mt-3 rounded-[14px] bg-[var(--surface-container-high)] p-3 space-y-1.5">
          <div className="flex items-center justify-between text-[12px] pb-1.5 border-b border-[var(--outline-variant)]/60">
            <span className="font-bold text-[var(--on-surface)]">
              عدد القفزات: {result.hops.length}
            </span>
            <span dir="ltr" className="font-mono-tabular text-[var(--on-surface-variant)]">
              {result.resolvedIp}
            </span>
          </div>
          {result.hops.length === 0 ? (
            <div className="text-[12px] text-[var(--on-surface-variant)] py-1">
              لم تُرجع الأداة أي قفزات مستجيبة.
            </div>
          ) : (
            result.hops.map((hop) => (
              <div
                key={hop.hop}
                className="flex items-center justify-between gap-2 text-[12px]"
              >
                <div className="flex items-center gap-2 min-w-0">
                  <span className="w-6 text-center font-mono-tabular text-[11px] font-bold text-[var(--primary)]">
                    #{hop.hop}
                  </span>
                  <span
                    dir="ltr"
                    className="font-mono-tabular text-[var(--on-surface)] truncate"
                  >
                    {hop.timeout ? 'لا توجد استجابة (*)' : hop.host}
                  </span>
                </div>
                <span
                  dir="ltr"
                  className="font-mono-tabular text-[11.5px] shrink-0"
                  style={{
                    color: hop.timeout
                      ? 'var(--on-surface-variant)'
                      : 'var(--tertiary)',
                  }}
                >
                  {hop.latencyMs !== null ? `${hop.latencyMs} ms` : '—'}
                </span>
              </div>
            ))
          )}
        </div>
      )}

      <button
        type="button"
        disabled={isRunning || !target.trim()}
        onClick={handleRun}
        className="mt-3 w-full h-11 rounded-full border border-[var(--outline)] text-[13.5px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-2 hover:bg-[var(--surface-container-high)] cursor-pointer disabled:opacity-50"
      >
        {isRunning ? (
          <>
            <span className="w-4 h-4 rounded-full border-2 border-[var(--surface-container-highest)] border-t-[var(--primary)] animate-spin" />
            <span>جارٍ تتبع المسار…</span>
          </>
        ) : (
          <>
            <GitBranch className="w-4 h-4" />
            <span>بدء تتبع المسار</span>
          </>
        )}
      </button>
    </ElevatedSectionCard>
  );
}

export function SecurityAuditCard({
  snapshot,
  lastPortScan,
  hasTrustedDevices,
}: {
  snapshot: RouterSnapshot | null;
  lastPortScan: PortScanResult | null;
  hasTrustedDevices: boolean;
}) {
  const report = useMemo(() => {
    const checks: SecurityAuditCheck[] = [];
    let score = 100;

    // 1. Safe / Family / Security DNS check
    const familyOrSecurityIds = new Set([
      'cloudflare_family',
      'cleanbrowsing_family',
      'opendns_family',
      'adguard',
      'quad9',
      'nextdns',
    ]);
    const currentDns = snapshot?.primaryDns?.trim() ?? '';
    const dnsPreset = DNS_PRESETS.find((p) => p.primary === currentDns);
    const isNextDnsIp =
      currentDns.startsWith('45.90.28.') || currentDns.startsWith('45.90.30.');
    if (!snapshot) {
      checks.push({
        id: 'dns',
        label: 'تصفية وحماية DNS',
        detail: 'اتصل بالراوتر للتحقق من خادم DNS المستخدم حاليًا.',
        status: 'warn',
      });
      score -= 10;
    } else if (isNextDnsIp) {
      checks.push({
        id: 'dns',
        label: 'تصفية وحماية DNS',
        detail: `مفعّل عبر NextDNS (${currentDns}).`,
        status: 'pass',
      });
    } else if (dnsPreset && familyOrSecurityIds.has(dnsPreset.id)) {
      checks.push({
        id: 'dns',
        label: 'تصفية وحماية DNS',
        detail: `مفعّل عبر ${dnsPreset.name} (${dnsPreset.primary}).`,
        status: 'pass',
      });
    } else {
      score -= 10;
      checks.push({
        id: 'dns',
        label: 'تصفية وحماية DNS',
        detail: 'استخدم NextDNS أو Quad9 أو AdGuard أو CleanBrowsing لحماية إضافية.',
        status: 'warn',
      });
    }

    // 2. Risky open ports from real scan
    if (!lastPortScan) {
      checks.push({
        id: 'ports',
        label: 'فحص المنافذ الحساسة',
        detail: 'شغّل فحص أمان المنافذ بالأسفل للتحقق من إغلاق Telnet وFTP وTR-069.',
        status: 'warn',
      });
      score -= 10;
    } else {
      const highRiskOpen = lastPortScan.ports.filter(
        (p) => p.open && p.risk === 'high',
      );
      if (highRiskOpen.length > 0) {
        score -= 35;
        checks.push({
          id: 'ports',
          label: 'منافذ خطيرة مفتوحة',
          detail: `المنافذ التالية مفتوحة: ${highRiskOpen.map((p) => `${p.port} (${p.service})`).join('، ')}.`,
          status: 'fail',
        });
      } else {
        checks.push({
          id: 'ports',
          label: 'المنافذ الحساسة مغلقة',
          detail: 'لم يُرصد أي منفذ عالي الخطورة (21/23/7547) مفتوحًا.',
          status: 'pass',
        });
      }
    }

    // 3. Max connected devices limit check
    if (snapshot) {
      if (snapshot.wifi.maxDevices <= 16) {
        checks.push({
          id: 'limit',
          label: 'الحد الأقصى لأجهزة الواي فاي',
          detail: `مضبوط بشكل آمن على ${snapshot.wifi.maxDevices} جهاز.`,
          status: 'pass',
        });
      } else {
        score -= 8;
        checks.push({
          id: 'limit',
          label: 'الحد الأقصى لأجهزة الواي فاي',
          detail: `مفتوح حتى ${snapshot.wifi.maxDevices} جهاز — يفضّل تقليله لعدد أجهزتك الفعلي.`,
          status: 'warn',
        });
      }
    }

    // 4. Hidden SSID & Trusted devices hygiene
    if (hasTrustedDevices) {
      checks.push({
        id: 'trusted',
        label: 'مراقبة الأجهزة الموثوقة',
        detail: 'لديك أجهزة موثوقة محددة لتفعيل كشف الدخلاء بفعالية.',
        status: 'pass',
      });
    } else {
      score -= 7;
      checks.push({
        id: 'trusted',
        label: 'مراقبة الأجهزة الموثوقة',
        detail: 'ميّز أجهزتك كـ "موثوق" في تبويب الأجهزة لرصد أي دخيل فورًا.',
        status: 'warn',
      });
    }

    // 5. MAC Allowlist (Whitelist) check
    if (snapshot?.macFilter?.mode === 'whitelist') {
      checks.push({
        id: 'mac_filter',
        label: 'تقييد الأجهزة بالـ MAC فقط',
        detail: `مفعّل (وضع القائمة البيضاء) — ${snapshot.macFilter.entries.length} جهاز مسموح له فقط.`,
        status: 'pass',
      });
    } else if (snapshot) {
      checks.push({
        id: 'mac_filter',
        label: 'تقييد الأجهزة بالـ MAC فقط',
        detail:
          'يمكنك تفعيل وضع المسموح فقط (Whitelist) في تبويب الأجهزة لمنع أي جهاز غريب نهائيًا.',
        status: 'warn',
      });
      score -= 5;
    }

    // 6. Session security hygiene
    checks.push({
      id: 'session',
      label: 'حماية بيانات دخول الراوتر',
      detail: 'كلمة السر والجلسة محفوظة في الذاكرة فقط ولا تُكتب على القرص.',
      status: 'pass',
    });

    const clamped = Math.max(0, Math.min(100, score));
    const grade =
      clamped >= 85
        ? 'ممتاز'
        : clamped >= 70
          ? 'جيد'
          : clamped >= 50
            ? 'متوسط'
            : 'يحتاج تأمين';
    return { score: clamped, grade, checks };
  }, [snapshot, lastPortScan, hasTrustedDevices]);

  const ringColor =
    report.score >= 85
      ? 'var(--tertiary)'
      : report.score >= 65
        ? 'var(--warning)'
        : 'var(--error)';

  return (
    <ElevatedSectionCard
      title="تقييم أمان الشبكة (Security Audit)"
      icon={ShieldCheck}
      trailing={
        <StatusPill
          text={report.grade}
          backgroundColor={`color-mix(in srgb, ${ringColor} 15%, transparent)`}
          color={ringColor}
        />
      }
    >
      <div className="flex items-center gap-4 mb-3">
        <HealthScoreRing
          score={report.score}
          label={report.grade}
          ringColor={ringColor}
        />
        <p className="text-[12px] text-[var(--on-surface-variant)] leading-[19px] flex-1">
          ملخص فوري لحالة أمان الراوتر والشبكة بناءً على إعداداتك الفعلية
          ونتائج فحص المنافذ.
        </p>
      </div>

      <div className="space-y-2">
        {report.checks.map((chk) => {
          const Icon =
            chk.status === 'pass'
              ? CheckCircle2
              : chk.status === 'fail'
                ? XCircle
                : AlertTriangle;
          const color =
            chk.status === 'pass'
              ? 'var(--tertiary)'
              : chk.status === 'fail'
                ? 'var(--error)'
                : 'var(--warning)';
          return (
            <div
              key={chk.id}
              className="rounded-[14px] bg-[var(--surface-container-high)] px-3 py-2 flex items-start gap-2.5"
            >
              <Icon className="w-4 h-4 mt-0.5 shrink-0" style={{ color }} />
              <div className="min-w-0">
                <div className="text-[12.5px] font-bold text-[var(--on-surface)]">
                  {chk.label}
                </div>
                <div className="text-[11.5px] text-[var(--on-surface-variant)] mt-0.5 leading-[16px]">
                  {chk.detail}
                </div>
              </div>
            </div>
          );
        })}
      </div>
    </ElevatedSectionCard>
  );
}
