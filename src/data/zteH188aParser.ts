import {
  ConnectedDevice,
  DslInfo,
  GuestWifiSettings,
  MacFilterEntry,
  MacFilterMode,
  MacFilterState,
  NetworkValidators,
  RouterStatus,
  StaticDhcpLease,
  WifiSettings,
  WifiStandard24g,
} from './routerModels';

export type LoginResult =
  | { kind: 'success' }
  | { kind: 'invalid_credentials' }
  | { kind: 'locked' }
  | { kind: 'error'; message: string };

export type ActionResult =
  | { kind: 'success' }
  | { kind: 'session_expired' }
  | { kind: 'error'; message: string };

const xmlEntityRegex =
  /&(amp|lt|gt|quot|apos|#x[0-9A-Fa-f]+|#[0-9]+);/g;
const wifiQrSpecialRegex = /([\\;,:"])/g;
const paraPairRegex =
  /<ParaName>\s*([^<]+?)\s*<\/ParaName>\s*<ParaValue>\s*([^<]*?)\s*<\/ParaValue>/gi;
const instanceRegex = /<Instance>([\s\S]*?)<\/Instance>/gi;

const sessionTokenPatterns: RegExp[] = [
  /_sessionTmpToken\s*=\s*["']([^"']+)["']/,
  /name=["']_sessionTmpToken["'][^>]*value=["']([^"']+)["']/,
  /<ParaName>_sessionTmpToken<\/ParaName>\s*<ParaValue>([^<]+)<\/ParaValue>/,
  /Frm_Logintoken["']?\s*(?:value\s*=|:)\s*["']([^"']+)["']/,
  /getObj\(["']Frm_Logintoken["']\)\.value\s*=\s*["']([^"']+)["']/,
  /<loginToken>([^<]+)<\/loginToken>/,
  /["']login_token["']\s*[:=]\s*["']([^"']+)["']/,
];

function decodeXmlEntities(value: string): string {
  if (!value.includes('&')) return value;
  return value.replace(xmlEntityRegex, (match, token: string) => {
    switch (token) {
      case 'amp':
        return '&';
      case 'lt':
        return '<';
      case 'gt':
        return '>';
      case 'quot':
        return '"';
      case 'apos':
        return "'";
      default: {
        const isHex = token.toLowerCase().startsWith('#x');
        const codePoint = parseInt(
          isHex ? token.slice(2) : token.slice(1),
          isHex ? 16 : 10,
        );
        if (
          Number.isFinite(codePoint) &&
          codePoint > 0 &&
          codePoint <= 0x10ffff
        ) {
          return String.fromCodePoint(codePoint);
        }
        return match;
      }
    }
  });
}

function escapeRegExp(str: string): string {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function extractXmlTag(xml: string, tag: string): string | null {
  const regex = new RegExp(
    `<${escapeRegExp(tag)}>\\s*([^<]*?)\\s*</${escapeRegExp(tag)}>`,
    'i',
  );
  const match = regex.exec(xml);
  return match ? match[1].trim() : null;
}

function round1(value: number): number {
  return Math.round(value * 10) / 10;
}

function scaleTenthDb(raw?: string): number {
  const trimmed = raw?.trim() ?? '';
  if (!trimmed) return 0;
  const value = Number(trimmed);
  if (!Number.isFinite(value) || value <= 0) return 0;
  return !trimmed.includes('.') && value >= 25 ? value / 10 : value;
}

function maskSerial(serial: string): string {
  if (serial.length <= 6) return '••••••';
  return `${serial.slice(0, 3)}••••••${serial.slice(-3)}`;
}

export const ZteH188aParser = {
  async sha256Hex(input: string): Promise<string> {
    const data = new TextEncoder().encode(input);
    const hashBuffer = await crypto.subtle.digest('SHA-256', data);
    const hashArray = Array.from(new Uint8Array(hashBuffer));
    return hashArray.map((b) => b.toString(16).padStart(2, '0')).join('');
  },

  extractToken(body: string): string | null {
    for (const pattern of sessionTokenPatterns) {
      const match = pattern.exec(body);
      if (match && match[1].trim()) {
        return match[1].trim();
      }
    }
    return null;
  },

  parseFlatParams(xml: string): Record<string, string> {
    const merged: Record<string, string> = Object.create(null);
    paraPairRegex.lastIndex = 0;
    let match: RegExpExecArray | null;
    while ((match = paraPairRegex.exec(xml)) !== null) {
      const key = match[1].trim();
      if (
        !key ||
        key === '__proto__' ||
        key === 'constructor' ||
        key === 'prototype'
      ) {
        continue;
      }
      merged[key] = decodeXmlEntities(match[2].trim());
    }
    return merged;
  },

  parseXmlInstances(xml: string): Array<Record<string, string>> {
    const instances: Array<Record<string, string>> = [];
    instanceRegex.lastIndex = 0;
    let match: RegExpExecArray | null;
    while ((match = instanceRegex.exec(xml)) !== null) {
      const block = match[1];
      const map = ZteH188aParser.parseFlatParams(block);
      if (Object.keys(map).length > 0) {
        instances.push(map);
      }
    }
    if (instances.length > 0) return instances;
    const flat = ZteH188aParser.parseFlatParams(xml);
    return Object.keys(flat).length === 0 ? [] : [flat];
  },

  parseLoginResult(body: string): LoginResult {
    if (!body.trim()) {
      return {
        kind: 'error',
        message: 'الراوتر لم يُرجع استجابة لتسجيل الدخول.',
      };
    }
    const params = ZteH188aParser.parseFlatParams(body);
    const needRefresh =
      params['login_need_refresh']?.trim() ??
      extractXmlTag(body, 'login_need_refresh');
    const loginLock =
      params['login_lock']?.trim() ??
      params['LockTime']?.trim() ??
      extractXmlTag(body, 'login_lock') ??
      extractXmlTag(body, 'LockTime');

    if (
      loginLock === '1' ||
      (needRefresh === '1' && /lock/i.test(body))
    ) {
      return { kind: 'locked' };
    }

    const loginErr =
      params['login_error']?.trim() ?? extractXmlTag(body, 'login_error');
    const errLogin =
      params['ErrLogin']?.trim() ?? extractXmlTag(body, 'ErrLogin');
    const errMsg =
      params['login_error_msg']?.trim() ??
      extractXmlTag(body, 'login_error_msg');

    if (
      (loginErr && loginErr !== '0') ||
      (errLogin && errLogin !== '0') ||
      (errMsg && errMsg !== '0')
    ) {
      return { kind: 'invalid_credentials' };
    }

    const ifErrorStr =
      params['IF_ERRORSTR']?.trim() ?? extractXmlTag(body, 'IF_ERRORSTR');
    if (ifErrorStr && ifErrorStr.toUpperCase() !== 'SUCC') {
      return { kind: 'error', message: ifErrorStr };
    }

    if (
      Object.keys(params).length === 0 &&
      !loginErr &&
      !errLogin &&
      !ifErrorStr
    ) {
      if (/ErrLogin|login_error/i.test(body)) {
        return { kind: 'invalid_credentials' };
      }
      if (/lock/i.test(body) && /login_need_refresh/i.test(body)) {
        return { kind: 'locked' };
      }
    }

    return { kind: 'success' };
  },

  parseActionResult(body: string): ActionResult {
    if (!body.trim()) {
      return {
        kind: 'error',
        message: 'الراوتر لم يُرجع استجابة للتعديل.',
      };
    }
    const params = ZteH188aParser.parseFlatParams(body);
    const errStr =
      params['IF_ERRORSTR']?.trim() ?? extractXmlTag(body, 'IF_ERRORSTR');

    if (
      /login_entry/i.test(body) &&
      !errStr &&
      !body.includes('<ParaName>')
    ) {
      return { kind: 'session_expired' };
    }

    if (errStr && errStr.toUpperCase() !== 'SUCC') {
      if (/session|timeout/i.test(errStr)) {
        return { kind: 'session_expired' };
      }
      return { kind: 'error', message: errStr };
    }

    const errId =
      params['IF_ERRORID']?.trim() ?? extractXmlTag(body, 'IF_ERRORID');
    if (errId && errId !== '0') {
      return { kind: 'error', message: `خطأ من الراوتر (رمز ${errId})` };
    }

    return { kind: 'success' };
  },

  parseStatus(xml: string, gatewayIp: string): RouterStatus {
    const params = ZteH188aParser.parseFlatParams(xml);
    const model =
      params['ModelName'] || params['ProductClass'] || 'ZTE ZXHN H188A';
    const firmware =
      params['SoftwareVer'] ||
      params['SoftwareVersion'] ||
      '--';
    const hardwareVersion =
      params['HardwareVer'] ||
      params['HardwareVersion'] ||
      '--';
    const bootVersion =
      params['BootVer'] ||
      params['BootVersion'] ||
      '--';
    const uptimeRaw = params['PowerOnTime'] ?? params['UpTime'];
    const uptimeSec = uptimeRaw ? Number(uptimeRaw) : NaN;
    const uptime = Number.isFinite(uptimeSec)
      ? ZteH188aParser.formatUptime(uptimeSec)
      : '--';
    const serial = params['SerialNumber']
      ? maskSerial(params['SerialNumber'])
      : '--';
    const rawWanIp = params['ExternalIPAddress']?.trim() || '--';
    const wanIpMasked =
      rawWanIp === '--' ? '--' : ZteH188aParser.maskIp(rawWanIp);

    return {
      model,
      firmware,
      hardwareVersion,
      bootVersion,
      connectionState: `متصل (${gatewayIp})`,
      uptime,
      serialNumber: serial,
      wanIpMasked,
      wanIp: rawWanIp,
    };
  },

  parseDslInfo(xml: string): DslInfo {
    const params = ZteH188aParser.parseFlatParams(xml);
    const status = params['Status'] || params['LinkStatus'] || 'Unknown';
    const downKbps =
      Number(params['DownstreamCurrRate'] ?? params['DownstreamRate'] ?? 0) ||
      0;
    const upKbps =
      Number(params['UpstreamCurrRate'] ?? params['UpstreamRate'] ?? 0) || 0;
    const maxDownKbps = Number(params['DownstreamMaxRate'] ?? 0) || 0;
    const maxUpKbps = Number(params['UpstreamMaxRate'] ?? 0) || 0;

    const snrDb = scaleTenthDb(
      params['DownstreamNoiseMargin'] ?? params['NoiseMargin'],
    );
    const attDb = scaleTenthDb(
      params['DownstreamAttenuation'] ?? params['Attenuation'],
    );
    const upSnrDb = scaleTenthDb(params['UpstreamNoiseMargin']);
    const upAttDb = scaleTenthDb(params['UpstreamAttenuation']);
    const crcErrors = Math.max(
      0,
      parseInt(
        params['DownstreamCRCErrors'] ??
          params['CRCErrors'] ??
          params['ATUCCRCErrors'] ??
          '0',
        10,
      ) || 0,
    );
    const fecErrors = Math.max(
      0,
      parseInt(
        params['DownstreamFECErrors'] ??
          params['FECErrors'] ??
          params['ATUCFECErrors'] ??
          '0',
        10,
      ) || 0,
    );
    const modulation =
      params['ModulationType'] || params['StandardUsed'] || 'VDSL2';

    return {
      lineStatus: status,
      downstreamMbps: round1(downKbps / 1000),
      upstreamMbps: round1(upKbps / 1000),
      attenuationDb: round1(attDb),
      noiseMarginDb: round1(snrDb),
      maxDownstreamMbps: round1(maxDownKbps / 1000),
      maxUpstreamMbps: round1(maxUpKbps / 1000),
      modulation,
      upstreamAttenuationDb: round1(upAttDb),
      upstreamNoiseMarginDb: round1(upSnrDb),
      crcErrors,
      fecErrors,
    };
  },

  parseWifiSettings(xml: string): WifiSettings {
    const instances = ZteH188aParser.parseXmlInstances(xml);
    const primary =
      instances.find((inst) => {
        const vn = inst['ViewName'] ?? '';
        return (
          vn.toUpperCase().endsWith('WLAN1') ||
          (inst['RFBand'] ?? '').includes('2.4')
        );
      }) ??
      instances[0] ??
      {};

    const secondary =
      instances.find((inst) => {
        if (inst === primary) return false;
        const vn = (inst['ViewName'] ?? '').toUpperCase();
        const std = (inst['Standard'] ?? '').toLowerCase();
        return (
          vn.includes('WLAN5') ||
          (inst['RFBand'] ?? '').includes('5') ||
          std.includes('ac') ||
          std.includes('ax')
        );
      }) ??
      instances[4] ??
      (instances.length === 2 ? instances[1] : undefined);

    const ssid = primary['ESSID'] || primary['SSID'] || 'Vodafone-WiFi';
    const enabled = (primary['Enable'] ?? '1') === '1';
    const maxUsers =
      parseInt(primary['MaxUserNum'] ?? primary['MaxAssociations'] ?? '32', 10) ||
      32;
    const rawChannel = primary['Channel']?.trim();
    const channel = !rawChannel || rawChannel === '0' ? 'Auto' : rawChannel;
    const txPower =
      parseInt(primary['TxPower'] ?? primary['TransmitPower'] ?? '100', 10) ||
      100;
    const hidden =
      (primary['ESSIDHideEnable'] ?? primary['Hidden'] ?? '0') === '1';
    const rawStandard = (primary['Standard'] ?? '').trim().toLowerCase();
    const standardFieldSupported = primary['Standard'] !== undefined;
    let wifiStandard24g: WifiStandard24g = 'b,g,n';
    if (rawStandard === 'b' || rawStandard === '802.11b') {
      wifiStandard24g = 'b';
    } else if (
      rawStandard === 'g,n' ||
      rawStandard === 'g/n' ||
      rawStandard === '802.11g/n'
    ) {
      wifiStandard24g = 'g,n';
    } else if (rawStandard.includes('b') && rawStandard.includes('g')) {
      wifiStandard24g = 'b,g,n';
    }
    const ssid5g = secondary?.['ESSID'] ?? secondary?.['SSID'] ?? null;
    const enabled5g = secondary?.['Enable'] === '1';
    const rawChannel5g = secondary?.['Channel']?.trim();
    const channel5g =
      !rawChannel5g || rawChannel5g === '0' ? 'Auto' : rawChannel5g;
    const hidden5g =
      (secondary?.['ESSIDHideEnable'] ?? secondary?.['Hidden'] ?? '0') === '1';

    const guestInst = instances.find((inst) => {
      if (inst === primary || inst === secondary) return false;
      const vn = (inst['ViewName'] ?? '').toUpperCase();
      return (
        vn.endsWith('WLAN2') ||
        vn.endsWith('WLAN3') ||
        vn.includes('GUEST')
      );
    });
    const guest: GuestWifiSettings | null = guestInst
      ? {
          ssid: guestInst['ESSID'] || guestInst['SSID'] || 'Guest-WiFi',
          enabled: (guestInst['Enable'] ?? '0') === '1',
          maxDevices:
            parseInt(
              guestInst['MaxUserNum'] ?? guestInst['MaxAssociations'] ?? '8',
              10,
            ) || 8,
          hidden:
            (guestInst['ESSIDHideEnable'] ?? guestInst['Hidden'] ?? '0') === '1',
          viewName: guestInst['ViewName'] ?? null,
        }
      : null;

    return {
      ssid,
      band: secondary ? '2.4 GHz + 5 GHz' : '2.4 GHz',
      maxDevices: maxUsers,
      signalPercent: Math.min(100, Math.max(0, txPower)),
      wifiStandard24g,
      standardFieldSupported,
      enabled,
      channel,
      hidden,
      ssid5g,
      enabled5g,
      channel5g,
      hidden5g,
      viewName24g: primary['ViewName'] ?? null,
      viewName5g: secondary?.['ViewName'] ?? null,
      guest,
    };
  },

  parseMacFilter(macFilterXml: string, wifiXml = ''): MacFilterState {
    const instances = ZteH188aParser.parseXmlInstances(macFilterXml);
    const wifiInstances = wifiXml ? ZteH188aParser.parseXmlInstances(wifiXml) : [];
    const entries: MacFilterEntry[] = [];
    const seenMacs = new Set<string>();

    let mode: MacFilterMode = 'disabled';
    let modeDetected = false;
    let aclViewName: string | null = null;
    let policyField: 'ACLPolicy' | 'FilterMode' | 'Mode' | null = null;
    let controlEnabledField = false;

    const inspectPolicy = (inst: Record<string, string>) => {
      const hasControlFlag =
        inst['MACAddressControlEnabled'] !== undefined ||
        inst['MacFilterEnable'] !== undefined;
      if (hasControlFlag) {
        controlEnabledField = true;
      }

      const rawPolicy =
        inst['ACLPolicy'] !== undefined
          ? { key: 'ACLPolicy' as const, val: inst['ACLPolicy'].trim() }
          : inst['FilterMode'] !== undefined
            ? { key: 'FilterMode' as const, val: inst['FilterMode'].trim() }
            : inst['Mode'] !== undefined
              ? { key: 'Mode' as const, val: inst['Mode'].trim() }
              : null;

      if (rawPolicy) {
        const lower = rawPolicy.val.toLowerCase();
        policyField = policyField ?? rawPolicy.key;
        if (!aclViewName && (inst['ViewName'] || inst['_InstID'])) {
          aclViewName = inst['ViewName'] ?? inst['_InstID'] ?? null;
        }
        if (lower === '2' || lower.includes('white') || lower.includes('allow') || lower.includes('permit')) {
          mode = 'whitelist';
          modeDetected = true;
        } else if (lower === '1' || lower.includes('black') || lower.includes('deny') || lower.includes('ban')) {
          mode = 'blacklist';
          modeDetected = true;
        } else if (lower === '0' || lower.includes('disable') || lower === 'none') {
          mode = 'disabled';
          modeDetected = true;
        }
      }

      if (hasControlFlag) {
        const ctrl = (
          inst['MACAddressControlEnabled'] ??
          inst['MacFilterEnable'] ??
          ''
        ).trim();
        if (ctrl === '0' && modeDetected) {
          mode = 'disabled';
        } else if (ctrl === '1' && !modeDetected) {
          modeDetected = true;
          mode = 'blacklist';
        }
      }
    };

    for (const inst of instances) {
      inspectPolicy(inst);
      const rawMac = (inst['MACAddress'] ?? inst['MacAddr'])?.trim();
      if (!rawMac || !NetworkValidators.isValidMac(rawMac)) continue;
      const norm = NetworkValidators.normalizeMac(rawMac);
      if (seenMacs.has(norm)) continue;
      seenMacs.add(norm);
      entries.push({
        viewName: (inst['ViewName'] ?? inst['_InstID'] ?? '').trim(),
        macAddress: norm,
        enabled: inst['Enable'] !== '0',
        name: (inst['HostName'] ?? inst['Name'] ?? inst['Description'] ?? '').trim(),
        wlanRef: (inst['WlanViewName'] ?? inst['Interface'] ?? inst['SSID'] ?? '').trim(),
      });
    }

    if (!modeDetected) {
      for (const wInst of wifiInstances) {
        if (
          wInst['ACLPolicy'] !== undefined ||
          wInst['MACAddressControlEnabled'] !== undefined
        ) {
          inspectPolicy(wInst);
          if (modeDetected) break;
        }
      }
    }

    if (!modeDetected && entries.some((e) => e.enabled)) {
      mode = 'blacklist';
    }

    return {
      mode,
      modeDetected,
      entries,
      aclViewName,
      policyField,
      controlEnabledField,
    };
  },

  parseBlockedMacs(macFilterXml: string, wifiXml = ''): Set<string> {
    const state = ZteH188aParser.parseMacFilter(macFilterXml, wifiXml);
    const set = new Set<string>();
    if (state.mode !== 'blacklist') {
      // In whitelist or disabled mode, MAC filter entries are NOT blocked devices.
      return set;
    }
    for (const entry of state.entries) {
      if (entry.enabled) {
        set.add(entry.macAddress);
      }
    }
    return set;
  },

  findAllMacFilterViewNames(xml: string, macAddress: string): string[] {
    const target = NetworkValidators.normalizeMac(macAddress);
    const views: string[] = [];
    for (const inst of ZteH188aParser.parseXmlInstances(xml)) {
      const mac = (inst['MACAddress'] ?? inst['MacAddr'])?.trim();
      if (!mac) continue;
      if (NetworkValidators.normalizeMac(mac) === target) {
        const view = inst['ViewName'] ?? inst['_InstID'];
        if (view) views.push(view);
      }
    }
    return views;
  },

  parseConnectedDevices(
    xml: string,
    blockedMacs: Set<string> = new Set(),
  ): ConnectedDevice[] {
    const normalizedBlocked = new Set<string>();
    blockedMacs.forEach((m) =>
      normalizedBlocked.add(NetworkValidators.normalizeMac(m)),
    );
    const seenMacs = new Set<string>();
    const devices: ConnectedDevice[] = [];

    for (const inst of ZteH188aParser.parseXmlInstances(xml)) {
      const rawMac = (inst['MACAddress'] ?? inst['MacAddr'])?.trim();
      if (!rawMac) continue;
      const macUpper = NetworkValidators.normalizeMac(rawMac);
      const isBlocked =
        normalizedBlocked.has(macUpper) || inst['Blocked'] === '1';
      const isOnline = inst['Active'] !== '0';
      if (!isOnline && !isBlocked) continue;
      if (seenMacs.has(macUpper)) continue;
      seenMacs.add(macUpper);

      const ip = inst['IPAddress'] || inst['IpAddr'] || '--';
      const host = inst['HostName']?.trim();
      const name =
        host && host !== '*' ? host : `Device (${macUpper.slice(-5)})`;
      const type = inst['InterfaceType'] || inst['LinkType'] || 'Wi-Fi';
      devices.push({
        name,
        macMasked: ZteH188aParser.maskMac(macUpper),
        ipMasked: ip,
        connectionType: type,
        macAddress: macUpper,
        ipAddress: ip,
        isBlocked,
        isOnline,
      });
    }

    for (const macUpper of normalizedBlocked) {
      if (!seenMacs.has(macUpper)) {
        seenMacs.add(macUpper);
        devices.push({
          name: `جهاز محظور (${macUpper.slice(-5)})`,
          macMasked: ZteH188aParser.maskMac(macUpper),
          ipMasked: '--',
          connectionType: 'MAC Filter',
          macAddress: macUpper,
          ipAddress: '--',
          isBlocked: true,
          isOnline: false,
        });
      }
    }

    return devices;
  },

  parseDns(xml: string): [string, string] {
    const params = ZteH188aParser.parseFlatParams(xml);
    const p = params['DNSServer1'] || params['PrimaryDNS'] || '—';
    const s = params['DNSServer2'] || params['SecondaryDNS'] || '—';
    return [p, s];
  },

  parseDnsViewName(xml: string): string | null {
    return ZteH188aParser.parseXmlInstances(xml)[0]?.['ViewName'] ?? null;
  },

  parseStaticDhcpLeases(xml: string): StaticDhcpLease[] {
    const leases: StaticDhcpLease[] = [];
    for (const inst of ZteH188aParser.parseXmlInstances(xml)) {
      const mac = (inst['MACAddress'] ?? inst['Chaddr'] ?? inst['MacAddr'])?.trim();
      const ip = (inst['IPAddress'] ?? inst['Yiaddr'] ?? inst['IpAddr'])?.trim();
      if (!mac || !ip) continue;
      if (!NetworkValidators.isValidMac(mac) || !NetworkValidators.isValidIpv4(ip)) {
        continue;
      }
      leases.push({
        viewName: inst['ViewName'] ?? inst['_InstID'] ?? '',
        macAddress: NetworkValidators.normalizeMac(mac),
        ipAddress: ip,
        hostName: (inst['HostName'] ?? inst['Name'] ?? '').trim(),
        enabled: (inst['Enable'] ?? '1') !== '0',
      });
    }
    return leases;
  },

  parseWanViewName(xml: string): string | null {
    const instances = ZteH188aParser.parseXmlInstances(xml);
    const match =
      instances.find((it) => Boolean(it['ExternalIPAddress']?.trim())) ??
      instances[0];
    return match?.['ViewName'] ?? null;
  },

  parseUsageRxTxMb(xml: string): [number, number] {
    const params = ZteH188aParser.parseFlatParams(xml);
    const rx = Math.max(0, Number(params['BytesReceived'] ?? 0) || 0);
    const tx = Math.max(0, Number(params['BytesSent'] ?? 0) || 0);
    const rxMb = Math.floor(rx / (1024 * 1024));
    const txMb = Math.floor(tx / (1024 * 1024));
    return [rxMb, txMb];
  },

  formatUptime(totalSeconds: number): string {
    if (!Number.isFinite(totalSeconds) || totalSeconds <= 0) return '--';
    const days = Math.floor(totalSeconds / 86400);
    const hours = Math.floor((totalSeconds % 86400) / 3600);
    const minutes = Math.floor((totalSeconds % 3600) / 60);
    const parts: string[] = [];
    if (days > 0) parts.push(`${days}d`);
    if (hours > 0 || days > 0) parts.push(`${hours}h`);
    parts.push(`${minutes}m`);
    return parts.join(' ');
  },

  maskMac(mac: string): string {
    const parts = mac.split(':');
    if (parts.length === 6) {
      return `${parts[0]}:${parts[1]}:••:••:••:${parts[5]}`;
    }
    return mac;
  },

  maskIp(ip: string): string {
    const parts = ip.split('.');
    if (parts.length === 4) {
      return `${parts[0]}.•••.•••.${parts[3]}`;
    }
    return ip;
  },

  escapeWifiQrField(value: string): string {
    return value.replace(wifiQrSpecialRegex, '\\$1');
  },
};
