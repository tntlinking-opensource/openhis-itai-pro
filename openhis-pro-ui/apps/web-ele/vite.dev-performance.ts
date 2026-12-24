import type { UserConfig } from 'vite';

import { createRequire } from 'node:module';
import fs from 'node:fs';
import path from 'node:path';

const require = createRequire(import.meta.url);

function resolvePackageRoot(packageName: string): null | string {
  try {
    return path.dirname(require.resolve(packageName + '/package.json'));
  } catch {
    return null;
  }
}

/**
 * unplugin-element-plus 首次进入业务页会注入
 * element-plus/es/components/<name>/style/css。
 * 未预构建 → Vite「optimized dependencies changed. reloading」→
 * 点菜单整页刷新、页签在但路由没跳过去。
 *
 * 只预构建 style/css。禁止把 vxe 整包塞进 include（会拖垮 optimizer，
 * 出现 ERR_CONNECTION_REFUSED / preferences 读不到 app）。
 */
function collectElementPlusStyleIncludes(): string[] {
  const epRoot = resolvePackageRoot('element-plus');
  if (!epRoot) {
    return [];
  }
  const componentsDir = path.join(epRoot, 'es', 'components');
  if (!fs.existsSync(componentsDir)) {
    return [];
  }
  return fs
    .readdirSync(componentsDir, { withFileTypes: true })
    .filter((entry) => entry.isDirectory())
    .filter((entry) =>
      fs.existsSync(path.join(componentsDir, entry.name, 'style', 'css.mjs')),
    )
    .map(
      (entry) =>
        'element-plus/es/components/' + entry.name + '/style/css',
    );
}

/**
 * 开发启动提速：
 * - 不 warmup；holdUntilCrawlEnd=false
 * - 预构建 EP style/css，避免首次点菜单整页 reload
 *
 * HMR：与 iMEC SockJS 的 `/ws` 代理隔离（hmr.path=/__vite_hmr）。
 */
export const devPerformanceConfig: Pick<UserConfig, 'optimizeDeps' | 'server'> = {
  optimizeDeps: {
    holdUntilCrawlEnd: false,
    include: ['jquery', 'vue-plugin-hiprint', ...collectElementPlusStyleIncludes()],
  },
  server: {
    hmr: {
      path: '/__vite_hmr',
    },
    warmup: {
      clientFiles: [],
    },
  },
};
