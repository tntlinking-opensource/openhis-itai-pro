/** 院点 logo 资源版本：改图时 bump，避开浏览器 favicon 强缓存 */
const ZX_LOGO_VERSION = '3';

const ZX_LOGO_SRC = `/zx-logo.png?v=${ZX_LOGO_VERSION}`;
/** 白底透明位图，专供顶栏 CSS mask（SVG 黑填充在 luminance mask 下会整块消失） */
const ZX_LOGO_MASK = `/zx-logo-mask.png?v=${ZX_LOGO_VERSION}`;
const MAINLINE_LOGO = '/favicon.ico';

function isProjectBuild(): boolean {
  return Boolean(String(import.meta.env.VITE_ZXPLAT_PROJECT ?? '').trim());
}

/**
 * 应用 Logo 资源：
 * - 主线（无 VITE_ZXPLAT_PROJECT）→ 闪电 favicon
 * - 院点/非主线 → ZX PNG
 */
export function resolveAppLogoSource(): string {
  return isProjectBuild() ? ZX_LOGO_SRC : String(import.meta.env.VITE_APP_LOGO || MAINLINE_LOGO);
}

/** 顶栏 mask 图：院点用白 ZX，主线用闪电 ico */
export function resolveAppLogoMask(): string {
  return isProjectBuild() ? ZX_LOGO_MASK : MAINLINE_LOGO;
}

/** 同步顶栏 CSS mask / favicon，与 preferences.logo.source 一致 */
export function applyAppLogoToDocument(logoSource?: string): void {
  const source = (logoSource || resolveAppLogoSource()).trim() || MAINLINE_LOGO;
  const mask = resolveAppLogoMask();
  const root = document.documentElement;
  root.style.setProperty('--app-logo-mask', `url("${mask}")`);
  root.dataset.appBrand = isProjectBuild() ? 'zx' : 'lightning';

  // 清掉旧 icon，强制写新 href（含 query），避免标签页死抱 favicon.ico
  for (const node of Array.from(document.querySelectorAll("link[rel*='icon']"))) {
    node.parentElement?.removeChild(node);
  }
  const icon = document.createElement('link');
  icon.rel = 'icon';
  icon.type = source.endsWith('.svg') || source.includes('.svg?') ? 'image/svg+xml' : 'image/png';
  icon.href = source;
  document.head.appendChild(icon);
}
