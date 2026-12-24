import type { BuiltinThemeType, TimezoneOption } from '@zxplat-core/typings';

import type { ChromeShellType } from './types';

interface BuiltinThemePreset {
  color: string;
  darkPrimaryColor?: string;
  primaryColor?: string;
  type: BuiltinThemeType;
}

/** 产品可选品牌主题（头像菜单 / 院点择一）；锚点见 01-色彩 §2.2 */
interface ProductThemePreset extends BuiltinThemePreset {
  /** 展示名（中文产品口径） */
  label: string;
}

/** 顶栏横向菜单皮肤（头像菜单试用切换） */
interface ChromeShellPreset {
  /** 色块预览色 */
  color: string;
  label: string;
  type: ChromeShellType;
}

const PRODUCT_CHROME_SHELL_PRESETS: ChromeShellPreset[] = [
  { color: '#d4e8e9', label: '雾青', type: 'mist' },
  { color: '#d5ebea', label: '薄荷', type: 'mint' },
  { color: '#1a222c', label: '石墨', type: 'graphite' },
];

/**
 * 产品可选品牌主题（头像菜单 / 院点择一）。
 * 拂晓蓝复用 sky-blue；其余为独立 builtinType。
 */
const PRODUCT_THEME_PRESETS: ProductThemePreset[] = [
  {
    // 产品默认 · Ant cyan-7 #006d75
    color: 'hsl(184 100% 23%)',
    label: '明青',
    type: 'ming-cyan',
  },
  {
    // 勿改成 Ant #1890ff
    color: 'hsl(212 100% 45%)',
    label: '拂晓蓝',
    type: 'sky-blue',
  },
  {
    // Ant green-6 #389e0d（避开 success #52c41a）
    color: 'hsl(102 85% 34%)',
    label: '松柏绿',
    type: 'pine-green',
  },
  {
    // Ant geekblue-6 #2F54EB
    color: 'hsl(228 82% 55%)',
    label: '极客蓝',
    type: 'geek-blue',
  },
  {
    // Ant purple-6 #722ED1
    color: 'hsl(265 64% 50%)',
    label: '酱紫',
    type: 'sauce-purple',
  },
  {
    // Ant magenta-7 #C41D7F（6 阶偏粉；抬到 7 更沉稳，对齐明青用 cyan-7 思路）
    color: 'hsl(325 74% 44%)',
    label: '法式洋红',
    type: 'french-magenta',
  },
];

const BUILT_IN_THEME_PRESETS: BuiltinThemePreset[] = [
  {
    color: 'hsl(212 100% 45%)',
    type: 'default',
  },
  {
    color: 'hsl(245 82% 67%)',
    type: 'violet',
  },
  {
    color: 'hsl(347 77% 60%)',
    type: 'pink',
  },
  {
    color: 'hsl(42 84% 61%)',
    type: 'yellow',
  },
  {
    // 产品「拂晓蓝」：与 preferences 默认、PRODUCT_THEME_PRESETS 对齐
    color: 'hsl(212 100% 45%)',
    type: 'sky-blue',
  },
  {
    color: 'hsl(161 90% 43%)',
    type: 'green',
  },
  {
    color: 'hsl(240 5% 26%)',
    darkPrimaryColor: 'hsl(0 0% 98%)',
    primaryColor: 'hsl(240 5.9% 10%)',
    type: 'zinc',
  },

  {
    color: 'hsl(181 84% 32%)',
    type: 'deep-green',
  },

  {
    color: 'hsl(211 91% 39%)',
    type: 'deep-blue',
  },
  {
    color: 'hsl(18 89% 40%)',
    type: 'orange',
  },
  {
    color: 'hsl(0 75% 42%)',
    type: 'rose',
  },

  {
    color: 'hsl(0 0% 25%)',
    darkPrimaryColor: 'hsl(0 0% 98%)',
    primaryColor: 'hsl(240 5.9% 10%)',
    type: 'neutral',
  },
  {
    color: 'hsl(215 25% 27%)',
    darkPrimaryColor: 'hsl(0 0% 98%)',
    primaryColor: 'hsl(240 5.9% 10%)',
    type: 'slate',
  },
  {
    color: 'hsl(217 19% 27%)',
    darkPrimaryColor: 'hsl(0 0% 98%)',
    primaryColor: 'hsl(240 5.9% 10%)',
    type: 'gray',
  },
  // 产品主题（拂晓蓝 = sky-blue，已在上方单独声明）
  ...PRODUCT_THEME_PRESETS.filter((item) => item.type !== 'sky-blue'),
  {
    color: '',
    type: 'custom',
  },
];

/**
 * 时区选项
 */
const DEFAULT_TIME_ZONE_OPTIONS: TimezoneOption[] = [
  {
    offset: -5,
    timezone: 'America/New_York',
    label: 'America/New_York(GMT-5)',
  },
  {
    offset: 0,
    timezone: 'Europe/London',
    label: 'Europe/London(GMT0)',
  },
  {
    offset: 8,
    timezone: 'Asia/Shanghai',
    label: 'Asia/Shanghai(GMT+8)',
  },
  {
    offset: 9,
    timezone: 'Asia/Tokyo',
    label: 'Asia/Tokyo(GMT+9)',
  },
  {
    offset: 9,
    timezone: 'Asia/Seoul',
    label: 'Asia/Seoul(GMT+9)',
  },
];

export const COLOR_PRESETS = [...BUILT_IN_THEME_PRESETS].slice(0, 7);

export {
  BUILT_IN_THEME_PRESETS,
  DEFAULT_TIME_ZONE_OPTIONS,
  PRODUCT_CHROME_SHELL_PRESETS,
  PRODUCT_THEME_PRESETS,
};

export type { BuiltinThemePreset, ChromeShellPreset, ProductThemePreset };
