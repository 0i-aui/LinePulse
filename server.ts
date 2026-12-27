import express from 'express';
import type { NextFunction, Request, Response } from 'express';
import net from 'node:net';
import dns from 'node:dns/promises';
import crypto from 'node:crypto';
import path from 'node:path';
import { execFile } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { createServer as createViteServer } from 'vite';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = Number(process.env.PORT) || 3000;
const HOST = '0.0.0.0';
const MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
const SESSION_TTL_MS = 30 * 60 * 1000;
const MAX_SESSIONS = 32;
const DNS_TIMEOUT_MS = 4000;

const SUPPORTED_GATEWAY_IPS = new Set([
  '192.168.1.1',
  '192.168.0.1',
  '192.168.1.254',
  '192.168.2.1',
  '192.168.8.1',
  '192.168.100.1',
  '10.0.0.1',
]);

const ALLOWED_LUA_TAGS = new Set([
  'login_entry',
  'status_dev_info_t.lua',
  'dsl_status_t.lua',
  'wlan_basic_adconf_t.lua',
  'home_lan_devices_t.lua',
  'lan_dhcp_t.lua',
  'status_wan_info_t.lua',
  'wlan_mac_filter_t.lua',
  'internet_wan_ppp_t.lua',
  'mgr_dev_reboot_t.lua',
]);

const ALLOWED_REQUEST_TYPES = new Set(['root', 'loginData', 'menuData', 'menuView']);

const ALLOWED_DNS_RECORD_TYPES = new Set([
  'A',
  'AAAA',
  'MX',
  'NS',
  'TXT',
  'CNAME',
]);

const STATIC_PING_DNS_TARGETS: Array<{
  label: string;
  host: string;
  port: number;
  presetId: string;
}> = [
  { label: 'Cloudflare', host: '1.1.1.1', port: 53, presetId: 'cloudflare' },
  { label: 'Google DNS', host: '8.8.8.8', port: 53, presetId: 'google' },
  { label: 'AdGuard DNS', host: '94.140.14.14', port: 53, presetId: 'adguard' },
  { label: 'Quad9 Security', host: '9.9.9.9', port: 53, presetId: 'quad9' },
  {
    label: 'OpenDNS Family',
    host: '208.67.222.123',
    port: 53,
    presetId: 'opendns_family',
  },
  { label: 'NextDNS', host: '45.90.28.0', port: 53, presetId: 'nextdns' },
];

const STATIC_PING_HOST_MAP = new Map<string, { host: string; port: number }>(
  STATIC_PING_DNS_TARGETS.map((t) => [t.host, { host: t.host, port: t.port }]),
);

const SECURITY_SCAN_PORTS: Array<{
  port: number;
  service: string;
  risk: 'high' | 'medium' | 'low';
  note: string;
}> = [
  {
    port: 21,
    service: 'FTP',
    risk: 'high',
    note: 'نقل ملفات غير مشفّر — يفضّل إغلاقه على الراوتر.',
  },
  {
    port: 22,
    service: 'SSH',
    risk: 'medium',
    note: 'منفذ تحكم عن بُعد — تأكد من كلمة سر قوية.',
  },
  {
    port: 23,
    service: 'Telnet',
    risk: 'high',
    note: 'منفذ خطير غير مشفّر — يجب أن يكون مغلقًا.',
  },
  {
    port: 53,
    service: 'DNS',
    risk: 'low',
    note: 'خدمة أسماء النطاقات المحلية للراوتر (طبيعي).',
  },
  {
    port: 80,
    service: 'HTTP',
    risk: 'low',
    note: 'واجهة إدارة الراوتر المحلية.',
  },
  {
    port: 443,
    service: 'HTTPS',
    risk: 'low',
    note: 'واجهة ويب مشفرة.',
  },
  {
    port: 554,
    service: 'RTSP',
    risk: 'medium',
    note: 'منفذ بث فيديو / كاميرات IP.',
  },
  {
    port: 1900,
    service: 'UPnP',
    risk: 'medium',
    note: 'قد يسمح للأجهزة بفتح منافذ تلقائيًا.',
  },
  {
    port: 5000,
    service: 'UPnP / HTTP',
    risk: 'medium',
    note: 'خدمة أجهزة ذكية أو وسائط.',
  },
  {
    port: 7547,
    service: 'TR-069',
    risk: 'high',
    note: 'بروتوكول إدارة مزود الخدمة — معروف تاريخيًا باستغلاله.',
  },
  {
    port: 8080,
    service: 'HTTP-Alt',
    risk: 'medium',
    note: 'واجهة ويب بديلة أو بروكسي.',
  },
  {
    port: 8443,
    service: 'HTTPS-Alt',
    risk: 'low',
    note: 'واجهة ويب مشفرة بديلة.',
  },
];

const UNSAFE_KEYS = new Set(['__proto__', 'constructor', 'prototype']);
const COOKIE_NAME_RE = /^[A-Za-z0-9!#$%&'*+.^_`|~-]{1,64}$/;
const FORM_KEY_RE = /^[A-Za-z0-9_.-]{1,64}$/;
const MAX_COOKIES_PER_SESSION = 24;
const MAX_COOKIE_VALUE_LEN = 4096;
const MAX_PUBLIC_IP_BYTES = 64 * 1024;
const MAX_DNS_RECORDS = 32;
const MAX_DNS_RECORD_LEN = 512;

interface RouterSession {
  gatewayIp: string;
  cookies: Map<string, string>;
  lastUsedAt: number;
}

const sessions = new Map<string, RouterSession>();

function pruneSessions(): void {
  const now = Date.now();
  for (const [id, session] of sessions.entries()) {
    if (now - session.lastUsedAt > SESSION_TTL_MS) {
      sessions.delete(id);
    }
  }
  // Evict cookie-empty sessions first so anonymous root probes cannot drop active logins
  while (sessions.size >= MAX_SESSIONS) {
    let victimKey: string | null = null;
    let victimTime = Infinity;
    for (const [id, session] of sessions.entries()) {
      if (session.cookies.size === 0 && session.lastUsedAt < victimTime) {
        victimTime = session.lastUsedAt;
        victimKey = id;
      }
    }
    if (!victimKey) {
      for (const [id, session] of sessions.entries()) {
        if (session.lastUsedAt < victimTime) {
          victimTime = session.lastUsedAt;
          victimKey = id;
        }
      }
    }
    if (!victimKey) break;
    sessions.delete(victimKey);
  }
}

function getBearerToken(req: Request): string | null {
  const header = req.headers.authorization;
  if (!header || !header.startsWith('Bearer ')) return null;
  const token = header.slice('Bearer '.length).trim();
  return /^[a-f0-9]{64}$/.test(token) ? token : null;
}

function createFreshSession(gatewayIp: string): {
  token: string;
  session: RouterSession;
} {
  pruneSessions();
  const token = crypto.randomBytes(32).toString('hex');
  const session: RouterSession = {
    gatewayIp,
    cookies: new Map<string, string>(),
    lastUsedAt: Date.now(),
  };
  return { token, session };
}

function getOrCreateSession(
  req: Request,
  gatewayIp: string,
  resetSession: boolean,
): {
  token: string;
  session: RouterSession;
  shouldPersist: boolean;
} {
  pruneSessions();
  const existingToken = getBearerToken(req);
  if (existingToken) {
    const existing = sessions.get(existingToken);
    if (existing) {
      // Rotate token on explicit reset or refuse to share cookies across different gateways
      if (resetSession || existing.gatewayIp !== gatewayIp) {
        if (resetSession) {
          sessions.delete(existingToken);
        }
        const fresh = createFreshSession(gatewayIp);
        return { ...fresh, shouldPersist: true };
      }
      existing.lastUsedAt = Date.now();
      return { token: existingToken, session: existing, shouldPersist: true };
    }
  }
  const fresh = createFreshSession(gatewayIp);
  return { ...fresh, shouldPersist: false };
}

// Lightweight per-IP sliding window rate limiter
function createRateLimiter(maxRequests: number, windowMs: number) {
  const hits = new Map<string, number[]>();
  return (req: Request, res: Response, next: NextFunction): void => {
    const key = req.ip || 'local';
    const now = Date.now();
    const cutoff = now - windowMs;
    const recent = (hits.get(key) ?? []).filter((t) => t > cutoff);
    if (recent.length >= maxRequests) {
      res.status(429).json({
        error: 'تم تجاوز الحد المسموح من الطلبات مؤقتًا. انتظر لحظة ثم حاول مجددًا.',
      });
      return;
    }
    recent.push(now);
    hits.set(key, recent);
    if (hits.size > 256) {
      for (const [k, arr] of hits.entries()) {
        const filtered = arr.filter((t) => t > cutoff);
        if (filtered.length === 0) hits.delete(k);
        else hits.set(k, filtered);
      }
    }
    next();
  };
}

function stripControlChars(value: string): string {
  return value.replace(/[\r\n\0]/g, '');
}

function isValidIpv4(ip: string): boolean {
  const parts = ip.trim().split('.');
  if (parts.length !== 4) return false;
  return parts.every((part) => {
    if (!/^\d+$/.test(part)) return false;
    const num = Number(part);
    return num >= 0 && num <= 255 && part === String(num);
  });
}

function isDisallowedPublicTargetIp(ip: string): boolean {
  if (!isValidIpv4(ip)) return true;
  const parts = ip.split('.').map(Number);
  const a = parts[0];
  const b = parts[1];
  if (a === 0 || a === 10 || a === 127) return true;
  if (a === 169 && b === 254) return true; // Link-local & cloud metadata
  if (a === 172 && b >= 16 && b <= 31) return true;
  if (a === 192 && b === 168) return true;
  if (a === 100 && b >= 64 && b <= 127) return true; // CGNAT
  if (a >= 224) return true; // Multicast & reserved
  return false;
}

function isSameSubnet24(ip: string, gatewayIp: string): boolean {
  if (!isValidIpv4(ip) || !SUPPORTED_GATEWAY_IPS.has(gatewayIp)) return false;
  const ipParts = ip.split('.');
  const gwParts = gatewayIp.split('.');
  return (
    ipParts[0] === gwParts[0] &&
    ipParts[1] === gwParts[1] &&
    ipParts[2] === gwParts[2]
  );
}

function isValidHostname(domain: string): boolean {
  const trimmed = domain.trim().toLowerCase();
  if (!trimmed || trimmed.length > 253) return false;
  return /^(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$/.test(
    trimmed,
  );
}

function withTimeout<T>(promise: Promise<T>, ms: number, msg: string): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(msg)), ms);
    promise.then(
      (val) => {
        clearTimeout(timer);
        resolve(val);
      },
      (err) => {
        clearTimeout(timer);
        reject(err);
      },
    );
  });
}

function buildCookieHeader(cookies: Map<string, string>): string {
  return Array.from(cookies.entries())
    .filter(([k, v]) => COOKIE_NAME_RE.test(k) && !/[\r\n\0;]/.test(v))
    .map(([k, v]) => `${k}=${v}`)
    .join('; ');
}

function storeSetCookies(headers: Headers, cookies: Map<string, string>): void {
  const setCookieList =
    typeof (headers as unknown as { getSetCookie?: () => string[] })
      .getSetCookie === 'function'
      ? (headers as unknown as { getSetCookie: () => string[] }).getSetCookie()
      : [];

  const fallback = headers.get('set-cookie');
  const rawList =
    setCookieList.length > 0 ? setCookieList : fallback ? [fallback] : [];

  for (const raw of rawList) {
    const firstPart = raw.split(';', 1)[0] ?? '';
    const eqIndex = firstPart.indexOf('=');
    if (eqIndex <= 0) continue;
    const name = stripControlChars(firstPart.slice(0, eqIndex).trim());
    const value = stripControlChars(firstPart.slice(eqIndex + 1).trim())
      .replaceAll(';', '')
      .slice(0, MAX_COOKIE_VALUE_LEN);
    if (!COOKIE_NAME_RE.test(name)) continue;
    if (/Max-Age=0/i.test(raw) || value === '') {
      cookies.delete(name);
    } else {
      if (!cookies.has(name) && cookies.size >= MAX_COOKIES_PER_SESSION) {
        const firstKey = cookies.keys().next().value;
        if (firstKey) cookies.delete(firstKey);
      }
      cookies.set(name, value);
    }
  }
}

async function readBoundedText(
  response: globalThis.Response,
  maxBytes = MAX_RESPONSE_BYTES,
): Promise<string> {
  if (!response.body) return '';
  const reader = response.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel().catch(() => {});
        throw new Error('حجم الاستجابة أكبر من الحد المسموح.');
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }
  const merged = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    merged.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder('utf-8').decode(merged);
}

function getExpectedRequestHosts(req: Request): Set<string> {
  const hosts = new Set<string>();
  const forwarded = req.headers['x-forwarded-host'];
  const rawForwarded = Array.isArray(forwarded) ? forwarded[0] : forwarded;
  if (typeof rawForwarded === 'string' && rawForwarded.trim()) {
    const first = rawForwarded.split(',')[0]?.trim().toLowerCase();
    if (first) hosts.add(first);
  }
  const hostHeader = req.headers.host;
  if (typeof hostHeader === 'string' && hostHeader.trim()) {
    hosts.add(hostHeader.trim().toLowerCase());
  }
  return hosts;
}

function verifySameOrigin(
  req: Request,
  res: Response,
  next: NextFunction,
): void {
  const originHeader = req.headers.origin;
  if (typeof originHeader === 'string' && originHeader.trim()) {
    let originHost = '';
    try {
      originHost = new URL(originHeader).host.toLowerCase();
    } catch {
      res.status(403).json({ error: 'مصدر الطلب غير صالح.' });
      return;
    }
    const allowedHosts = getExpectedRequestHosts(req);
    if (allowedHosts.size > 0 && !allowedHosts.has(originHost)) {
      res.status(403).json({ error: 'تم رفض الطلب من مصدر خارجي غير مصرح به.' });
      return;
    }
  }
  next();
}

function measureTcpConnectMs(
  host: string,
  port: number,
  timeoutMs: number,
): Promise<number | null> {
  return new Promise((resolve) => {
    const start = process.hrtime.bigint();
    const socket = new net.Socket();
    let settled = false;

    const finish = (result: number | null) => {
      if (settled) return;
      settled = true;
      socket.destroy();
      resolve(result);
    };

    socket.setTimeout(timeoutMs);
    socket.once('connect', () => {
      const elapsedNs = process.hrtime.bigint() - start;
      const elapsedMs = Math.max(1, Math.round(Number(elapsedNs) / 1_000_000));
      finish(elapsedMs);
    });
    socket.once('timeout', () => finish(null));
    socket.once('error', () => finish(null));
    try {
      socket.connect(port, host);
    } catch {
      finish(null);
    }
  });
}

interface TracerouteHop {
  hop: number;
  host: string;
  latencyMs: number | null;
  timeout: boolean;
}

function parseTracerouteOutput(output: string): TracerouteHop[] {
  const hops: TracerouteHop[] = [];
  const lines = output.split(/\r?\n/);
  for (const rawLine of lines) {
    const line = rawLine.trim();
    const match = /^(\d{1,2})\s*:?\s+(.+)$/.exec(line);
    if (!match) continue;
    const hopNum = Number(match[1]);
    if (!Number.isFinite(hopNum) || hopNum < 1 || hopNum > 30) continue;
    const rest = match[2].trim();
    if (/^\*(\s+\*)*$/.test(rest) || /^no reply/i.test(rest)) {
      hops.push({ hop: hopNum, host: '*', latencyMs: null, timeout: true });
      continue;
    }
    const rttMatch = /(\d+(?:\.\d+)?)\s*ms/i.exec(rest);
    const hostToken = rest.split(/\s+/)[0] ?? '*';
    hops.push({
      hop: hopNum,
      host: hostToken.slice(0, 80),
      latencyMs: rttMatch ? Math.max(1, Math.round(Number(rttMatch[1]))) : null,
      timeout: false,
    });
  }
  return hops;
}

function runExecFile(
  cmd: string,
  args: string[],
  timeoutMs: number,
): Promise<{ ok: true; stdout: string } | { ok: false; missing: boolean }> {
  return new Promise((resolve) => {
    execFile(
      cmd,
      args,
      { timeout: timeoutMs, maxBuffer: 256 * 1024, windowsHide: true },
      (err, stdout) => {
        if (err) {
          const code = (err as NodeJS.ErrnoException).code;
          if (code === 'ENOENT') {
            resolve({ ok: false, missing: true });
            return;
          }
          if (stdout && stdout.trim()) {
            resolve({ ok: true, stdout });
            return;
          }
          resolve({ ok: false, missing: false });
          return;
        }
        resolve({ ok: true, stdout });
      },
    );
  });
}

async function startServer(): Promise<void> {
  const app = express();
  app.disable('x-powered-by');
  app.use(express.json({ limit: '64kb' }));

  // Safe HTTP security headers (iframe-compatible)
  app.use((_req: Request, res: Response, next: NextFunction) => {
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('Referrer-Policy', 'strict-origin-when-cross-origin');
    res.setHeader('Permissions-Policy', 'geolocation=(), microphone=(), camera=()');
    res.setHeader('X-DNS-Prefetch-Control', 'off');
    next();
  });

  const generalApiLimiter = createRateLimiter(120, 60_000);
  const heavyDiagLimiter = createRateLimiter(20, 60_000);
  app.use('/api', (_req: Request, res: Response, next: NextFunction) => {
    res.setHeader('Cross-Origin-Resource-Policy', 'same-origin');
    next();
  });
  app.use('/api', verifySameOrigin);
  app.use('/api', generalApiLimiter);

  // Router Proxy (allowlisted LAN gateways and ZTE Lua endpoints only)
  app.post('/api/router/request', async (req: Request, res: Response) => {
    try {
      const body = req.body as Record<string, unknown> | undefined;
      const gatewayIp =
        typeof body?.gatewayIp === 'string' ? body.gatewayIp.trim() : '';
      const method =
        body?.method === 'POST' ? 'POST' : body?.method === 'GET' ? 'GET' : '';
      const reqType = typeof body?.type === 'string' ? body.type.trim() : '';
      const tag = typeof body?.tag === 'string' ? body.tag.trim() : '';
      const resetSession = Boolean(body?.resetSession);

      if (!SUPPORTED_GATEWAY_IPS.has(gatewayIp)) {
        res.status(400).json({
          error:
            'عنوان الراوتر غير مدعوم. اختر عنوانًا من العناوين المحلية المدعومة.',
        });
        return;
      }
      if (!method || !ALLOWED_REQUEST_TYPES.has(reqType)) {
        res.status(400).json({ error: 'طلب غير صالح لواجهة الراوتر.' });
        return;
      }
      if (reqType !== 'root' && !ALLOWED_LUA_TAGS.has(tag)) {
        res.status(400).json({ error: 'مسار الراوتر غير مسموح به.' });
        return;
      }

      const { token, session, shouldPersist } = getOrCreateSession(
        req,
        gatewayIp,
        resetSession,
      );

      let targetPath = '/';
      if (reqType !== 'root') {
        const qs = new URLSearchParams({ _type: reqType, _tag: tag });
        if (method === 'GET' && reqType === 'menuData') {
          qs.set('_', String(Date.now()));
        }
        targetPath = `/?${qs.toString()}`;
      }

      const targetUrl = `http://${gatewayIp}${targetPath}`;
      const controller = new AbortController();
      const timeout = setTimeout(() => controller.abort(), 7000);

      try {
        const headers: Record<string, string> = {
          Accept: 'application/xml, text/html, */*',
        };
        const cookieHeader = buildCookieHeader(session.cookies);
        if (cookieHeader) {
          headers.Cookie = cookieHeader;
        }

        let fetchBody: string | undefined;
        if (method === 'POST') {
          const rawForm = body?.form;
          if (!rawForm || typeof rawForm !== 'object' || Array.isArray(rawForm)) {
            res.status(400).json({ error: 'بيانات النموذج غير صالحة.' });
            return;
          }
          const formParams = new URLSearchParams();
          let fieldCount = 0;
          for (const [k, v] of Object.entries(rawForm as Record<string, unknown>)) {
            if (fieldCount >= 40) break;
            if (UNSAFE_KEYS.has(k) || !FORM_KEY_RE.test(k)) continue;
            if (typeof v === 'string' && v.length <= 256) {
              formParams.set(stripControlChars(k), stripControlChars(v));
              fieldCount++;
            }
          }
          fetchBody = formParams.toString();
          headers['Content-Type'] =
            'application/x-www-form-urlencoded; charset=UTF-8';
          headers['X-Requested-With'] = 'XMLHttpRequest';
        }

        const upstream = await fetch(targetUrl, {
          method,
          headers,
          body: fetchBody,
          redirect: 'manual',
          signal: controller.signal,
        });

        storeSetCookies(upstream.headers, session.cookies);
        const persistSession =
          shouldPersist || session.cookies.size > 0 || reqType === 'loginData';
        if (persistSession) {
          session.lastUsedAt = Date.now();
          sessions.set(token, session);
        }
        const text = await readBoundedText(upstream);

        res.json({
          status: upstream.status,
          body: text,
          sessionToken: persistSession ? token : undefined,
          hasCookies: session.cookies.size > 0,
        });
      } finally {
        clearTimeout(timeout);
      }
    } catch (err) {
      const isAbort = err instanceof Error && err.name === 'AbortError';
      res.status(502).json({
        error: isAbort
          ? 'انتهت مهلة الاتصال بالراوتر. تأكد أن الخادم يعمل على نفس شبكة Wi-Fi/LAN.'
          : 'تعذر الوصول إلى الراوتر على الشبكة المحلية (LAN). تأكد من تشغيل التطبيق داخل شبكة المنزل واتصالك بالراوتر.',
      });
    }
  });

  app.post('/api/router/logout', (req: Request, res: Response) => {
    const token = getBearerToken(req);
    if (token) {
      sessions.delete(token);
    }
    res.json({ ok: true });
  });

  // Real TCP Ping & DNS Benchmark
  app.post(
    '/api/diagnostics/ping',
    heavyDiagLimiter,
    async (req: Request, res: Response) => {
      const body = req.body as Record<string, unknown> | undefined;
      const rawGw =
        typeof body?.gatewayIp === 'string' ? body.gatewayIp.trim() : '192.168.1.1';
      const gatewayIp = SUPPORTED_GATEWAY_IPS.has(rawGw) ? rawGw : '192.168.1.1';

    const targets = [
      { label: 'الراوتر', host: gatewayIp, port: 80, presetId: null as string | null },
      ...STATIC_PING_DNS_TARGETS,
    ];

    const results = await Promise.all(
      targets.map(async (t) => {
        const latencyMs = await measureTcpConnectMs(t.host, t.port, 1800);
        return {
          label: t.label,
          host: t.host,
          port: t.port,
          latencyMs,
          reachable: latencyMs !== null,
          presetId: t.presetId,
        };
      }),
    );

      res.json({ results });
    },
  );

  // Single TCP probe for Continuous Ping / Packet Loss Monitor
  app.post(
    '/api/diagnostics/single-ping',
    async (req: Request, res: Response) => {
      const body = req.body as Record<string, unknown> | undefined;
      const target = typeof body?.target === 'string' ? body.target.trim() : '';

      let host: string | null = null;
      let port = 53;
      if (SUPPORTED_GATEWAY_IPS.has(target)) {
        host = target;
        port = 80;
      } else {
        const staticTarget = STATIC_PING_HOST_MAP.get(target);
        if (staticTarget) {
          host = staticTarget.host;
          port = staticTarget.port;
        }
      }

      if (!host) {
        res.status(400).json({ error: 'هدف الفحص غير مدعوم.' });
        return;
      }

      const latencyMs = await measureTcpConnectMs(host, port, 1800);
      res.json({
        target: host,
        latencyMs,
        reachable: latencyMs !== null,
        timestampMs: Date.now(),
      });
    },
  );

  // Real DNS Lookup Tool (with timeout)
  app.post(
    '/api/diagnostics/dns-lookup',
    async (req: Request, res: Response) => {
      const body = req.body as Record<string, unknown> | undefined;
      const domain =
        typeof body?.domain === 'string' ? body.domain.trim().toLowerCase() : '';
      const recordType =
        typeof body?.recordType === 'string'
          ? body.recordType.trim().toUpperCase()
          : 'A';

      if (!isValidHostname(domain)) {
        res.status(400).json({
          error: 'اسم النطاق غير صالح. مثال: google.com أو cloudflare.com',
        });
        return;
      }
      if (!ALLOWED_DNS_RECORD_TYPES.has(recordType)) {
        res.status(400).json({ error: 'نوع سجل DNS غير مدعوم.' });
        return;
      }

      const start = process.hrtime.bigint();
      try {
        let records: string[] = [];
        switch (recordType) {
          case 'A':
            records = await withTimeout(dns.resolve4(domain), DNS_TIMEOUT_MS, 'timeout');
            break;
          case 'AAAA':
            records = await withTimeout(dns.resolve6(domain), DNS_TIMEOUT_MS, 'timeout');
            break;
          case 'NS':
            records = await withTimeout(dns.resolveNs(domain), DNS_TIMEOUT_MS, 'timeout');
            break;
          case 'CNAME':
            records = await withTimeout(dns.resolveCname(domain), DNS_TIMEOUT_MS, 'timeout');
            break;
          case 'MX': {
            const mx = await withTimeout(dns.resolveMx(domain), DNS_TIMEOUT_MS, 'timeout');
            records = mx
              .sort((a, b) => a.priority - b.priority)
              .map((r) => `${r.priority} ${r.exchange}`);
            break;
          }
          case 'TXT': {
            const txt = await withTimeout(dns.resolveTxt(domain), DNS_TIMEOUT_MS, 'timeout');
            records = txt.map((parts) => parts.join(''));
            break;
          }
        }
        const elapsedMs = Math.max(
          1,
          Math.round(Number(process.hrtime.bigint() - start) / 1_000_000),
        );
        const boundedRecords = records
          .slice(0, MAX_DNS_RECORDS)
          .map((r) => stripControlChars(r).slice(0, MAX_DNS_RECORD_LEN));
        res.json({ domain, recordType, latencyMs: elapsedMs, records: boundedRecords });
      } catch {
        res.status(404).json({
          error: `لم يتم العثور على سجلات ${recordType} للنطاق ${domain} أو انتهت المهلة.`,
        });
      }
    },
  );

  // Real Traceroute Tool (execFile only, strict target validation, no shell)
  app.post(
    '/api/diagnostics/traceroute',
    heavyDiagLimiter,
    async (req: Request, res: Response) => {
      const body = req.body as Record<string, unknown> | undefined;
      const rawTarget =
        typeof body?.target === 'string' ? body.target.trim().toLowerCase() : '';

      let resolvedTarget: string | null = null;
      if (isValidIpv4(rawTarget)) {
        if (
          !SUPPORTED_GATEWAY_IPS.has(rawTarget) &&
          isDisallowedPublicTargetIp(rawTarget)
        ) {
          res.status(400).json({
            error: 'عنوان IP مستهدف غير مسموح به للتتبع.',
          });
          return;
        }
        resolvedTarget = rawTarget;
      } else if (isValidHostname(rawTarget)) {
        try {
          const ips = await withTimeout(
            dns.resolve4(rawTarget),
            DNS_TIMEOUT_MS,
            'timeout',
          );
          const firstPublic = ips.find((ip) => !isDisallowedPublicTargetIp(ip));
          if (!firstPublic) {
            res.status(400).json({
              error: 'هذا النطاق يشير إلى عنوان داخلي غير مسموح بتتبعه.',
            });
            return;
          }
          resolvedTarget = firstPublic;
        } catch {
          res.status(404).json({
            error: `تعذر حل اسم النطاق ${rawTarget}.`,
          });
          return;
        }
      } else {
        res.status(400).json({
          error: 'أدخل اسم نطاق صالح (مثل cloudflare.com) أو عنوان IPv4 عام.',
        });
        return;
      }

      const trResult = await runExecFile(
        'traceroute',
        ['-n', '-m', '14', '-w', '1', '-q', '1', resolvedTarget],
        12000,
      );

      let output = '';
      if (trResult.ok) {
        output = trResult.stdout;
      } else if (trResult.missing) {
        const tpResult = await runExecFile(
          'tracepath',
          ['-n', '-m', '14', resolvedTarget],
          12000,
        );
        if (tpResult.ok) {
          output = tpResult.stdout;
        } else {
          res.status(501).json({
            error:
              'أداة تتبع المسار (traceroute/tracepath) غير مثبتة على بيئة التشغيل الحالية.',
          });
          return;
        }
      } else {
        res.status(502).json({
          error: 'تعذر إكمال تتبع المسار إلى الهدف حاليًا.',
        });
        return;
      }

      const hops = parseTracerouteOutput(output);
      res.json({
        target: rawTarget,
        resolvedIp: resolvedTarget,
        completedAtMs: Date.now(),
        hops,
      });
    },
  );

  // Real Security Port Scanner (restricted to allowlisted gateway /24 LAN subnet)
  app.post(
    '/api/diagnostics/port-scan',
    heavyDiagLimiter,
    async (req: Request, res: Response) => {
      const body = req.body as Record<string, unknown> | undefined;
      const rawGw =
        typeof body?.gatewayIp === 'string' ? body.gatewayIp.trim() : '192.168.1.1';
      const targetIp =
        typeof body?.targetIp === 'string' ? body.targetIp.trim() : rawGw;

      if (!SUPPORTED_GATEWAY_IPS.has(rawGw)) {
        res.status(400).json({ error: 'عنوان البوابة غير مدعوم.' });
        return;
      }
      if (!isSameSubnet24(targetIp, rawGw)) {
        res.status(400).json({
          error:
            'فحص المنافذ مسموح فقط على الراوتر أو الأجهزة ضمن نفس الشبكة المحلية.',
        });
        return;
      }

      const ports = await Promise.all(
        SECURITY_SCAN_PORTS.map(async (entry) => {
          const latencyMs = await measureTcpConnectMs(targetIp, entry.port, 900);
          return {
            port: entry.port,
            service: entry.service,
            risk: entry.risk,
            note: entry.note,
            open: latencyMs !== null,
            latencyMs,
          };
        }),
      );

      res.json({
        targetIp,
        scannedAtMs: Date.now(),
        openCount: ports.filter((p) => p.open).length,
        ports,
      });
    },
  );

  // Real Public IP / ISP info (no fake fallback)
  app.get('/api/diagnostics/public-ip', async (_req: Request, res: Response) => {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 5000);
    try {
      const resp = await fetch('https://ipwho.is/', {
        redirect: 'manual',
        signal: controller.signal,
        headers: { Accept: 'application/json' },
      });
      if (!resp.ok) {
        res.status(502).json({ error: 'تعذر جلب معلومات IP العام حاليًا.' });
        return;
      }
      const rawText = await readBoundedText(resp, MAX_PUBLIC_IP_BYTES);
      const data = JSON.parse(rawText) as Record<string, unknown>;
      if (data.success === false) {
        res.status(502).json({ error: 'تعذر جلب معلومات مزود الخدمة.' });
        return;
      }
      const conn =
        data.connection && typeof data.connection === 'object'
          ? (data.connection as Record<string, unknown>)
          : {};
      const validIp =
        typeof data.ip === 'string' && net.isIP(data.ip.trim()) > 0
          ? data.ip.trim()
          : '--';
      res.json({
        ip: validIp,
        isp:
          typeof conn.isp === 'string'
            ? conn.isp.slice(0, 120)
            : typeof conn.org === 'string'
              ? conn.org.slice(0, 120)
              : 'غير معروف',
        city: typeof data.city === 'string' ? data.city.slice(0, 80) : '',
        country: typeof data.country === 'string' ? data.country.slice(0, 80) : '',
        asn:
          typeof conn.asn === 'number' && Number.isInteger(conn.asn) && conn.asn > 0
            ? `AS${conn.asn}`
            : '',
      });
    } catch {
      res.status(502).json({ error: 'تعذر الاتصال بخدمة كشف IP العام.' });
    } finally {
      clearTimeout(timeout);
    }
  });

  // NextDNS Linked IP update (fixed HTTPS host, strict profile/token regex, never logs token)
  app.post(
    '/api/nextdns/link-ip',
    heavyDiagLimiter,
    async (req: Request, res: Response) => {
      const body = req.body as Record<string, unknown> | undefined;
      const profileId =
        typeof body?.profileId === 'string'
          ? body.profileId.trim().toLowerCase()
          : '';
      const token =
        typeof body?.token === 'string' ? body.token.trim() : '';

      if (!/^[a-z0-9]{6}$/.test(profileId)) {
        res.status(400).json({
          error: 'معرّف NextDNS Profile ID يجب أن يتكون من 6 أحرف أو أرقام.',
        });
        return;
      }
      if (!/^[a-zA-Z0-9_-]{8,128}$/.test(token)) {
        res.status(400).json({
          error: 'رمز ربط Linked IP غير صالح.',
        });
        return;
      }

      const targetUrl = `https://link-ip.nextdns.io/${encodeURIComponent(profileId)}/${encodeURIComponent(token)}`;
      const controller = new AbortController();
      const timeout = setTimeout(() => controller.abort(), 6000);
      try {
        const resp = await fetch(targetUrl, {
          method: 'GET',
          redirect: 'manual',
          signal: controller.signal,
          headers: { Accept: 'text/plain, */*' },
        });
        const text = (await readBoundedText(resp)).trim().slice(0, 80);
        if (!resp.ok) {
          res.status(502).json({
            error:
              resp.status === 404 || resp.status === 403
                ? 'تعذر التحديث: تأكد من صحة Profile ID ورمز Linked IP.'
                : 'رفض خادم NextDNS طلب التحديث حاليًا.',
          });
          return;
        }
        res.json({
          ok: true,
          linkedIp: text || 'تم التحديث',
          updatedAtMs: Date.now(),
        });
      } catch {
        res.status(502).json({
          error: 'تعذر الوصول إلى خادم link-ip.nextdns.io.',
        });
      } finally {
        clearTimeout(timeout);
      }
    },
  );

  if (process.env.NODE_ENV !== 'production') {
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(__dirname, 'dist');
    app.use(express.static(distDir));
    // Express 5 safe SPA fallback (avoids path-to-regexp '*' error)
    app.use((_req: Request, res: Response) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  }

  app.listen(PORT, HOST, () => {
    console.log(`مدير الشبكة server running on http://${HOST}:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start server:', err);
  process.exit(1);
});
