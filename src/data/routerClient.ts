import {
  RouterSnapshot,
  RouterStatus,
  WifiUpdate,
} from './routerModels';

export interface RouterActionResult<T = void> {
  ok: true;
  value: T;
}

export interface RouterActionError {
  ok: false;
  error: string;
}

export type RouterResult<T = void> = RouterActionResult<T> | RouterActionError;

export interface RouterClient {
  snapshot(): Promise<RouterSnapshot>;
  testConnection(): Promise<RouterResult<RouterStatus>>;
  updateWifi(update: WifiUpdate): Promise<RouterResult<void>>;
  updateDns(primary: string, secondary: string): Promise<RouterResult<void>>;
  setDeviceBlocked(
    macAddress: string,
    blocked: boolean,
  ): Promise<RouterResult<void>>;
  reconnectWan(): Promise<RouterResult<void>>;
  reboot(): Promise<RouterResult<void>>;
}
