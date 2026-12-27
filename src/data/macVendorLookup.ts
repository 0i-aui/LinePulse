import { DeviceCategory, NetworkValidators } from './routerModels';

interface VendorInfo {
  vendor: string;
  isRandomized: boolean;
  suggestedCategory: DeviceCategory;
}

/**
 * Common IEEE OUI prefixes (first 6 hex chars) for Fing-style local vendor
 * identification without sending device MAC addresses to external services.
 */
const OUI_PREFIX_MAP: Record<string, { vendor: string; category: DeviceCategory }> = {
  // Apple
  '000393': { vendor: 'Apple', category: DeviceCategory.PHONE },
  '001CB3': { vendor: 'Apple', category: DeviceCategory.LAPTOP },
  '28CFDA': { vendor: 'Apple', category: DeviceCategory.PHONE },
  '3C0754': { vendor: 'Apple', category: DeviceCategory.PHONE },
  '406C8F': { vendor: 'Apple', category: DeviceCategory.LAPTOP },
  'A483E7': { vendor: 'Apple', category: DeviceCategory.PHONE },
  'B817C2': { vendor: 'Apple', category: DeviceCategory.PHONE },
  'D0034B': { vendor: 'Apple', category: DeviceCategory.PHONE },
  'F01898': { vendor: 'Apple', category: DeviceCategory.LAPTOP },
  // Samsung
  '001632': { vendor: 'Samsung', category: DeviceCategory.PHONE },
  '1449E0': { vendor: 'Samsung', category: DeviceCategory.TV },
  '244B81': { vendor: 'Samsung', category: DeviceCategory.PHONE },
  '34C3AC': { vendor: 'Samsung', category: DeviceCategory.PHONE },
  '50B7C3': { vendor: 'Samsung', category: DeviceCategory.TV },
  '8425DB': { vendor: 'Samsung', category: DeviceCategory.PHONE },
  'C0BDC8': { vendor: 'Samsung', category: DeviceCategory.PHONE },
  'D022BE': { vendor: 'Samsung', category: DeviceCategory.PHONE },
  // Xiaomi
  '0C1DAF': { vendor: 'Xiaomi', category: DeviceCategory.PHONE },
  '286C07': { vendor: 'Xiaomi', category: DeviceCategory.IOT },
  '34CE00': { vendor: 'Xiaomi', category: DeviceCategory.IOT },
  '640980': { vendor: 'Xiaomi', category: DeviceCategory.PHONE },
  '742344': { vendor: 'Xiaomi', category: DeviceCategory.PHONE },
  '7C1DD9': { vendor: 'Xiaomi', category: DeviceCategory.PHONE },
  '9C99A0': { vendor: 'Xiaomi', category: DeviceCategory.PHONE },
  'F48B32': { vendor: 'Xiaomi', category: DeviceCategory.PHONE },
  // Huawei / Honor
  '001E10': { vendor: 'Huawei', category: DeviceCategory.NETWORK },
  '04B0E7': { vendor: 'Huawei', category: DeviceCategory.PHONE },
  '283152': { vendor: 'Huawei', category: DeviceCategory.PHONE },
  '4846FB': { vendor: 'Huawei', category: DeviceCategory.PHONE },
  '8828B3': { vendor: 'Huawei', category: DeviceCategory.NETWORK },
  'D46E5C': { vendor: 'Huawei', category: DeviceCategory.NETWORK },
  // Oppo / Realme / OnePlus
  '1C77F6': { vendor: 'OPPO', category: DeviceCategory.PHONE },
  '446D57': { vendor: 'OPPO', category: DeviceCategory.PHONE },
  '94652D': { vendor: 'OnePlus', category: DeviceCategory.PHONE },
  'C0EEFB': { vendor: 'OnePlus', category: DeviceCategory.PHONE },
  '60AB67': { vendor: 'Realme', category: DeviceCategory.PHONE },
  // Google
  '3C5AB4': { vendor: 'Google', category: DeviceCategory.IOT },
  '546009': { vendor: 'Google', category: DeviceCategory.TV },
  'F4F5D8': { vendor: 'Google', category: DeviceCategory.IOT },
  'A47733': { vendor: 'Google', category: DeviceCategory.TV },
  // Sony / PlayStation
  '0013A9': { vendor: 'Sony', category: DeviceCategory.TV },
  '0019C5': { vendor: 'Sony PlayStation', category: DeviceCategory.GAMING },
  '709E29': { vendor: 'Sony PlayStation', category: DeviceCategory.GAMING },
  'A8E3EE': { vendor: 'Sony PlayStation', category: DeviceCategory.GAMING },
  'F8461C': { vendor: 'Sony PlayStation', category: DeviceCategory.GAMING },
  // Microsoft / Xbox
  '0050F2': { vendor: 'Microsoft', category: DeviceCategory.LAPTOP },
  '281878': { vendor: 'Microsoft Xbox', category: DeviceCategory.GAMING },
  '7C1E52': { vendor: 'Microsoft Xbox', category: DeviceCategory.GAMING },
  // LG
  '001C62': { vendor: 'LG', category: DeviceCategory.TV },
  '388C50': { vendor: 'LG', category: DeviceCategory.TV },
  'A823FE': { vendor: 'LG', category: DeviceCategory.TV },
  'CC2D8C': { vendor: 'LG', category: DeviceCategory.TV },
  // Networking & Routers
  '0019C6': { vendor: 'ZTE', category: DeviceCategory.NETWORK },
  '34E0CF': { vendor: 'ZTE', category: DeviceCategory.NETWORK },
  '681AB2': { vendor: 'ZTE', category: DeviceCategory.NETWORK },
  '14CC20': { vendor: 'TP-Link', category: DeviceCategory.NETWORK },
  '50C7BF': { vendor: 'TP-Link', category: DeviceCategory.NETWORK },
  'C025E9': { vendor: 'TP-Link', category: DeviceCategory.NETWORK },
  '00265A': { vendor: 'D-Link', category: DeviceCategory.NETWORK },
  '2C4D54': { vendor: 'ASUS', category: DeviceCategory.NETWORK },
  // PC / Wi-Fi Chipsets
  '001B77': { vendor: 'Intel', category: DeviceCategory.LAPTOP },
  '3413E8': { vendor: 'Intel', category: DeviceCategory.LAPTOP },
  '8086F2': { vendor: 'Intel', category: DeviceCategory.LAPTOP },
  '00E04C': { vendor: 'Realtek', category: DeviceCategory.LAPTOP },
  '001422': { vendor: 'Dell', category: DeviceCategory.LAPTOP },
  '3C5282': { vendor: 'HP', category: DeviceCategory.PRINTER },
  'A0481C': { vendor: 'HP', category: DeviceCategory.PRINTER },
  'B4B52F': { vendor: 'HP', category: DeviceCategory.LAPTOP },
  '54EE75': { vendor: 'Lenovo', category: DeviceCategory.LAPTOP },
  // Cameras & Smart Home / IoT
  '240AC4': { vendor: 'Espressif (IoT)', category: DeviceCategory.IOT },
  '30AEA4': { vendor: 'Espressif (IoT)', category: DeviceCategory.IOT },
  '441793': { vendor: 'Espressif (IoT)', category: DeviceCategory.IOT },
  'C40683': { vendor: 'Hikvision', category: DeviceCategory.CAMERA },
  '4419B6': { vendor: 'Hikvision', category: DeviceCategory.CAMERA },
  'E0508B': { vendor: 'Dahua', category: DeviceCategory.CAMERA },
  '3C8BFE': { vendor: 'EZVIZ', category: DeviceCategory.CAMERA },
  '40B4CD': { vendor: 'Amazon', category: DeviceCategory.IOT },
  '00BB3A': { vendor: 'Amazon', category: DeviceCategory.IOT },
  'B827EB': { vendor: 'Raspberry Pi', category: DeviceCategory.IOT },
  'DCA632': { vendor: 'Raspberry Pi', category: DeviceCategory.IOT },
  '001217': { vendor: 'Cisco', category: DeviceCategory.NETWORK },
  '001788': { vendor: 'Philips Hue', category: DeviceCategory.IOT },
  '008077': { vendor: 'Brother', category: DeviceCategory.PRINTER },
  '0026AB': { vendor: 'Epson', category: DeviceCategory.PRINTER },
};

export function lookupMacVendor(macAddress: string): VendorInfo {
  const normalized = NetworkValidators.normalizeMac(macAddress);
  const hex = normalized.replaceAll(':', '');
  if (hex.length < 6) {
    return {
      vendor: 'غير معروف',
      isRandomized: false,
      suggestedCategory: DeviceCategory.UNKNOWN,
    };
  }

  const secondNibble = parseInt(hex[1], 16);
  const isRandomized = Number.isFinite(secondNibble) && (secondNibble & 2) !== 0;

  const prefix = hex.slice(0, 6);
  const match = OUI_PREFIX_MAP[prefix];
  if (match) {
    return {
      vendor: match.vendor,
      isRandomized,
      suggestedCategory: match.category,
    };
  }

  if (isRandomized) {
    return {
      vendor: 'عنوان خاص (Randomized)',
      isRandomized: true,
      suggestedCategory: DeviceCategory.PHONE,
    };
  }

  return {
    vendor: 'غير معروف',
    isRandomized: false,
    suggestedCategory: DeviceCategory.UNKNOWN,
  };
}

export function inferDeviceCategory(
  name: string,
  connectionType: string,
  macAddress: string,
): DeviceCategory {
  const lower = name.toLowerCase();
  if (/phone|pixel|galaxy|iphone|android|redmi|poco|oppo|realme|vivo/.test(lower)) {
    return DeviceCategory.PHONE;
  }
  if (/laptop|macbook|pc|desktop|windows|thinkpad|dell|asus/.test(lower)) {
    return DeviceCategory.LAPTOP;
  }
  if (/tv|chromecast|roku|firetv|bravia|webos|tizen/.test(lower)) {
    return DeviceCategory.TV;
  }
  if (/playstation|ps5|ps4|xbox|nintendo|switch/.test(lower)) {
    return DeviceCategory.GAMING;
  }
  if (/cam|camera|ezviz|hikvision|dahua|nvr|dvr/.test(lower)) {
    return DeviceCategory.CAMERA;
  }
  if (/print|epson|brother|canon|laserjet/.test(lower)) {
    return DeviceCategory.PRINTER;
  }
  if (/router|repeater|ap|mesh|extender|tp-link|mikrotik/.test(lower)) {
    return DeviceCategory.NETWORK;
  }
  const vendor = lookupMacVendor(macAddress);
  if (vendor.suggestedCategory !== DeviceCategory.UNKNOWN) {
    return vendor.suggestedCategory;
  }
  if (/lan/i.test(connectionType)) {
    return DeviceCategory.LAPTOP;
  }
  return DeviceCategory.UNKNOWN;
}
