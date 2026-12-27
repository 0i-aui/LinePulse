import { DNS_PRESETS, DnsPreset, NextDnsTestResult } from './routerModels';

export interface PingTargetResult {
  label: string;
  host: string;
  latencyMs: number | null;
  reachable: boolean;
  dnsPreset: DnsPreset | null;
}

export interface DnsLookupResult {
  domain: string;
  recordType: string;
  latencyMs: number;
  records: string[];
}

export interface PortScanEntry {
  port: number;
  service: string;
  risk: 'high' | 'medium' | 'low';
  note: string;
  open: boolean;
  latencyMs: number | null;
}

export interface PortScanResult {
  targetIp: string;
  scannedAtMs: number;
  openCount: number;
  ports: PortScanEntry[];
}

export interface PublicIpInfo {
  ip: string;
  isp: string;
  city: string;
  country: string;
  asn: string;
}

export interface SpeedTestResult {
  downloadMbps: number;
  pingMs: number;
  jitterMs: number;
  bytesTested: number;
  completedAtMs: number;
}

export interface SinglePingResult {
  target: string;
  latencyMs: number | null;
  reachable: boolean;
  timestampMs: number;
}

export interface TracerouteHop {
  hop: number;
  host: string;
  latencyMs: number | null;
  timeout: boolean;
}

export interface TracerouteResult {
  target: string;
  resolvedIp: string;
  completedAtMs: number;
  hops: TracerouteHop[];
}

export interface SecurityAuditCheck {
  id: string;
  label: string;
  detail: string;
  status: 'pass' | 'warn' | 'fail';
}

export interface SecurityAuditReport {
  score: number;
  grade: string;
  checks: SecurityAuditCheck[];
}

export const NetworkDiagnostics = {
  async copyToClipboard(text: string): Promise<boolean> {
    try {
      if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(text);
        return true;
      }
    } catch {
      // Fallback below
    }
    try {
      const textarea = document.createElement('textarea');
      textarea.value = text;
      textarea.style.position = 'fixed';
      textarea.style.opacity = '0';
      document.body.appendChild(textarea);
      textarea.select();
      const ok = document.execCommand('copy');
      document.body.removeChild(textarea);
      return ok;
    } catch {
      return false;
    }
  },

  async measureLatencies(gatewayIp: string): Promise<PingTargetResult[]> {
    const resp = await fetch('/api/diagnostics/ping', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ gatewayIp }),
    });
    if (!resp.ok) {
      throw new Error('تعذر تشغيل فحص الاستجابة.');
    }
    const data = (await resp.json()) as {
      results: Array<{
        label: string;
        host: string;
        latencyMs: number | null;
        reachable: boolean;
        presetId: string | null;
      }>;
    };
    const presetById = new Map(DNS_PRESETS.map((p) => [p.id, p]));
    return data.results.map((r) => ({
      label: r.label,
      host: r.host,
      latencyMs: r.latencyMs,
      reachable: r.reachable,
      dnsPreset: r.presetId ? (presetById.get(r.presetId) ?? null) : null,
    }));
  },

  async dnsLookup(
    domain: string,
    recordType: string,
  ): Promise<DnsLookupResult> {
    const resp = await fetch('/api/diagnostics/dns-lookup', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ domain, recordType }),
    });
    const data = (await resp.json()) as DnsLookupResult & { error?: string };
    if (!resp.ok) {
      throw new Error(data.error || 'تعذر تنفيذ استعلام DNS.');
    }
    return data;
  },

  async scanPorts(
    gatewayIp: string,
    targetIp?: string,
  ): Promise<PortScanResult> {
    const resp = await fetch('/api/diagnostics/port-scan', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ gatewayIp, targetIp: targetIp || gatewayIp }),
    });
    const data = (await resp.json()) as PortScanResult & { error?: string };
    if (!resp.ok) {
      throw new Error(data.error || 'تعذر تنفيذ فحص المنافذ.');
    }
    return data;
  },

  async fetchPublicIp(): Promise<PublicIpInfo> {
    const resp = await fetch('/api/diagnostics/public-ip');
    const data = (await resp.json()) as PublicIpInfo & { error?: string };
    if (!resp.ok) {
      throw new Error(data.error || 'تعذر جلب معلومات الاتصال الخارجي.');
    }
    return data;
  },

  async singlePing(target: string): Promise<SinglePingResult> {
    const resp = await fetch('/api/diagnostics/single-ping', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ target }),
    });
    const data = (await resp.json()) as SinglePingResult & { error?: string };
    if (!resp.ok) {
      throw new Error(data.error || 'تعذر إرسال نبضة الفحص.');
    }
    return data;
  },

  async traceroute(target: string): Promise<TracerouteResult> {
    const resp = await fetch('/api/diagnostics/traceroute', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ target }),
    });
    const data = (await resp.json()) as TracerouteResult & { error?: string };
    if (!resp.ok) {
      throw new Error(data.error || 'تعذر تتبع المسار.');
    }
    return data;
  },

  buildWhatsAppShareUrl(reportText: string): string {
    return `https://wa.me/?text=${encodeURIComponent(reportText)}`;
  },

  async linkNextDnsIp(
    profileId: string,
    token: string,
  ): Promise<{ ok: true; linkedIp: string; updatedAtMs: number }> {
    const resp = await fetch('/api/nextdns/link-ip', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ profileId, token }),
    });
    const data = (await resp.json()) as {
      ok?: boolean;
      linkedIp?: string;
      updatedAtMs?: number;
      error?: string;
    };
    if (!resp.ok || !data.ok) {
      throw new Error(data.error || 'تعذر تحديث Linked IP في NextDNS.');
    }
    return {
      ok: true,
      linkedIp: data.linkedIp || 'تم التحديث',
      updatedAtMs: data.updatedAtMs || Date.now(),
    };
  },

  async testNextDnsClient(): Promise<NextDnsTestResult> {
    const resp = await fetch('https://test.nextdns.io/', {
      cache: 'no-store',
      headers: { Accept: 'application/json' },
    });
    if (!resp.ok) {
      throw new Error('تعذر الوصول إلى خادم فحص NextDNS.');
    }
    const raw = (await resp.json()) as Record<string, unknown>;
    return {
      status: typeof raw.status === 'string' ? raw.status.slice(0, 32) : 'unconfigured',
      protocol: typeof raw.protocol === 'string' ? raw.protocol.slice(0, 32) : undefined,
      profile: typeof raw.profile === 'string' ? raw.profile.slice(0, 32) : undefined,
      server: typeof raw.server === 'string' ? raw.server.slice(0, 64) : undefined,
      client: typeof raw.client === 'string' ? raw.client.slice(0, 64) : undefined,
      srcIP: typeof raw.srcIP === 'string' ? raw.srcIP.slice(0, 64) : undefined,
      destIP: typeof raw.destIP === 'string' ? raw.destIP.slice(0, 64) : undefined,
    };
  },

  async runSpeedTest(
    onProgress: (phase: string, pct: number, currentMbps: number) => void,
    signal?: AbortSignal,
  ): Promise<SpeedTestResult> {
    // 1. Ping & Jitter probes (4 small requests)
    onProgress('قياس Ping وJitter…', 10, 0);
    const pingSamples: number[] = [];
    for (let i = 0; i < 4; i++) {
      const t0 = performance.now();
      await fetch(`https://speed.cloudflare.com/__down?bytes=1000&r=${Date.now()}-${i}`, {
        cache: 'no-store',
        signal,
      });
      pingSamples.push(Math.max(1, performance.now() - t0));
      onProgress('قياس Ping وJitter…', 10 + (i + 1) * 5, 0);
    }

    const pingMs = Math.round(Math.min(...pingSamples));
    let jitterSum = 0;
    for (let i = 1; i < pingSamples.length; i++) {
      jitterSum += Math.abs(pingSamples[i] - pingSamples[i - 1]);
    }
    const jitterMs = Math.round(
      pingSamples.length > 1 ? jitterSum / (pingSamples.length - 1) : 0,
    );

    // 2. Download throughput (two sequential chunks: 2 MB then 6 MB)
    const stages = [2_000_000, 6_000_000];
    let totalBytes = 0;
    let totalSeconds = 0;
    let lastMbps = 0;

    for (let s = 0; s < stages.length; s++) {
      const size = stages[s];
      onProgress('قياس سرعة التنزيل…', 35 + s * 30, lastMbps);
      const start = performance.now();
      const resp = await fetch(
        `https://speed.cloudflare.com/__down?bytes=${size}&r=${Date.now()}-${s}`,
        { cache: 'no-store', signal },
      );
      if (!resp.ok) {
        throw new Error('تعذر الوصول لخادم اختبار السرعة.');
      }
      const buf = await resp.arrayBuffer();
      const elapsedSec = Math.max(0.05, (performance.now() - start) / 1000);
      totalBytes += buf.byteLength;
      totalSeconds += elapsedSec;
      lastMbps = Number(((buf.byteLength * 8) / elapsedSec / 1_000_000).toFixed(1));
      onProgress('قياس سرعة التنزيل…', 65 + s * 30, lastMbps);
    }

    const avgMbps = Number(
      ((totalBytes * 8) / Math.max(0.05, totalSeconds) / 1_000_000).toFixed(1),
    );
    onProgress('اكتمل الاختبار', 100, avgMbps);

    return {
      downloadMbps: avgMbps,
      pingMs,
      jitterMs,
      bytesTested: totalBytes,
      completedAtMs: Date.now(),
    };
  },
};
