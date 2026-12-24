<script setup lang="ts">
import type { Command } from '@hufe921/canvas-editor';

import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';

import { Close } from '@element-plus/icons-vue';
import { ElIcon, ElInput } from 'element-plus';

import {
  filterEmrMetadataFields,
  groupEmrMetadataFields,
  useEmrMetadataCatalog,
} from '#/emr-canvas/composables/use-emr-metadata-catalog';
import type { EmrMetadataField } from '#/emr-canvas/constants/emr-metadata';

import './metadata-quick-insert-popover.css';

defineOptions({ name: 'MetadataQuickInsertPopover' });

interface Props {
  modelValue: boolean;
  /** 用于打开后压住 canvas-editor agent 抢焦 */
  command?: Command | null;
  /** 每次打开递增：已开时也能刷新预填并抢焦 */
  openSession?: number;
  /** 打开时预填搜索词 */
  seedKeyword?: string;
  /** 浮层左上角屏幕坐标 */
  anchorLeft?: number;
  anchorTop?: number;
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: false,
  command: null,
  openSession: 0,
  seedKeyword: '',
  anchorLeft: 120,
  anchorTop: 120,
});

const emit = defineEmits<{
  'update:modelValue': [boolean];
  select: [field: EmrMetadataField];
}>();

const { catalog, loading, loadCatalog } = useEmrMetadataCatalog();
const keyword = ref('');
const activeIndex = ref(0);
const inputRef = ref<{
  focus?: () => void;
  input?: HTMLInputElement;
  $el?: HTMLElement;
} | null>(null);
const panelRef = ref<HTMLElement | null>(null);
let focusGuardTimer: null | ReturnType<typeof setInterval> = null;
let docListenBound = false;
/** 正在把焦点钉回搜索框，避免 focusin 递归 */
let pinningFocus = false;
/** 打开时正在回填预填词，不记成用户输入 */
let hydrating = false;
/** 用户已经在搜索框里改过字：之后不再全选 */
let userTyped = false;
/** 本轮打开是否已经成功全选过预填词 */
let didSelectOnOpen = false;

const PANEL_WIDTH = 320;
const PANEL_MAX_HEIGHT = 420;

const visible = computed({
  get: () => props.modelValue,
  set: (open) => emit('update:modelValue', open),
});

/** 先过滤再按分组序排，键盘高亮与列表展示共用同一扁平序 */
const groups = computed(() =>
  groupEmrMetadataFields(filterEmrMetadataFields(catalog.value, keyword.value)),
);

const flatFields = computed(() => groups.value.flatMap((g) => g.fields));

/** 分组行 + 绝对下标 */
const groupedRows = computed(() => {
  let offset = 0;
  return groups.value.map((bucket) => {
    const rows = bucket.fields.map((field, i) => ({
      field,
      index: offset + i,
    }));
    offset += bucket.fields.length;
    return { group: bucket.group, rows };
  });
});

const pos = computed(() => {
  const maxLeft = Math.max(8, window.innerWidth - PANEL_WIDTH - 8);
  const maxTop = Math.max(8, window.innerHeight - Math.min(PANEL_MAX_HEIGHT, window.innerHeight - 16));
  return {
    left: Math.min(Math.max(8, props.anchorLeft), maxLeft),
    top: Math.min(Math.max(8, props.anchorTop), maxTop),
  };
});

/** 停掉浮层存活期间的抢焦循环 */
function stopFocusGuard() {
  if (focusGuardTimer == null) return;
  clearInterval(focusGuardTimer);
  focusGuardTimer = null;
}

/** 原生搜索框节点 */
function resolveNativeInput(): HTMLInputElement | null {
  return inputRef.value?.input ?? null;
}

/** 预填词是否已整段选中 */
function isKeywordFullySelected(native: HTMLInputElement): boolean {
  if (!native.value) return false;
  return native.selectionStart === 0 && native.selectionEnd === native.value.length;
}

/** 焦点是否已落在搜索框（含 ElInput 内部清除按钮） */
function isSearchFocusTarget(target: EventTarget | null): boolean {
  if (!(target instanceof Node)) return false;
  const root = inputRef.value?.$el;
  if (root?.contains(target)) return true;
  const native = resolveNativeInput();
  return Boolean(native && (target === native || native.contains(target)));
}

/** 焦点是否已在浮层内（含搜索框） */
function isFocusInsidePanel(): boolean {
  const active = document.activeElement;
  if (!active || !panelRef.value) return false;
  return panelRef.value.contains(active);
}

/**
 * 把焦点钉在搜索框。有预填且用户还没改过时全选。
 * canvas-editor agent 会反复抢焦，调用方用存活循环压住。
 */
function pinSearchFocus(select: boolean) {
  if (!visible.value || pinningFocus) return;
  pinningFocus = true;
  try {
    props.command?.executeHideCursor?.();
    props.command?.executeBlur?.();
    inputRef.value?.focus?.();
    const native = resolveNativeInput();
    if (!native) return;
    if (document.activeElement !== native) {
      native.focus({ preventScroll: true });
    }
    if (!select || userTyped || !native.value) return;
    native.setSelectionRange(0, native.value.length);
    native.select();
    if (isKeywordFullySelected(native)) didSelectOnOpen = true;
  } finally {
    pinningFocus = false;
  }
}

/** 本轮是否还要全选预填词 */
function shouldSelectKeyword(): boolean {
  if (userTyped || didSelectOnOpen) return false;
  return Boolean(keyword.value);
}

/** 浮层还开着就把焦点钉回搜索框；预填未全选则补选 */
function ensureSearchFocused() {
  if (!visible.value || pinningFocus) return;
  const native = resolveNativeInput();
  if (!native) {
    pinSearchFocus(false);
    return;
  }
  const focused = isSearchFocusTarget(document.activeElement);
  const needSelect =
    shouldSelectKeyword() && Boolean(native.value) && !isKeywordFullySelected(native);
  if (focused && !needSelect) {
    props.command?.executeHideCursor?.();
    return;
  }
  pinSearchFocus(needSelect);
}

/** 浮层打开期间持续抢焦，直到关掉 */
function startFocusGuard() {
  stopFocusGuard();
  ensureSearchFocused();
  focusGuardTimer = setInterval(() => {
    ensureSearchFocused();
  }, 80);
}

/** 打开或刷新：带入预填词、全选并钉住搜索焦点 */
function hydrateFromOpen() {
  hydrating = true;
  userTyped = false;
  didSelectOnOpen = false;
  keyword.value = props.seedKeyword ?? '';
  activeIndex.value = 0;
  props.command?.executeHideCursor?.();
  props.command?.executeBlur?.();
  startFocusGuard();
  void nextTick(() => {
    pinSearchFocus(Boolean(keyword.value));
    hydrating = false;
  });
  void loadCatalog().then(() => {
    if (!visible.value) return;
    activeIndex.value = 0;
    // 目录回来只补钉，用户已改过的搜索词不再全选
    pinSearchFocus(shouldSelectKeyword());
  });
}

/** 关闭浮层 */
function close() {
  visible.value = false;
}

/** 选中并插入 */
function pick(field: EmrMetadataField) {
  emit('select', field);
  close();
}

/** 确认当前高亮项 */
function confirmActive() {
  const field = flatFields.value[activeIndex.value];
  if (!field) return;
  pick(field);
}

/** 上下移动高亮；循环边界 */
function moveActive(delta: number) {
  const total = flatFields.value.length;
  if (!total) return;
  activeIndex.value = (activeIndex.value + delta + total) % total;
  void nextTick(() => {
    const el = panelRef.value?.querySelector<HTMLElement>(
      `.meta-qi-item[data-index="${activeIndex.value}"]`,
    );
    el?.scrollIntoView({ block: 'nearest' });
  });
}

/**
 * document 捕获键盘：即使焦点仍在 canvas agent，方向键/回车/Esc 也归浮层。
 * 可打印字符若焦点不在搜索框，先抢焦再放行输入。
 */
function onDocKeydown(evt: KeyboardEvent) {
  if (!visible.value || evt.isComposing) return;

  // 浮层已开再按 F2：抢回搜索焦点，有内容则全选
  if (evt.key === 'F2' || evt.code === 'F2') {
    evt.preventDefault();
    evt.stopPropagation();
    userTyped = false;
    didSelectOnOpen = false;
    props.command?.executeHideCursor?.();
    pinSearchFocus(Boolean(keyword.value));
    return;
  }

  if (evt.key === 'Escape') {
    evt.preventDefault();
    evt.stopPropagation();
    close();
    return;
  }

  // Tab 不离开搜索框
  if (evt.key === 'Tab') {
    evt.preventDefault();
    evt.stopPropagation();
    ensureSearchFocused();
    return;
  }

  if (evt.key === 'ArrowDown') {
    evt.preventDefault();
    evt.stopPropagation();
    moveActive(1);
    return;
  }
  if (evt.key === 'ArrowUp') {
    evt.preventDefault();
    evt.stopPropagation();
    moveActive(-1);
    return;
  }
  if (evt.key === 'Enter') {
    evt.preventDefault();
    evt.stopPropagation();
    confirmActive();
    return;
  }

  // 焦点还在画布时：拦截输入进搜索框，避免误改正文
  if (isFocusInsidePanel()) return;
  if (evt.ctrlKey || evt.metaKey || evt.altKey) return;
  if (evt.key === 'Backspace') {
    evt.preventDefault();
    evt.stopPropagation();
    keyword.value = keyword.value.slice(0, -1);
    userTyped = true;
    pinSearchFocus(false);
    return;
  }
  if (evt.key.length === 1) {
    evt.preventDefault();
    evt.stopPropagation();
    keyword.value += evt.key;
    userTyped = true;
    pinSearchFocus(false);
  }
}

/** 点浮层外关闭 */
function onDocPointerDown(evt: MouseEvent) {
  if (!visible.value) return;
  const target = evt.target;
  if (!(target instanceof Node)) return;
  if (panelRef.value?.contains(target)) return;
  close();
}

/**
 * 焦点逃到画布或浮层其它控件时钉回搜索框（ElInput 内部除外）。
 * 不重选，以免冲掉正在输入。
 */
function onDocFocusIn(evt: FocusEvent) {
  if (!visible.value || pinningFocus) return;
  if (isSearchFocusTarget(evt.target)) return;
  ensureSearchFocused();
}

/** 搜索框失焦：浮层仍开则钉回（关闭瞬间不抢） */
function onSearchBlur() {
  if (!visible.value) return;
  void nextTick(() => {
    if (!visible.value) return;
    ensureSearchFocused();
  });
}

/** 点浮层：挡住画布抢焦，并钉回搜索（点列表项不让按钮抢走焦点） */
function onPanelPointerDown(evt: MouseEvent) {
  props.command?.executeHideCursor?.();
  const target = evt.target;
  if (target instanceof HTMLElement && target.closest('.meta-qi-item, .meta-qi-float__close')) {
    evt.preventDefault();
  }
  if (!isSearchFocusTarget(target)) {
    ensureSearchFocused();
  }
}

/** 绑定/解绑 document 监听 */
function bindDocListeners() {
  if (docListenBound) return;
  document.addEventListener('keydown', onDocKeydown, true);
  document.addEventListener('mousedown', onDocPointerDown, true);
  document.addEventListener('focusin', onDocFocusIn, true);
  docListenBound = true;
}

/** 解绑 document 监听 */
function unbindDocListeners() {
  if (!docListenBound) return;
  document.removeEventListener('keydown', onDocKeydown, true);
  document.removeEventListener('mousedown', onDocPointerDown, true);
  document.removeEventListener('focusin', onDocFocusIn, true);
  docListenBound = false;
}

watch(
  () => props.modelValue,
  (open) => {
    if (!open) {
      stopFocusGuard();
      unbindDocListeners();
      return;
    }
    bindDocListeners();
    hydrateFromOpen();
  },
  { flush: 'post' },
);

/** 已打开时再按快捷键：抢回搜索焦点；有内容则全选 */
watch(
  () => props.openSession,
  () => {
    if (!props.modelValue) return;
    userTyped = false;
    didSelectOnOpen = false;
    props.command?.executeHideCursor?.();
    pinSearchFocus(Boolean(keyword.value));
  },
);

watch(keyword, () => {
  activeIndex.value = 0;
  if (!hydrating && visible.value) userTyped = true;
});

onBeforeUnmount(() => {
  stopFocusGuard();
  unbindDocListeners();
});
</script>

<template>
  <Teleport to="body">
    <div
      v-if="visible"
      ref="panelRef"
      class="meta-qi-float"
      role="dialog"
      aria-label="插入元数据"
      :style="{ left: `${pos.left}px`, top: `${pos.top}px` }"
      @mousedown="onPanelPointerDown"
    >
      <header class="meta-qi-float__head">
        <div>
          <div class="meta-qi-float__title">插入元数据</div>
          <div class="meta-qi-float__hint">↑↓ 选择 · Enter 插入 · Esc 关闭</div>
        </div>
        <button
          type="button"
          class="meta-qi-float__close"
          tabindex="-1"
          aria-label="关闭"
          @click="close"
        >
          <ElIcon :size="16"><Close /></ElIcon>
        </button>
      </header>
      <div class="meta-qi-float__search">
        <ElInput
          ref="inputRef"
          v-model="keyword"
          clearable
          placeholder="搜索名称 / 编码"
          @blur="onSearchBlur"
        />
      </div>
      <div class="meta-qi-float__list" v-loading="loading">
        <div v-if="!flatFields.length" class="meta-qi-float__empty">无匹配字段</div>
        <section v-for="g in groupedRows" :key="g.group" class="meta-qi-group">
          <div class="meta-qi-group__label">{{ g.group }}</div>
          <button
            v-for="row in g.rows"
            :key="row.field.fieldKey"
            type="button"
            class="meta-qi-item"
            tabindex="-1"
            :class="{ 'is-active': activeIndex === row.index }"
            :data-index="row.index"
            @click="pick(row.field)"
            @mouseenter="activeIndex = row.index"
          >
            <span
              class="meta-qi-item__dot"
              :class="row.field.editable ? 'is-edit' : 'is-lock'"
            />
            <span class="meta-qi-item__main">
              <span class="meta-qi-item__label">{{ row.field.label }}</span>
              <span class="meta-qi-item__key">{{ row.field.fieldKey }}</span>
            </span>
            <span
              class="meta-qi-item__badge"
              :class="row.field.editable ? 'is-edit' : 'is-lock'"
            >
              {{ row.field.editable ? '可改' : '只读' }}
            </span>
          </button>
        </section>
      </div>
    </div>
  </Teleport>
</template>
