import {
  DEFAULT_GATEWAY_IP,
  DNS_PRESETS,
  DnsPreset,
} from './routerModels';

export interface PingTargetResult {
  label: string;
  host: string;
  latencyMs: number | null;
  reachable: boolean;
  dnsPreset: DnsPreset | null;
}

async function measureHttpLatency(
  url: string,
  timeoutMs: number,
): Promise<number | null> {
  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), timeoutMs);
  const start = performance.now();
  try {
    await fetch(url, {
      method: 'GET',
      mode: 'no-cors',
      cache: 'no-store',
      signal: controller.signal,
    });
    const elapsed = Math.round(performance.now() - start);
    return Math.max(1, elapsed);
  } catch {
    return null;
  } finally {
    window.clearTimeout(timer);
  }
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

  async measureLatencies(
    gatewayIp: string,
    timeoutMs = 2500,
  ): Promise<PingTargetResult[]> {
    const routerHost = gatewayIp.trim() || DEFAULT_GATEWAY_IP;
    const dnsByPrimary = new Map<string, DnsPreset>(
      DNS_PRESETS.map((p) => [p.primary, p]),
    );

    const targets: Array<{ label: string; host: string; probeUrl: string }> = [
      {
        label: 'الراوتر',
        host: routerHost,
        probeUrl: `http://${routerHost}/`,
      },
      {
        label: 'Cloudflare',
        host: '1.1.1.1',
        probeUrl: 'https://1.1.1.1/cdn-cgi/trace',
      },
      {
        label: 'Google DNS',
        host: '8.8.8.8',
        probeUrl: 'https://dns.google/resolve?name=example.com&type=A',
      },
      {
        label: 'AdGuard DNS',
        host: '94.140.14.14',
        probeUrl: 'https://dns.adguard-dns.com/dns-query',
      },
      {
        label: 'Quad9',
        host: '9.9.9.9',
        probeUrl: 'https://dns.quad9.net/dns-query',
      },
    ];

    return Promise.all(
      targets.map(async (target) => {
        const latency = await measureHttpLatency(target.probeUrl, timeoutMs);
        return {
          label: target.label,
          host: target.host,
          latencyMs: latency,
          reachable: latency !== null,
          dnsPreset: dnsByPrimary.get(target.host) ?? null,
        };
      }),
    );
  },
};
