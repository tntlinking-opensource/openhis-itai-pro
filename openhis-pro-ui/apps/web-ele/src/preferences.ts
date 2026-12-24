import { defineOverridesPreferences } from '@zxplat/preferences/es/define-overrides';

import { resolveAppLogoSource } from '#/components/brand/resolve-app-logo-source';

/**
 * @description 项目配置文件
 * 只需要覆盖项目中的一部分配置，不需要的配置不用覆盖，会自动使用默认配置
 * !!! 更改配置后请清空缓存，否则可能不生效
 */
export const overridesPreferences = defineOverridesPreferences({
  // overrides
  app: {
    layout: 'header-nav',
    name: import.meta.env.VITE_APP_TITLE,
    defaultHomePath: '/analytics',
    enableRefreshToken: true,
    /** 写病历等长操作：token 失效弹窗重登，不整页踢走，避免未保存内容丢上下文 */
    loginExpiredMode: 'modal',
    enableCheckUpdates: false,
    preferencesButtonPosition: undefined,
    accessMode: 'mixed',
  },
  theme: {
    builtinType: 'ming-cyan',
    colorPrimary: 'hsl(184 100% 23%)',
    radius: '0.25',
    /** 顶栏皮肤默认薄荷；可在头像菜单切换石墨/雾蓝 */
    chromeShell: 'mist',
    semiDarkHeader: false,
  },
  logo: {
    /** 主线闪电；院点/非主线 ZX */
    source: resolveAppLogoSource(),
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
