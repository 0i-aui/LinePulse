import {
  AUTO_REFRESH_OPTIONS_SECONDS,
  DEFAULT_GATEWAY_IP,
  DEFAULT_USERNAME,
  NetworkValidators,
  QuotaConfig,
  RouterConnectionSettings,
  ThemeMode,
} from './routerModels';

const STORAGE_KEY = 'router_h188a_settings_v1';
const ALIASES_KEY = 'router_h188a_aliases_v1';
const MAX_ALIAS_LENGTH = 40;

interface StoredPrefs {
  gatewayIp: string;
  username: string;
  useDemoMode: boolean;
  themeMode: ThemeMode;
  amoledBlack: boolean;
  autoRefreshSeconds: number;
  quota: QuotaConfig;
}

const DEFAULT_PREFS: StoredPrefs = {
  gatewayIp: DEFAULT_GATEWAY_IP,
  username: DEFAULT_USERNAME,
  useDemoMode: true,
  themeMode: ThemeMode.SYSTEM,
  amoledBlack: false,
  autoRefreshSeconds: 0,
  quota: {
    totalGb: 250,
    remainingGb: 142.0,
    daysLeftInCycle: 14,
  },
};

function readPrefs(): StoredPrefs {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_PREFS;
    const parsed = JSON.parse(raw) as Partial<StoredPrefs>;
    const themeMode =
      parsed.themeMode === ThemeMode.LIGHT ||
      parsed.themeMode === ThemeMode.DARK ||
      parsed.themeMode === ThemeMode.SYSTEM
        ? parsed.themeMode
        : ThemeMode.SYSTEM;
    const autoRefresh = AUTO_REFRESH_OPTIONS_SECONDS.includes(
      parsed.autoRefreshSeconds ?? 0,
    )
      ? (parsed.autoRefreshSeconds ?? 0)
      : 0;
    const quota = {
      totalGb: Math.max(10, Number(parsed.quota?.totalGb) || 250),
      remainingGb: Math.max(
        0,
        Number(parsed.quota?.remainingGb ?? 142.0) || 0,
      ),
      daysLeftInCycle: Math.min(
        31,
        Math.max(0, Number(parsed.quota?.daysLeftInCycle ?? 14) || 0),
      ),
    };
    return {
      gatewayIp: parsed.gatewayIp || DEFAULT_GATEWAY_IP,
      username: parsed.username || DEFAULT_USERNAME,
      useDemoMode: parsed.useDemoMode !== false,
      themeMode,
      amoledBlack: Boolean(parsed.amoledBlack),
      autoRefreshSeconds: autoRefresh,
      quota,
    };
  } catch {
    return DEFAULT_PREFS;
  }
}

function writePrefs(prefs: StoredPrefs): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(prefs));
  } catch {
    // Ignore quota errors
  }
}

/**
 * Browser counterpart of SecureCredentialsStore.kt.
 * Non-secret settings and device aliases persist in localStorage.
 * The router password is held strictly in memory (never written to disk/localStorage).
 */
class WebCredentialsStore {
  private memoryPassword = '';

  loadSettings(): RouterConnectionSettings {
    const prefs = readPrefs();
    return {
      ...prefs,
      hasSavedPassword: this.memoryPassword.length > 0,
    };
  }

  loadPassword(): string {
    return this.memoryPassword;
  }

  saveSettings(
    gatewayIp: string,
    username: string,
    newPassword: string | null,
    useDemoMode: boolean,
  ): void {
    const current = readPrefs();
    writePrefs({
      ...current,
      gatewayIp: gatewayIp.trim() || DEFAULT_GATEWAY_IP,
      username: username.trim() || DEFAULT_USERNAME,
      useDemoMode,
    });
    if (newPassword !== null) {
      this.memoryPassword = newPassword;
    }
  }

  saveThemeMode(themeMode: ThemeMode): void {
    const current = readPrefs();
    writePrefs({ ...current, themeMode });
  }

  saveAmoledBlack(enabled: boolean): void {
    const current = readPrefs();
    writePrefs({ ...current, amoledBlack: enabled });
  }

  saveAutoRefreshSeconds(seconds: number): void {
    const current = readPrefs();
    const allowed = AUTO_REFRESH_OPTIONS_SECONDS.includes(seconds)
      ? seconds
      : 0;
    writePrefs({ ...current, autoRefreshSeconds: allowed });
  }

  saveQuotaConfig(quota: QuotaConfig): void {
    const current = readPrefs();
    const totalGb = Math.max(10, quota.totalGb);
    writePrefs({
      ...current,
      quota: {
        totalGb,
        remainingGb: Math.min(totalGb, Math.max(0, quota.remainingGb)),
        daysLeftInCycle: Math.min(31, Math.max(0, quota.daysLeftInCycle)),
      },
    });
  }

  clearPassword(): void {
    this.memoryPassword = '';
  }

  loadDeviceAliases(): Record<string, string> {
    try {
      const raw = window.localStorage.getItem(ALIASES_KEY);
      if (!raw) return {};
      const parsed = JSON.parse(raw) as Record<string, string>;
      const result: Record<string, string> = {};
      for (const [k, v] of Object.entries(parsed)) {
        if (typeof v === 'string' && v.trim()) {
          result[NetworkValidators.normalizeMac(k)] = v;
        }
      }
      return result;
    } catch {
      return {};
    }
  }

  saveDeviceAlias(macAddress: string, alias: string): void {
    const aliases = this.loadDeviceAliases();
    const key = NetworkValidators.normalizeMac(macAddress);
    const trimmed = alias.trim().slice(0, MAX_ALIAS_LENGTH);
    if (!trimmed) {
      delete aliases[key];
    } else {
      aliases[key] = trimmed;
    }
    try {
      window.localStorage.setItem(ALIASES_KEY, JSON.stringify(aliases));
    } catch {
      // Ignore storage errors
    }
  }

  clearAllDeviceAliases(): void {
    try {
      window.localStorage.removeItem(ALIASES_KEY);
    } catch {
      // Ignore storage errors
    }
  }
}

export const credentialsStore = new WebCredentialsStore();
