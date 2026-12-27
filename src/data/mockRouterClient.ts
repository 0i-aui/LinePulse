import { RouterClient, RouterResult } from './routerClient';
import {
  NetworkValidators,
  RouterSnapshot,
  RouterStatus,
  WifiUpdate,
} from './routerModels';
import { ZteH188aParser } from './zteH188aParser';

/**
 * Stateful in-memory preview client matching MockRouterClient.kt so every
 * dashboard view and control works without a physical router.
 */
export class MockRouterClient implements RouterClient {
  private state: RouterSnapshot = {
    status: {
      model: 'ZTE ZXHN H188A',
      firmware: 'H188A V2.1.1P9N3_VDF',
      connectionState: 'وضع المعاينة التجريبي (Demo)',
      uptime: '3d 14h 22m',
      serialNumber: 'ZTE••••••••001',
      wanIpMasked: '197.•••.•••.42',
      wanIp: '197.102.44.42',
    },
    wifi: {
      ssid: 'Vodafone-Home-Demo',
      band: '2.4 GHz + 5 GHz',
      maxDevices: 32,
      signalPercent: 100,
      speedLimitMbps: null,
      enabled: true,
      channel: 'Auto',
      hidden: false,
      ssid5g: 'Vodafone-Home-5G-Demo',
      enabled5g: true,
      channel5g: 'Auto',
      hidden5g: false,
    },
    devices: [
      {
        name: 'Android Phone',
        macMasked: 'AA:BB:••:••:••:01',
        ipMasked: '192.168.1.12',
        connectionType: 'Wi-Fi 5G',
        macAddress: 'AA:BB:00:00:00:01',
        ipAddress: '192.168.1.12',
        isBlocked: false,
        isOnline: true,
      },
      {
        name: 'Work Laptop',
        macMasked: 'AA:BB:••:••:••:02',
        ipMasked: '192.168.1.18',
        connectionType: 'Wi-Fi 2.4G',
        macAddress: 'AA:BB:00:00:00:02',
        ipAddress: '192.168.1.18',
        isBlocked: false,
        isOnline: true,
      },
      {
        name: 'Smart TV',
        macMasked: 'AA:BB:••:••:••:03',
        ipMasked: '192.168.1.25',
        connectionType: 'LAN 1',
        macAddress: 'AA:BB:00:00:00:03',
        ipAddress: '192.168.1.25',
        isBlocked: false,
        isOnline: true,
      },
      {
        name: 'PlayStation 5',
        macMasked: 'AA:BB:••:••:••:04',
        ipMasked: '192.168.1.34',
        connectionType: 'Wi-Fi 5G',
        macAddress: 'AA:BB:00:00:00:04',
        ipAddress: '192.168.1.34',
        isBlocked: false,
        isOnline: true,
      },
    ],
    dsl: {
      lineStatus: 'Showtime (Up)',
      downstreamMbps: 32.4,
      upstreamMbps: 4.8,
      attenuationDb: 11.2,
      noiseMarginDb: 14.6,
      maxDownstreamMbps: 48.0,
      maxUpstreamMbps: 8.2,
      modulation: 'VDSL2 (17a)',
      upstreamAttenuationDb: 8.4,
      upstreamNoiseMarginDb: 15.1,
      crcErrors: 2,
      fecErrors: 18,
    },
    primaryDns: '1.1.1.1',
    secondaryDns: '1.0.0.1',
    usageTodayMb: 4280,
    isMockData: true,
    rxMb: 3810,
    txMb: 470,
    capturedAtMs: Date.now(),
  };

  async snapshot(): Promise<RouterSnapshot> {
    return {
      ...this.state,
      status: { ...this.state.status },
      wifi: { ...this.state.wifi },
      dsl: { ...this.state.dsl },
      devices: this.state.devices.map((d) => ({ ...d })),
      capturedAtMs: Date.now(),
    };
  }

  async testConnection(): Promise<RouterResult<RouterStatus>> {
    return { ok: true, value: { ...this.state.status } };
  }

  async updateWifi(update: WifiUpdate): Promise<RouterResult<void>> {
    const cleanSsid = update.ssid.trim();
    if (!NetworkValidators.isValidSsid(cleanSsid)) {
      return {
        ok: false,
        error: 'اسم الشبكة يجب أن يكون بين 1 و32 بايت UTF-8.',
      };
    }
    if (
      update.password &&
      !NetworkValidators.isValidWifiPassword(update.password)
    ) {
      return {
        ok: false,
        error: 'كلمة سر الواي فاي يجب أن تكون بين 8 و63 حرفًا.',
      };
    }
    if (
      update.password5g &&
      !NetworkValidators.isValidWifiPassword(update.password5g)
    ) {
      return {
        ok: false,
        error: 'كلمة سر شبكة 5G يجب أن تكون بين 8 و63 حرفًا.',
      };
    }
    const cleanSsid5g = update.ssid5g?.trim() || null;
    if (cleanSsid5g && !NetworkValidators.isValidSsid(cleanSsid5g)) {
      return {
        ok: false,
        error: 'اسم شبكة 5G يجب أن يكون بين 1 و32 بايت UTF-8.',
      };
    }

    this.state = {
      ...this.state,
      wifi: {
        ...this.state.wifi,
        ssid: cleanSsid,
        maxDevices: Math.min(64, Math.max(1, update.maxDevices)),
        speedLimitMbps: update.speedLimitMbps,
        enabled: update.enabled,
        signalPercent: Math.min(100, Math.max(20, update.signalPercent)),
        channel: update.channel,
        hidden: update.hidden,
        ssid5g: cleanSsid5g ?? this.state.wifi.ssid5g,
        enabled5g: update.enabled5g,
        channel5g: update.channel5g,
        hidden5g: update.hidden5g,
      },
    };
    return { ok: true, value: undefined };
  }

  async updateDns(
    primary: string,
    secondary: string,
  ): Promise<RouterResult<void>> {
    const p = primary.trim();
    const s = secondary.trim();
    if (
      !NetworkValidators.isValidIpv4(p) ||
      (s && !NetworkValidators.isValidIpv4(s))
    ) {
      return {
        ok: false,
        error: 'عنوان DNS غير صالح. استخدم صيغة IPv4 مثل 1.1.1.1',
      };
    }
    this.state = {
      ...this.state,
      primaryDns: p,
      secondaryDns: s || '—',
    };
    return { ok: true, value: undefined };
  }

  async setDeviceBlocked(
    macAddress: string,
    blocked: boolean,
  ): Promise<RouterResult<void>> {
    if (!NetworkValidators.isValidMac(macAddress)) {
      return {
        ok: false,
        error: 'صيغة MAC Address غير صالحة (مثال: AA:BB:CC:DD:EE:FF).',
      };
    }
    const normalized = NetworkValidators.normalizeMac(macAddress);
    const exists = this.state.devices.some(
      (d) =>
        d.macAddress.toUpperCase() === normalized ||
        d.macMasked.toUpperCase() === macAddress.trim().toUpperCase(),
    );

    const updatedDevices = exists
      ? this.state.devices.map((dev) =>
          dev.macAddress.toUpperCase() === normalized ||
          dev.macMasked.toUpperCase() === macAddress.trim().toUpperCase()
            ? { ...dev, isBlocked: blocked }
            : dev,
        )
      : blocked
        ? [
            ...this.state.devices,
            {
              name: `جهاز محظور (${normalized.slice(-5)})`,
              macMasked: ZteH188aParser.maskMac(normalized),
              ipMasked: '--',
              connectionType: 'MAC Filter',
              macAddress: normalized,
              ipAddress: '--',
              isBlocked: true,
              isOnline: false,
            },
          ]
        : this.state.devices;

    this.state = { ...this.state, devices: updatedDevices };
    return { ok: true, value: undefined };
  }

  async reconnectWan(): Promise<RouterResult<void>> {
    const lastOctet =
      parseInt(this.state.status.wanIp.split('.').pop() ?? '42', 10) || 42;
    const nextOctet = (lastOctet % 200) + 10;
    const newIp = `197.102.44.${nextOctet}`;
    this.state = {
      ...this.state,
      status: {
        ...this.state.status,
        wanIp: newIp,
        wanIpMasked: ZteH188aParser.maskIp(newIp),
      },
    };
    return { ok: true, value: undefined };
  }

  async reboot(): Promise<RouterResult<void>> {
    return { ok: true, value: undefined };
  }
}
