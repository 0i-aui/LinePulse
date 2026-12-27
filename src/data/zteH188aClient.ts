import { RouterClient, RouterResult } from './routerClient';
import {
  GuestWifiUpdate,
  MacFilterMode,
  NetworkValidators,
  RouterSnapshot,
  RouterStatus,
  WifiUpdate,
} from './routerModels';
import { ZteH188aParser } from './zteH188aParser';

interface ProxyResponse {
  status: number;
  body: string;
  sessionToken?: string;
  hasCookies?: boolean;
  error?: string;
}

const SAFE_VIEW_NAME_RE = /^[A-Za-z0-9._:-]{1,64}$/;

function sanitizeViewName(value?: string): string | null {
  const trimmed = value?.trim() ?? '';
  return SAFE_VIEW_NAME_RE.test(trimmed) ? trimmed : null;
}

/**
 * Real HTTP client for Vodafone ZTE ZXHN H188A (H188A V2.1.1P9N3_VDF).
 *
 * All requests go through the local Express proxy (`/api/router/request`)
 * which enforces strict gateway IP and Lua endpoint allowlists and holds
 * upstream router cookies strictly in memory.
 */
export class ZteH188aClient implements RouterClient {
  private isLoggedIn = false;
  private sessionToken: string | null = null;

  constructor(
    private readonly gatewayIp: string,
    private readonly username: string,
    private readonly passwordProvider: () => string,
  ) {}

  private assertSupportedGateway(): void {
    if (!NetworkValidators.isSupportedGatewayIp(this.gatewayIp)) {
      throw new Error(
        'عنوان الراوتر غير مدعوم. اختر عنوانًا من العناوين المتاحة في الإعدادات.',
      );
    }
  }

  async logout(): Promise<void> {
    if (!this.sessionToken) return;
    try {
      await fetch('/api/router/logout', {
        method: 'POST',
        headers: { Authorization: `Bearer ${this.sessionToken}` },
      });
    } catch {
      // Ignore network errors on logout
    } finally {
      this.sessionToken = null;
      this.isLoggedIn = false;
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
    const macFilter = ZteH188aParser.parseMacFilter(macFilterXml, wifiXml);
    const blockedMacs = ZteH188aParser.parseBlockedMacs(macFilterXml, wifiXml);
    const devices = ZteH188aParser.parseConnectedDevices(
      devListXml,
      blockedMacs,
    );
    const [primaryDns, secondaryDns] = ZteH188aParser.parseDns(dhcpXml);
    const [rxMb, txMb] = ZteH188aParser.parseUsageRxTxMb(wanXml);
    const staticDhcpLeases = ZteH188aParser.parseStaticDhcpLeases(dhcpXml);

    return {
      status,
      wifi,
      devices,
      dsl,
      primaryDns,
      secondaryDns,
      usageTodayMb: rxMb + txMb,
      rxMb,
      txMb,
      capturedAtMs: Date.now(),
      staticDhcpLeases,
      macFilter,
    };
  }

  async testConnection(): Promise<RouterResult<RouterStatus>> {
    try {
      this.assertSupportedGateway();
      this.isLoggedIn = false;
      await this.ensureLoggedIn(true);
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
      return { ok: false, error: formatError(err) };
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
      };
      if (
        currentWifi.standardFieldSupported ||
        update.wifiStandard24g !== 'b,g,n'
      ) {
        fields24g.Standard = update.wifiStandard24g;
      }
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
        };
        if (update.password5g) {
          fields5g.KeyPassphrase = update.password5g;
        }
        await this.postMenuDataWithRetry('wlan_basic_adconf_t.lua', fields5g);
      }

      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatError(err) };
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
      return { ok: false, error: formatError(err) };
    }
  }

  async updateGuestWifi(update: GuestWifiUpdate): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
      const cleanSsid = update.ssid.trim();
      if (!NetworkValidators.isValidSsid(cleanSsid)) {
        return {
          ok: false,
          error: 'اسم شبكة الضيوف يجب أن يكون بين 1 و32 بايت UTF-8.',
        };
      }
      if (
        update.password &&
        !NetworkValidators.isValidWifiPassword(update.password)
      ) {
        return {
          ok: false,
          error: 'كلمة سر شبكة الضيوف يجب أن تكون بين 8 و63 حرفًا.',
        };
      }
      await this.ensureLoggedIn();
      const currentWifiXml = await this.fetchMenuData('wlan_basic_adconf_t.lua');
      const currentWifi = ZteH188aParser.parseWifiSettings(currentWifiXml);
      if (!currentWifi.guest?.viewName) {
        return {
          ok: false,
          error: 'فيرموير هذا الراوتر لا يوفّر واجهة شبكة ضيوف ثانوية عبر API.',
        };
      }
      const fields: Record<string, string> = {
        IF_ACTION: 'Apply',
        ViewName: currentWifi.guest.viewName,
        Enable: update.enabled ? '1' : '0',
        ESSID: cleanSsid,
        MaxUserNum: String(Math.min(32, Math.max(1, update.maxDevices))),
        ESSIDHideEnable: update.hidden ? '1' : '0',
      };
      if (update.password) {
        fields.KeyPassphrase = update.password;
      }
      await this.postMenuDataWithRetry('wlan_basic_adconf_t.lua', fields);
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatError(err) };
    }
  }

  async setPrimaryWifiEnabled(enabled: boolean): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
      await this.ensureLoggedIn();
      const currentWifiXml = await this.fetchMenuData('wlan_basic_adconf_t.lua');
      const currentWifi = ZteH188aParser.parseWifiSettings(currentWifiXml);
      const fields: Record<string, string> = {
        IF_ACTION: 'Apply',
        Enable: enabled ? '1' : '0',
      };
      if (currentWifi.viewName24g) fields.ViewName = currentWifi.viewName24g;
      await this.postMenuDataWithRetry('wlan_basic_adconf_t.lua', fields);
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatError(err) };
    }
  }

  async upsertStaticDhcpLease(
    macAddress: string,
    ipAddress: string,
    hostName: string,
    viewName?: string,
  ): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
      if (!NetworkValidators.isValidMac(macAddress)) {
        return { ok: false, error: 'صيغة MAC Address غير صالحة.' };
      }
      if (!NetworkValidators.isValidIpv4(ipAddress)) {
        return { ok: false, error: 'صيغة عنوان IPv4 غير صالحة.' };
      }
      await this.ensureLoggedIn();
      const fields: Record<string, string> = {
        IF_ACTION: 'Apply',
        MACAddress: NetworkValidators.normalizeMac(macAddress),
        IPAddress: ipAddress.trim(),
        Enable: '1',
      };
      if (hostName.trim()) {
        fields.HostName = hostName.trim().slice(0, 32);
      }
      const cleanViewName = sanitizeViewName(viewName);
      if (cleanViewName) {
        fields.ViewName = cleanViewName;
        fields._InstID = cleanViewName;
      }
      await this.postMenuDataWithRetry('lan_dhcp_t.lua', fields);
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatError(err) };
    }
  }

  async deleteStaticDhcpLease(viewName: string): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
      const cleanViewName = sanitizeViewName(viewName);
      if (!cleanViewName) {
        return { ok: false, error: 'تعذر تحديد السجل المطلوب حذفه.' };
      }
      await this.ensureLoggedIn();
      await this.postMenuDataWithRetry('lan_dhcp_t.lua', {
        IF_ACTION: 'Delete',
        ViewName: cleanViewName,
        _InstID: cleanViewName,
      });
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatError(err) };
    }
  }

  async setMacFilterMode(mode: MacFilterMode): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
      await this.ensureLoggedIn();

      let macFilterXml = '';
      let wifiXml = '';
      try {
        macFilterXml = await this.fetchMenuData('wlan_mac_filter_t.lua');
      } catch {
        macFilterXml = '';
      }
      try {
        wifiXml = await this.fetchMenuData('wlan_basic_adconf_t.lua');
      } catch {
        wifiXml = '';
      }

      const state = ZteH188aParser.parseMacFilter(macFilterXml, wifiXml);
      const wifi = ZteH188aParser.parseWifiSettings(wifiXml);
      const policyVal =
        mode === 'whitelist' ? '2' : mode === 'blacklist' ? '1' : '0';
      const controlVal = mode === 'disabled' ? '0' : '1';
      const policyKey = state.policyField ?? 'ACLPolicy';

      let applied = false;
      let lastError = 'فيرموير هذا الراوتر لا يقبل تغيير وضع تصفية MAC عبر الواجهة البرمجية.';

      // Check whether wlan_mac_filter_t.lua itself exposes the policy field
      const macFilterHasPolicy =
        /ACLPolicy|FilterMode|<ParaName>\s*Mode\s*<\/ParaName>/i.test(
          macFilterXml,
        );
      if (macFilterHasPolicy || !wifi.viewName24g) {
        const fields: Record<string, string> = {
          IF_ACTION: 'Apply',
          [policyKey]: policyVal,
        };
        if (state.controlEnabledField) {
          fields.MACAddressControlEnabled = controlVal;
        }
        if (state.aclViewName) {
          fields.ViewName = state.aclViewName;
          fields._InstID = state.aclViewName;
        }
        try {
          await this.postMenuDataWithRetry('wlan_mac_filter_t.lua', fields);
          applied = true;
        } catch (err) {
          lastError = formatError(err);
        }
      }

      // Also apply to WLAN configuration table when the firmware stores ACLPolicy on WLANCfg
      const wifiHasPolicy = /ACLPolicy|MACAddressControlEnabled/i.test(wifiXml);
      if ((wifiHasPolicy || !applied) && wifi.viewName24g) {
        const targetViews = [wifi.viewName24g];
        if (wifi.viewName5g) targetViews.push(wifi.viewName5g);
        let wifiAppliedCount = 0;
        for (const viewName of targetViews) {
          const wFields: Record<string, string> = {
            IF_ACTION: 'Apply',
            ViewName: viewName,
            ACLPolicy: policyVal,
            MACAddressControlEnabled: controlVal,
          };
          try {
            await this.postMenuDataWithRetry('wlan_basic_adconf_t.lua', wFields);
            wifiAppliedCount++;
          } catch (err) {
            lastError = formatError(err);
          }
        }
        if (wifiAppliedCount > 0) {
          applied = true;
        }
      }

      if (!applied) {
        return { ok: false, error: lastError };
      }

      // Verify state was persisted by re-reading once
      try {
        const verifyMacXml = await this.fetchMenuData('wlan_mac_filter_t.lua');
        const verifyWifiXml = await this.fetchMenuData('wlan_basic_adconf_t.lua');
        const verified = ZteH188aParser.parseMacFilter(
          verifyMacXml,
          verifyWifiXml,
        );
        if (verified.modeDetected && verified.mode !== mode) {
          return {
            ok: false,
            error:
              'أرسل الراوتر استجابة نجاح لكنه لم يغيّر وضع ACLPolicy فعليًا. تأكد من صلاحية حساب الأدمن أو غيّر الوضع من صفحة الراوتر.',
          };
        }
      } catch {
        // Ignore verification read failure if write succeeded
      }

      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatError(err) };
    }
  }

  async addMacFilterEntry(
    macAddress: string,
    name = '',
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
      const fields: Record<string, string> = {
        IF_ACTION: 'Apply',
        MACAddress: normalizedMac,
        Enable: '1',
      };
      const cleanName = name.trim().slice(0, 32);
      if (cleanName) {
        fields.Name = cleanName;
        fields.HostName = cleanName;
      }
      const firstExistingView = sanitizeViewName(existingViews[0]);
      if (firstExistingView) {
        fields.ViewName = firstExistingView;
        fields._InstID = firstExistingView;
      }
      await this.postMenuDataWithRetry('wlan_mac_filter_t.lua', fields);
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatError(err) };
    }
  }

  async removeMacFilterEntry(
    macAddress: string,
    viewName?: string,
  ): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
      if (!NetworkValidators.isValidMac(macAddress)) {
        return { ok: false, error: 'صيغة MAC Address غير صالحة.' };
      }
      const normalizedMac = NetworkValidators.normalizeMac(macAddress);
      await this.ensureLoggedIn();
      let views: string[] = [];
      if (viewName?.trim()) {
        const cleanView = sanitizeViewName(viewName);
        if (!cleanView) {
          return { ok: false, error: 'معرّف السجل غير صالح.' };
        }
        views = [cleanView];
      } else {
        let macFilterXml = '';
        try {
          macFilterXml = await this.fetchMenuData('wlan_mac_filter_t.lua');
        } catch {
          macFilterXml = '';
        }
        views = ZteH188aParser.findAllMacFilterViewNames(
          macFilterXml,
          normalizedMac,
        )
          .map((v) => sanitizeViewName(v))
          .filter((v): v is string => v !== null);
      }
      if (views.length === 0) {
        return {
          ok: false,
          error: 'لم يتم العثور على هذا العنوان في قائمة MAC Filter بالراوتر.',
        };
      }
      for (const v of views) {
        await this.postMenuDataWithRetry('wlan_mac_filter_t.lua', {
          IF_ACTION: 'Delete',
          MACAddress: normalizedMac,
          Enable: '0',
          ViewName: v,
          _InstID: v,
        });
      }
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatError(err) };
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
      let wifiXml = '';
      try {
        macFilterXml = await this.fetchMenuData('wlan_mac_filter_t.lua');
      } catch {
        macFilterXml = '';
      }
      try {
        wifiXml = await this.fetchMenuData('wlan_basic_adconf_t.lua');
      } catch {
        wifiXml = '';
      }
      const state = ZteH188aParser.parseMacFilter(macFilterXml, wifiXml);
      if (state.mode === 'whitelist') {
        return {
          ok: false,
          error:
            'الراوتر حاليًا على وضع القائمة البيضاء (المسموح فقط). أزل الجهاز من القائمة المسموحة أو بدّل الوضع إلى قائمة الحظر.',
        };
      }
      if (blocked) {
        if (state.mode === 'disabled') {
          await this.setMacFilterMode('blacklist');
        }
        return this.addMacFilterEntry(normalizedMac);
      }
      return this.removeMacFilterEntry(normalizedMac);
    } catch (err) {
      return { ok: false, error: formatError(err) };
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
      return { ok: false, error: formatError(err) };
    }
  }

  async reboot(): Promise<RouterResult<void>> {
    try {
      this.assertSupportedGateway();
      await this.ensureLoggedIn();
      await this.postMenuDataWithRetry('mgr_dev_reboot_t.lua', {
        IF_ACTION: 'Reboot',
      });
      await this.logout();
      return { ok: true, value: undefined };
    } catch (err) {
      return { ok: false, error: formatError(err) };
    }
  }

  private async ensureLoggedIn(resetSession = false): Promise<void> {
    if (this.isLoggedIn && !resetSession) return;
    const password = this.passwordProvider();
    if (!password.trim()) {
      throw new Error('أدخل كلمة سر الراوتر أولًا للاتصال بالراوتر الحقيقي.');
    }

    const entryBody = await this.proxyRequest(
      'GET',
      'loginData',
      'login_entry',
      undefined,
      resetSession,
    );
    let loginToken = ZteH188aParser.extractToken(entryBody);
    if (!loginToken) {
      const rootBody = await this.proxyRequest('GET', 'root', '');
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

    const loginResp = await this.proxyRequest(
      'POST',
      'loginData',
      'login_entry',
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
    const body = await this.proxyRequest('GET', 'menuData', tag);
    if (/login_entry/i.test(body) && !body.includes('<ParaName>')) {
      this.isLoggedIn = false;
      await this.ensureLoggedIn(true);
      return this.proxyRequest('GET', 'menuData', tag);
    }
    return body;
  }

  private async fetchSessionToken(tag: string): Promise<string | null> {
    const pageBody = await this.proxyRequest('GET', 'menuView', tag);
    return ZteH188aParser.extractToken(pageBody);
  }

  private async postMenuDataWithRetry(
    tag: string,
    fields: Record<string, string>,
  ): Promise<string> {
    const token = await this.fetchSessionToken(tag);
    if (token) fields._sessionTmpToken = token;
    const response = await this.proxyRequest('POST', 'menuData', tag, fields);
    const result = ZteH188aParser.parseActionResult(response);
    if (result.kind === 'success') return response;
    if (result.kind === 'session_expired') {
      this.isLoggedIn = false;
      await this.ensureLoggedIn(true);
      const retryToken = await this.fetchSessionToken(tag);
      if (retryToken) fields._sessionTmpToken = retryToken;
      const retryResp = await this.proxyRequest('POST', 'menuData', tag, fields);
      const retryResult = ZteH188aParser.parseActionResult(retryResp);
      if (retryResult.kind === 'success') return retryResp;
      if (retryResult.kind === 'session_expired') {
        throw new Error('انتهت جلسة الراوتر. حاول مرة أخرى.');
      }
      throw new Error(`رفض الراوتر التعديل: ${retryResult.message}`);
    }
    throw new Error(`رفض الراوتر التعديل: ${result.message}`);
  }

  private async proxyRequest(
    method: 'GET' | 'POST',
    type: 'root' | 'loginData' | 'menuData' | 'menuView',
    tag: string,
    form?: Record<string, string>,
    resetSession = false,
  ): Promise<string> {
    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
    };
    if (this.sessionToken) {
      headers.Authorization = `Bearer ${this.sessionToken}`;
    }

    const resp = await fetch('/api/router/request', {
      method: 'POST',
      headers,
      body: JSON.stringify({
        gatewayIp: this.gatewayIp.trim(),
        method,
        type,
        tag,
        form,
        resetSession,
      }),
    });

    const data = (await resp.json()) as ProxyResponse;
    if (data.sessionToken) {
      this.sessionToken = data.sessionToken;
    }
    if (!resp.ok) {
      throw new Error(data.error || 'تعذر الاتصال بالراوتر عبر الخادم المحلي.');
    }
    if (data.status >= 400) {
      throw new Error(`استجابة غير متوقعة من الراوتر (HTTP ${data.status})`);
    }
    return data.body;
  }
}

function formatError(err: unknown): string {
  if (err instanceof Error && err.message) {
    return err.message;
  }
  return 'تعذر الاتصال بالراوتر.';
}
