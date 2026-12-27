import { RouterClient, RouterResult } from './routerClient';
import {
  NetworkValidators,
  RouterSnapshot,
  RouterStatus,
  WifiUpdate,
} from './routerModels';
import { ZteH188aParser } from './zteH188aParser';

const REQUEST_TIMEOUT_MS = 6000;

/**
 * Browser port of ZteH188aClient.kt for Vodafone ZTE ZXHN H188A
 * (firmware H188A V2.1.1P9N3_VDF).
 *
 * Note: browsers block direct HTTP requests to local LAN IPs (e.g. 192.168.1.1)
 * from HTTPS origins due to mixed-content and CORS policies. When unreachable,
 * clear Arabic error messages explain the limitation.
 */
export class ZteH188aClient implements RouterClient {
  private isLoggedIn = false;

  constructor(
    private readonly gatewayIp: string,
    private readonly username: string,
    private readonly passwordProvider: () => string,
  ) {}

  private get baseUrl(): string {
    return `http://${this.gatewayIp.trim()}`;
  }

  private assertSupportedGateway(): void {
    if (!NetworkValidators.isSupportedGatewayIp(this.gatewayIp)) {
      throw new Error(
        'عنوان الراوتر غير مدعوم. اختر عنوانًا من العناوين المتاحة في الإعدادات.',
      );
    }
  }

  async snapshot(): Promise<RouterSnapshot> {
    this.assertSupportedGateway();
    await this.ensureLoggedIn();

    const devXml = await this.fetchMenuData('status_dev_info_t.lua');
    const dslXml = await this.fetchMenuData('dsl_status_t.lua');
    const wifiXml = await this.fetchMenuData('wlan_basic_adconf_t.lua');
    const devListXml = await this.fetchMenuData('home_lan_devices_t.lua');
    const dhcpXml = await this.fetchMenuData('lan_dhcp_t.lua');
    const wanXml = await this.fetchMenuData('status_wan_info_t.lua');
    let macFilterXml = '';
    try {
      macFilterXml = await this.fetchMenuData('wlan_mac_filter_t.lua');
    } catch {
      macFilterXml = '';
    }

    const status = ZteH188aParser.parseStatus(
      `${devXml}\n${wanXml}`,
      this.gatewayIp,
    );
    const dsl = ZteH188aParser.parseDslInfo(dslXml);
    const wifi = ZteH188aParser.parseWifiSettings(wifiXml);
    const blockedMacs = ZteH188aParser.parseBlockedMacs(macFilterXml);
    const devices = ZteH188aParser.parseConnectedDevices(
      devListXml,
      blockedMacs,
    );
    const [primaryDns, secondaryDns] = ZteH188aParser.parseDns(dhcpXml);
    const [rxMb, txMb] = ZteH188aParser.parseUsageRxTxMb(wanXml);

    return {
      status,
      wifi,
      devices,
      dsl,
      primaryDns,
      secondaryDns,
      usageTodayMb: rxMb + txMb,
      isMockData: false,
      rxMb,
      txMb,
      capturedAtMs: Date.now(),
    };
  }

  async testConnection(): Promise<RouterResult<RouterStatus>> {
    try {
      this.assertSupportedGateway();
      this.isLoggedIn = false;
      await this.ensureLoggedIn();
      const devXml = await this.fetchMenuData('status_dev_info_t.lua');
      let wanXml = '';
      try {
        wanXml = await this.fetchMenuData('status_wan_info_t.lua');
      } catch {
        wanXml = '';
      }
      return {
        ok: true,
        value: ZteH188aParser.parseStatus(
          `${devXml}\n${wanXml}`,
          this.gatewayIp,
        ),
      };
    } catch (err) {
      return { ok: false, error: formatBrowserLanError(err) };
    }
  }

  async updateWifi(update: WifiUpdate): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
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
      const cleanSsid5g = update.ssid5g?.trim() || null;
      if (cleanSsid5g && !NetworkValidators.isValidSsid(cleanSsid5g)) {
        return {
          ok: false,
          error: 'اسم شبكة 5G يجب أن يكون بين 1 و32 بايت UTF-8.',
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

      await this.ensureLoggedIn();
      let currentWifiXml = '';
      try {
        currentWifiXml = await this.fetchMenuData('wlan_basic_adconf_t.lua');
      } catch {
        currentWifiXml = '';
      }
      const currentWifi = ZteH188aParser.parseWifiSettings(currentWifiXml);

      const fields24g: Record<string, string> = {
        IF_ACTION: 'Apply',
        Enable: update.enabled ? '1' : '0',
        ESSID: cleanSsid,
        MaxUserNum: String(Math.min(64, Math.max(1, update.maxDevices))),
        TxPower: String(Math.min(100, Math.max(20, update.signalPercent))),
        ESSIDHideEnable: update.hidden ? '1' : '0',
        Channel:
          update.channel.toLowerCase() === 'auto' ? '0' : update.channel,
        RateLimit: String(update.speedLimitMbps ?? 0),
      };
      if (currentWifi.viewName24g) {
        fields24g.ViewName = currentWifi.viewName24g;
      }
      if (update.password) {
        fields24g.KeyPassphrase = update.password;
      }
      await this.postMenuDataWithRetry('wlan_basic_adconf_t.lua', fields24g);

      if (cleanSsid5g && currentWifi.viewName5g) {
        const fields5g: Record<string, string> = {
          IF_ACTION: 'Apply',
          ViewName: currentWifi.viewName5g,
          Enable: update.enabled5g ? '1' : '0',
          ESSID: cleanSsid5g,
          MaxUserNum: String(Math.min(64, Math.max(1, update.maxDevices))),
          TxPower: String(Math.min(100, Math.max(20, update.signalPercent))),
          ESSIDHideEnable: update.hidden5g ? '1' : '0',
          Channel:
            update.channel5g.toLowerCase() === 'auto'
              ? '0'
              : update.channel5g,
          RateLimit: String(update.speedLimitMbps ?? 0),
        };
        if (update.password5g) {
          fields5g.KeyPassphrase = update.password5g;
        }
        await this.postMenuDataWithRetry('wlan_basic_adconf_t.lua', fields5g);
      }

      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatBrowserLanError(err) };
    }
  }

  async updateDns(
    primary: string,
    secondary: string,
  ): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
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
      await this.ensureLoggedIn();
      let currentDhcpXml = '';
      try {
        currentDhcpXml = await this.fetchMenuData('lan_dhcp_t.lua');
      } catch {
        currentDhcpXml = '';
      }
      const fields: Record<string, string> = {
        IF_ACTION: 'Apply',
        DNSServer1: p,
        DNSServer2: s,
      };
      const viewName = ZteH188aParser.parseDnsViewName(currentDhcpXml);
      if (viewName) fields.ViewName = viewName;
      await this.postMenuDataWithRetry('lan_dhcp_t.lua', fields);
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatBrowserLanError(err) };
    }
  }

  async setDeviceBlocked(
    macAddress: string,
    blocked: boolean,
  ): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
      if (!NetworkValidators.isValidMac(macAddress)) {
        return {
          ok: false,
          error: 'صيغة MAC Address غير صالحة (مثال: AA:BB:CC:DD:EE:FF).',
        };
      }
      const normalizedMac = NetworkValidators.normalizeMac(macAddress);
      await this.ensureLoggedIn();
      let macFilterXml = '';
      try {
        macFilterXml = await this.fetchMenuData('wlan_mac_filter_t.lua');
      } catch {
        macFilterXml = '';
      }
      const existingViews = ZteH188aParser.findAllMacFilterViewNames(
        macFilterXml,
        normalizedMac,
      );
      if (blocked) {
        const fields: Record<string, string> = {
          IF_ACTION: 'Apply',
          MACAddress: normalizedMac,
          Enable: '1',
        };
        if (existingViews[0]) {
          fields.ViewName = existingViews[0];
          fields._InstID = existingViews[0];
        }
        await this.postMenuDataWithRetry('wlan_mac_filter_t.lua', fields);
      } else if (existingViews.length > 0) {
        for (const viewName of existingViews) {
          await this.postMenuDataWithRetry('wlan_mac_filter_t.lua', {
            IF_ACTION: 'Delete',
            MACAddress: normalizedMac,
            Enable: '0',
            ViewName: viewName,
            _InstID: viewName,
          });
        }
      }
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatBrowserLanError(err) };
    }
  }

  async reconnectWan(): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
      await this.ensureLoggedIn();
      let wanXml = '';
      try {
        wanXml = await this.fetchMenuData('status_wan_info_t.lua');
      } catch {
        wanXml = '';
      }
      const fields: Record<string, string> = { IF_ACTION: 'Restart' };
      const viewName = ZteH188aParser.parseWanViewName(wanXml);
      if (viewName) fields.ViewName = viewName;
      try {
        await this.postMenuDataWithRetry('status_wan_info_t.lua', fields);
      } catch {
        const fallback: Record<string, string> = { IF_ACTION: 'Restart' };
        if (viewName) fallback.ViewName = viewName;
        await this.postMenuDataWithRetry('internet_wan_ppp_t.lua', fallback);
      }
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatBrowserLanError(err) };
    }
  }

  async reboot(): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
      await this.ensureLoggedIn();
      await this.postMenuDataWithRetry('mgr_dev_reboot_t.lua', {
        IF_ACTION: 'Reboot',
      });
      this.isLoggedIn = false;
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatBrowserLanError(err) };
    }
  }

  private async ensureLoggedIn(): Promise<void> {
    if (this.isLoggedIn) return;
    const password = this.passwordProvider();
    if (!password.trim()) {
      throw new Error('لم يتم إدخال كلمة سر الراوتر في الإعدادات.');
    }

    const entryBody = await this.httpGet('/?_type=loginData&_tag=login_entry');
    let loginToken = ZteH188aParser.extractToken(entryBody);
    if (!loginToken) {
      const rootBody = await this.httpGet('/');
      loginToken = ZteH188aParser.extractToken(rootBody);
    }

    const hashedPassword = loginToken
      ? await ZteH188aParser.sha256Hex(password + loginToken)
      : password;

    const params: Record<string, string> = {
      action: 'login',
      Username: this.username.trim(),
      Password: hashedPassword,
    };
    if (loginToken) {
      params.Frm_Logintoken = loginToken;
    }

    const loginResp = await this.httpPost(
      '/?_type=loginData&_tag=login_entry',
      params,
    );
    const result = ZteH188aParser.parseLoginResult(loginResp);
    if (result.kind === 'success') {
      this.isLoggedIn = true;
      return;
    }
    this.isLoggedIn = false;
    if (result.kind === 'invalid_credentials') {
      throw new Error('بيانات تسجيل الدخول للراوتر غير صحيحة.');
    }
    if (result.kind === 'locked') {
      throw new Error(
        'الراوتر مقفل مؤقتًا بسبب محاولات دخول متكررة. انتظر قليلًا.',
      );
    }
    throw new Error(`تعذر تسجيل الدخول: ${result.message}`);
  }

  private async fetchMenuData(tag: string): Promise<string> {
    const body = await this.httpGet(
      `/?_type=menuData&_tag=${encodeURIComponent(tag)}&_=${Date.now()}`,
    );
    if (/login_entry/i.test(body) && !body.includes('<ParaName>')) {
      this.isLoggedIn = false;
      await this.ensureLoggedIn();
      return this.httpGet(
        `/?_type=menuData&_tag=${encodeURIComponent(tag)}&_=${Date.now()}`,
      );
    }
    return body;
  }

  private async fetchSessionToken(tag: string): Promise<string | null> {
    const pageBody = await this.httpGet(
      `/?_type=menuView&_tag=${encodeURIComponent(tag)}`,
    );
    return ZteH188aParser.extractToken(pageBody);
  }

  private async postMenuDataWithRetry(
    tag: string,
    fields: Record<string, string>,
  ): Promise<string> {
    const token = await this.fetchSessionToken(tag);
    if (token) fields._sessionTmpToken = token;
    const response = await this.httpPost(
      `/?_type=menuData&_tag=${encodeURIComponent(tag)}`,
      fields,
    );
    const result = ZteH188aParser.parseActionResult(response);
    if (result.kind === 'success') return response;
    if (result.kind === 'session_expired') {
      this.isLoggedIn = false;
      await this.ensureLoggedIn();
      const retryToken = await this.fetchSessionToken(tag);
      if (retryToken) fields._sessionTmpToken = retryToken;
      const retryResp = await this.httpPost(
        `/?_type=menuData&_tag=${encodeURIComponent(tag)}`,
        fields,
      );
      const retryResult = ZteH188aParser.parseActionResult(retryResp);
      if (retryResult.kind === 'success') return retryResp;
      if (retryResult.kind === 'session_expired') {
        throw new Error('انتهت جلسة الراوتر. حاول مرة أخرى.');
      }
      throw new Error(`رفض الراوتر التعديل: ${retryResult.message}`);
    }
    throw new Error(`رفض الراوتر التعديل: ${result.message}`);
  }

  private async httpGet(path: string): Promise<string> {
    const controller = new AbortController();
    const timer = window.setTimeout(
      () => controller.abort(),
      REQUEST_TIMEOUT_MS,
    );
    try {
      const resp = await fetch(`${this.baseUrl}${path}`, {
        method: 'GET',
        credentials: 'include',
        redirect: 'manual',
        signal: controller.signal,
        headers: {
          Accept: 'application/xml, text/html, */*',
        },
      });
      if (resp.status >= 400) {
        throw new Error(`استجابة غير متوقعة من الراوتر (HTTP ${resp.status})`);
      }
      return await resp.text();
    } finally {
      window.clearTimeout(timer);
    }
  }

  private async httpPost(
    path: string,
    form: Record<string, string>,
  ): Promise<string> {
    const controller = new AbortController();
    const timer = window.setTimeout(
      () => controller.abort(),
      REQUEST_TIMEOUT_MS,
    );
    try {
      const body = new URLSearchParams(form).toString();
      const resp = await fetch(`${this.baseUrl}${path}`, {
        method: 'POST',
        credentials: 'include',
        redirect: 'manual',
        signal: controller.signal,
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8',
          'X-Requested-With': 'XMLHttpRequest',
        },
        body,
      });
      if (resp.status >= 400) {
        throw new Error(`استجابة غير متوقعة من الراوتر (HTTP ${resp.status})`);
      }
      return await resp.text();
    } finally {
      window.clearTimeout(timer);
    }
  }
}

function formatBrowserLanError(err: unknown): string {
  if (err instanceof DOMException && err.name === 'AbortError') {
    return 'انتهت مهلة الاتصال بالراوتر. تأكد من اتصالك بشبكة الواي فاي الخاصة بالراوتر.';
  }
  if (err instanceof TypeError) {
    return 'تعذر الوصول إلى الراوتر مباشرة من المتصفح بسبب قيود الأمان (CORS / HTTPS Mixed Content). يمكنك استخدام وضع المعاينة التجريبي أو تشغيل الواجهة محليًا عبر بروكسي LAN.';
  }
  if (err instanceof Error && err.message) {
    return err.message;
  }
  return 'تعذر الاتصال بالراوتر.';
}
