<script setup lang="ts">
import { ref, watch } from 'vue';

import {
  WORD_STANDARD_COLORS,
  WORD_THEME_COLOR_MATRIX,
  isLightWordColor,
} from '#/emr-canvas/constants/word-colors';

defineOptions({ name: 'WordColorPanel' });

const props = withDefaults(
  defineProps<{
    /** 当前颜色，用于高亮选中色块 */
    modelValue?: string | null;
    /** 「自动」色块预览色 */
    autoColor?: string;
    /** 「自动」文案 */
    autoLabel?: string;
    /** 是否显示「自动」 */
    showAuto?: boolean;
    /** 外层 popover 显隐；关闭时回到预制色面板 */
    panelVisible?: boolean;
  }>(),
  {
    modelValue: null,
    autoColor: '#000000',
    autoLabel: '自动',
    showAuto: true,
    panelVisible: true,
  },
);

const emit = defineEmits<{
  select: [color: string | null];
  moreChange: [open: boolean];
}>();

const moreOpen = ref(false);
const draft = ref(normalizeHex(props.modelValue) || props.autoColor);

watch(
  () => props.modelValue,
  (value) => {
    draft.value = normalizeHex(value) || props.autoColor;
  },
);

watch(moreOpen, (open) => {
  emit('moreChange', open);
});

watch(
  () => props.panelVisible,
  (visible) => {
    if (!visible) moreOpen.value = false;
  },
);

function normalizeHex(value: string | null | undefined): string {
  if (!value) return '';
  const hex = value.trim();
  const body = hex.startsWith('#') ? hex.slice(1) : hex;
  if (/^[0-9a-fA-F]{6}$/.test(body)) return '#' + body.toUpperCase();
  return hex;
}

function sameColor(a: string | null | undefined, b: string | null | undefined): boolean {
  const left = normalizeHex(a);
  const right = normalizeHex(b);
  if (!left && !right) return true;
  return !!left && !!right && left === right;
}

function pick(color: string | null) {
  moreOpen.value = false;
  emit('select', color);
}

function openMore() {
  draft.value = normalizeHex(props.modelValue) || props.autoColor;
  moreOpen.value = true;
}

function confirmMore() {
  pick(normalizeHex(draft.value) || props.autoColor);
}
</script>

<template>
  <div class="word-color-panel">
    <template v-if="!moreOpen">
      <button
        v-if="showAuto"
        type="button"
        class="word-color-panel__menu"
        @click="pick(null)"
      >
        <i
          class="word-color-panel__swatch word-color-panel__swatch--auto"
          :class="{
            'is-light': isLightWordColor(autoColor),
            'is-on': !modelValue,
          }"
          :style="{ background: autoColor }"
        />
        <span>{{ autoLabel }}</span>
      </button>

      <div class="word-color-panel__section">
        <div class="word-color-panel__title">主题颜色</div>
        <div class="word-color-panel__theme">
          <div
            v-for="(row, rowIndex) in WORD_THEME_COLOR_MATRIX"
            :key="rowIndex"
            class="word-color-panel__row"
            :class="{ 'is-base': rowIndex === 0 }"
          >
            <button
              v-for="color in row"
              :key="`${rowIndex}-${color}`"
              type="button"
              class="word-color-panel__swatch"
              :class="{
                'is-light': isLightWordColor(color),
                'is-on': sameColor(modelValue, color),
              }"
              :title="color"
              :style="{ background: color }"
              @click="pick(color)"
            />
          </div>
        </div>
      </div>

      <div class="word-color-panel__section">
        <div class="word-color-panel__title">标准色</div>
        <div class="word-color-panel__row word-color-panel__row--pad">
          <button
            v-for="color in WORD_STANDARD_COLORS"
            :key="color"
            type="button"
            class="word-color-panel__swatch"
            :class="{
              'is-light': isLightWordColor(color),
              'is-on': sameColor(modelValue, color),
            }"
            :title="color"
            :style="{ background: color }"
            @click="pick(color)"
          />
        </div>
      </div>

      <div class="word-color-panel__divider" />

      <button type="button" class="word-color-panel__menu" @click="openMore">
        <span class="word-color-panel__more-icon" aria-hidden="true" />
        <span>更多颜色...</span>
      </button>
    </template>

    <div v-else class="word-color-panel__picker">
      <div class="word-color-panel__picker-head">
        <button type="button" class="word-color-panel__back" @click="moreOpen = false">
          返回
        </button>
        <span>更多颜色</span>
      </div>
      <el-color-picker-panel v-model="draft" color-format="hex" :border="false" />
      <div class="word-color-panel__picker-actions">
        <button type="button" class="word-color-panel__btn" @click="moreOpen = false">取消</button>
        <button type="button" class="word-color-panel__btn is-primary" @click="confirmMore">
          确定
        </button>
      </div>
    </div>
  </div>
</template>

<style>
.word-color-panel {
  box-sizing: border-box;
  width: 100%;
  min-width: 220px;
  padding: 6px 0 4px;
  color: #242424;
  font-family: 'Segoe UI', 'Microsoft YaHei UI', 'Microsoft YaHei', sans-serif;
  font-size: 12px;
  line-height: 1.2;
  user-select: none;
}

.word-color-panel__menu {
  display: flex;
  align-items: center;
  gap: 8px;
  width: calc(100% - 8px);
  height: 28px;
  margin: 0 4px;
  padding: 0 8px;
  border: 1px solid transparent;
  border-radius: 3px;
  background: transparent;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.word-color-panel__menu:hover {
  border-color: #c7e0f4;
  background: #e5f3ff;
}

.word-color-panel__section {
  margin-top: 2px;
}

.word-color-panel__title {
  margin: 6px 0 4px;
  padding: 0 12px;
  color: #616161;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.word-color-panel__theme {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 0 12px 4px;
}

.word-color-panel__theme .word-color-panel__row.is-base {
  margin-bottom: 2px;
  padding-bottom: 5px;
  border-bottom: 1px solid #ededed;
}

.word-color-panel__row {
  display: flex;
  gap: 4px;
}

.word-color-panel__row--pad {
  box-sizing: border-box;
  padding: 0 12px 8px;
}

.word-color-panel__swatch {
  box-sizing: border-box;
  width: 16px;
  height: 16px;
  margin: 0;
  padding: 0;
  border: 1px solid rgb(0 0 0 / 18%);
  border-radius: 1px;
  background-clip: padding-box;
  cursor: pointer;
  transition: box-shadow 0.12s ease;
}

.word-color-panel__swatch--auto {
  flex: 0 0 16px;
  margin: 0;
}

.word-color-panel__swatch.is-light {
  border-color: #c8c8c8;
}

.word-color-panel__swatch:hover {
  position: relative;
  z-index: 1;
  box-shadow:
    0 0 0 1px #fff,
    0 0 0 2.5px #2b88d8;
}

.word-color-panel__swatch.is-on {
  position: relative;
  z-index: 1;
  box-shadow:
    0 0 0 1px #fff,
    0 0 0 2.5px #106ebe;
}

.word-color-panel__divider {
  height: 1px;
  margin: 6px 8px 4px;
  background: #ededed;
}

.word-color-panel__more-icon {
  box-sizing: border-box;
  width: 14px;
  height: 14px;
  flex: 0 0 14px;
  border: 1px solid rgb(0 0 0 / 12%);
  border-radius: 50%;
  background: conic-gradient(
    from 90deg,
    #e53935,
    #fdd835,
    #43a047,
    #1e88e5,
    #8e24aa,
    #e53935
  );
  box-shadow: inset 0 0 0 2.5px #fff;
}

.word-color-panel__picker {
  box-sizing: border-box;
  width: 100%;
  padding: 6px 0 10px;
  overflow: hidden;
}

.word-color-panel__picker-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 12px 8px;
  color: #242424;
  font-size: 12px;
  font-weight: 600;
}

.word-color-panel__back,
.word-color-panel__btn {
  height: 26px;
  padding: 0 12px;
  border: 1px solid #d1d1d1;
  border-radius: 3px;
  background: #fff;
  color: #242424;
  font: inherit;
  cursor: pointer;
}

.word-color-panel__back:hover,
.word-color-panel__btn:hover {
  border-color: #c7e0f4;
  background: #e5f3ff;
}

.word-color-panel__picker-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin: 10px 12px 0;
}

.word-color-panel__btn.is-primary {
  border-color: #106ebe;
  background: #106ebe;
  color: #fff;
}

.word-color-panel__btn.is-primary:hover {
  border-color: #005a9e;
  background: #005a9e;
}

.word-color-panel .el-color-picker-panel {
  /* EP 默认 content-box：宽 300 + 左右 padding 12*2 = 324 */
  width: 300px;
  margin: 0 auto;
  padding: 4px 12px 0;
}
</style>

