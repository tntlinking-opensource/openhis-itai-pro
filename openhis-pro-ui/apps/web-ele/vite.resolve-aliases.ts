import { createRequire } from 'node:module';
import path from 'node:path';

const require = createRequire(import.meta.url);

/**
 * 钉死单份 @vxe-ui/core（pnpm 下可并存 vue@3.5.24 / 3.5.38 两套）。
 * 勿用 resolve.dedupe：app 根未直装该包时 Rollup 会解析失败。
 */
function resolveVxeUiCoreAlias(): string {
  const fromPcUi = createRequire(require.resolve('vxe-pc-ui/package.json'));
  return path.dirname(fromPcUi.resolve('@vxe-ui/core/package.json'));
}

/** web-ele 共用的 Vite resolve.alias，避免 vite.config.mts / vite.config.local.mts 漂移 */
export function createWebEleResolveAliases(dirname: string) {
  return {
    '@': path.resolve(dirname, './src'),
    '@inventory': path.resolve(dirname, './src/views/inventory'),
    '@pharmacy': path.resolve(dirname, './src/views/inventory/pharmacy'),
    '@warehouse': path.resolve(dirname, './src/views/inventory-bk/warehouse'),
    '@vxe-ui/core': resolveVxeUiCoreAlias(),
  };
}
