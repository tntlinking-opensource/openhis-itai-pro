<script lang="ts" setup>
import { computed, onMounted, ref } from 'vue';

import { AuthPageLayout } from '@zxplat/layouts/es/authentication';
import { preferences } from '@zxplat/preferences/es/preferences-manager';

import { fetchHealthInfo } from '#/api/core/health';
import LightningLogo from '#/components/brand/lightning-logo.vue';
import ZxLogo from '#/components/brand/zx-logo.vue';
import {
  AUTH_PAGE_BRAND,
  AUTH_PAGE_DESCRIPTION,
  AUTH_PAGE_TAGLINE,
  AUTH_PAGE_TITLE,
} from '#/layouts/auth-brand';
import { AUTH_COPYRIGHT_TEXT } from '#/layouts/auth-copyright';

defineOptions({ name: 'AuthLayout' });

/** 《天天开源软件（社区版）许可协议》打开协议页面，避免走文件下载地址。 */
const LICENSE_LABEL = '《天天开源软件（社区版）许可协议》';
const LICENSE_HREF =
  'https://gitee.com/tntlinking-opensource/openhis/blob/V2.2/天天开源软件（社区版）许可协议.pdf';

const copyrightParts = computed(() => {
  const text = AUTH_COPYRIGHT_TEXT;
  const index = text.indexOf(LICENSE_LABEL);
  if (index < 0) {
    return null;
  }
  return {
    after: text.slice(index + LICENSE_LABEL.length),
    before: text.slice(0, index),
  };
});

const appName = computed(() => preferences.app.name);

/** 有院点编码 → ZX；主线 → 闪电 */
const isProjectBuild = computed(() =>
  Boolean(String(import.meta.env.VITE_ZXPLAT_PROJECT ?? '').trim()),
);

/** 品牌色跟主题 Token */
const brandColor = 'hsl(var(--primary))';

/** 左栏主文案：优先品牌字段，回退旧 TITLE */
const brandTitle = computed(() => AUTH_PAGE_BRAND || AUTH_PAGE_TITLE);
const brandTagline = computed(() => AUTH_PAGE_TAGLINE.trim());
const brandSub = computed(() => AUTH_PAGE_DESCRIPTION.trim());

/** 业务产品版本（根目录 VERSION），非 Vben package.json 的 5.x */
const frontendVersion = String(import.meta.env.VITE_PRODUCT_VERSION ?? '').trim();
const backendVersion = ref('');

const versionLine = computed(() => {
  const fe = frontendVersion || '—';
  const be = backendVersion.value || '—';
  return `前端 ${fe} · 后端 ${be}`;
});

onMounted(async () => {
  // 后端版本经 /api/health，服务端只读 VERSION 文件（非 POM）
  const health = await fetchHealthInfo();
  const ver = health?.version?.trim();
  if (ver) {
    backendVersion.value = ver;
  }
});
</script>

<template>
  <AuthPageLayout
    class="auth-layout"
    :app-name="appName"
    :page-description="Hospital Information System"
    :page-title="医院信息管理系统"
    :toolbar="false"
  >
    <template #logo>
      <div class="auth-logo absolute left-0 top-0 z-10 ml-4 mt-4 flex items-center sm:left-6 sm:top-6">
        <ZxLogo
          v-if="isProjectBuild"
          class="auth-logo__mark"
          :width="48"
          :color="brandColor"
          title="ZX"
        />
        <LightningLogo
          v-else
          class="auth-logo__mark"
          :width="48"
          :color="brandColor"
          title="Logo"
        />
        <p class="auth-logo__name m-0 ml-3 text-2xl font-medium">{{ appName }}</p>
      </div>
    </template>

    <!-- B 版：字标 + 浅绿抽象波形/节点 -->
    <template #slogan>
      <div class="auth-brand">
        <svg class="auth-brand__motif" viewBox="0 0 720 480" fill="none" aria-hidden="true">
          <polyline
            class="auth-brand__wave"
            points="20,280 80,230 130,252 200,180 270,230 350,150 430,210 520,130 610,190 700,155"
          />
          <g class="auth-brand__nodes">
            <circle cx="110" cy="330" r="5" />
            <circle cx="200" cy="352" r="5" />
            <circle cx="300" cy="322" r="5" />
            <circle cx="400" cy="360" r="5" />
            <circle cx="160" cy="390" r="4" />
            <circle cx="260" cy="400" r="4" />
            <circle cx="360" cy="384" r="4" />
            <line x1="110" y1="330" x2="200" y2="352" />
            <line x1="200" y1="352" x2="300" y2="322" />
            <line x1="300" y1="322" x2="400" y2="360" />
            <line x1="160" y1="390" x2="260" y2="400" />
            <line x1="260" y1="400" x2="360" y2="384" />
            <line x1="200" y1="352" x2="160" y2="390" />
            <line x1="300" y1="322" x2="260" y2="400" />
          </g>
        </svg>

        <div class="auth-brand__copy">
          <h1 class="auth-brand__title">{{ brandTitle }}</h1>
          <p v-if="brandTagline" class="auth-brand__tagline">{{ brandTagline }}</p>
          <p v-if="brandSub" class="auth-brand__sub">{{ brandSub }}</p>
        </div>
      </div>
    </template>

    <template #copyright>
      <div class="auth-footer">
        <span v-if="copyrightParts">
          {{ copyrightParts.before }}
          <a
            class="auth-footer__license"
            :href="LICENSE_HREF"
            rel="noopener noreferrer"
            target="_blank"
          >{{ LICENSE_LABEL }}</a>
          {{ copyrightParts.after }}
        </span>
        <span v-else>{{ AUTH_COPYRIGHT_TEXT }}</span>
        <span class="auth-footer__version">{{ versionLine }}</span>
      </div>
    </template>
  </AuthPageLayout>
</template>

<style scoped>
/* 整页铺满左栏浅绿氛围，右侧表单区透明 */
.auth-layout {
  background:
    radial-gradient(120% 80% at 40% 18%, hsl(var(--primary) / 12%) 0%, transparent 58%),
    linear-gradient(160deg, #f7fbfb 0%, #e8f4f4 52%, #dff0f0 100%);
}

.auth-layout :deep(.login-background) {
  background: transparent;
  filter: none;
}

.auth-layout :deep(.bg-background-deep) {
  background: transparent;
}

/*
 * 右侧登录列：磨砂半透明，靠雾面本身形成软分隔。
 * 不用 border / 硬阴影竖线，避免左右分界生硬。
 */
.auth-layout :deep(.flex-col-start.bg-background) {
  background: rgb(255 255 255 / 52%) !important;
  border-left: none;
  backdrop-filter: blur(16px);
  -webkit-backdrop-filter: blur(16px);
  box-shadow: none;
}

/* 压掉共享布局对 slogan 区的右外边距，让左栏内容撑开 */
.auth-layout :deep(.flex-col-center) {
  margin-right: 0;
  width: 100%;
  padding: 0 8% 0 10%;
  align-items: flex-start;
}

.auth-logo {
  color: var(--el-text-color-primary);
}

.auth-logo__name {
  color: inherit;
}

.auth-brand {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  width: min(640px, 100%);
  min-height: 420px;
  text-align: left;
}

.auth-brand__motif {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
  opacity: 0.38;
}

.auth-brand__wave {
  fill: none;
  stroke: hsl(var(--primary));
  stroke-width: 2.5;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.auth-brand__nodes circle {
  fill: hsl(var(--primary));
}

.auth-brand__nodes line {
  stroke: hsl(var(--primary));
  stroke-width: 1.5;
  stroke-opacity: 0.75;
}

.auth-brand__copy {
  position: relative;
  z-index: 1;
  max-width: 22em;
}

.auth-brand__title {
  margin: 0;
  font-size: clamp(44px, 5.6vw, 64px);
  font-weight: 700;
  line-height: 1.15;
  letter-spacing: 0.04em;
  color: color-mix(in srgb, hsl(var(--primary)) 78%, #000);
}

.auth-brand__tagline {
  margin: 18px 0 0;
  font-size: clamp(18px, 2vw, 24px);
  font-weight: 500;
  line-height: 1.45;
  color: var(--el-text-color-regular);
}

.auth-brand__sub {
  margin: 12px 0 0;
  font-size: 15px;
  line-height: 1.5;
  letter-spacing: 0.08em;
  color: var(--el-text-color-secondary);
}

.auth-footer {
  display: flex;
  flex-flow: column wrap;
  gap: 4px;
  align-items: center;
  justify-content: center;
  width: 100%;
  padding: 0 16px;
  line-height: 1.4;
  text-align: center;
  white-space: normal;
}

.auth-footer__license {
  color: inherit;
  text-decoration: underline;
}

.auth-footer__version {
  flex-shrink: 0;
  opacity: 0.75;
  font-size: 12px;
}

@media (max-width: 1024px) {
  .auth-brand {
    display: none;
  }
}
</style>
