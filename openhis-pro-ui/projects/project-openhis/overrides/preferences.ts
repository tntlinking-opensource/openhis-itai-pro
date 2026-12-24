import { defineOverridesPreferences } from '@zxplat/preferences/es/define-overrides';

/**
 * OpenHIS 产品演示院点：品牌名写死。
 */
export const overridesPreferences = defineOverridesPreferences({
  app: {
    layout: 'header-nav',
    name: 'OpenHIS',
    defaultHomePath: '/analytics',
    enableRefreshToken: true,
    enableCheckUpdates: false,
    preferencesButtonPosition: undefined,
    accessMode: 'mixed',
  },
  theme: {
    builtinType: 'ming-cyan',
    colorPrimary: 'hsl(184 100% 23%)',
    radius: '0.25',
  },
  logo: {
    /** 院点统一 ZX PNG（主线仍用闪电 favicon） */
    source: '/zx-logo.png?v=3',
  },
  widget: {
    themeToggle: false,
    languageToggle: false,
    timezone: false,
    fullscreen: false,
    lockScreen: false,
    notification: true,
    sidebarToggle: false,
  },
  breadcrumb: {
    enable: false,
  },
});
