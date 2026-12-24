<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';

import { ElButton, ElInput } from 'element-plus';

import {
  filterEmrMetadataFields,
  groupEmrMetadataFields,
  useEmrMetadataCatalog,
} from '#/emr-canvas/composables/use-emr-metadata-catalog';
import {
  writeEmrMetaDragData,
  type EmrMetadataField,
} from '#/emr-canvas/constants/emr-metadata';
import { isMetaChoiceField } from '#/emr-canvas/utils/prompt-meta-choice-display';
/** 外挂样式：院点 override 生产包 scoped 会丢，元数据芯片靠相对路径 css */
import './metadata-sidebar.css';

defineOptions({ name: 'MetadataSidebar' });

interface Props {
  canApply?: boolean;
  showApply?: boolean;
}

withDefaults(defineProps<Props>(), {
  canApply: false,
  showApply: true,
});

const emit = defineEmits<{
  insert: [field: EmrMetadataField, choiceDisplay?: 'select' | 'checkbox'];
  apply: [];
}>();

const keyword = ref('');
const openGroups = ref<Record<string, boolean>>({});
const { catalog, loading, loadCatalog } = useEmrMetadataCatalog();

/** 选项类芯片右键菜单（改展示方式后再插入） */
const ctxMenu = ref<null | {
  x: number;
  y: number;
  field: EmrMetadataField;
}>(null);

const groups = computed(() =>
  groupEmrMetadataFields(filterEmrMetadataFields(catalog.value, keyword.value)),
);

/** 默认展开前三个有字段的分组 */
function ensureDefaultOpenGroups() {
  const seen = new Set<string>();
  for (const item of catalog.value) {
    if (!seen.has(item.group)) {
      seen.add(item.group);
      openGroups.value[item.group] = seen.size <= 3;
    }
  }
}

/** 展开或收起元数据分组 */
function toggle(group: string) {
  openGroups.value[group] = !openGroups.value[group];
}

/** 芯片拖出：写入 MIME，松手时由编辑器落点插入 */
function onChipDragStart(evt: DragEvent, field: EmrMetadataField) {
  const dt = evt.dataTransfer;
  if (!dt) return;
  writeEmrMetaDragData(dt, field);
  closeCtxMenu();
}

/** 左键：直接插入（选项类默认下拉） */
function onChipClick(field: EmrMetadataField) {
  closeCtxMenu();
  emit('insert', field);
}

/** 右键选项类：弹出展示方式菜单 */
function onChipContextMenu(evt: MouseEvent, field: EmrMetadataField) {
  if (!isMetaChoiceField(field)) return;
  evt.preventDefault();
  evt.stopPropagation();
  ctxMenu.value = { x: evt.clientX, y: evt.clientY, field };
}

function closeCtxMenu() {
  ctxMenu.value = null;
}

function insertWithDisplay(display: 'select' | 'checkbox') {
  const menu = ctxMenu.value;
  if (!menu) return;
  emit('insert', menu.field, display);
  closeCtxMenu();
}

function onDocPointerDown(evt: MouseEvent) {
  if (!ctxMenu.value) return;
  const target = evt.target as HTMLElement | null;
  if (target?.closest?.('.meta-side__ctx')) return;
  closeCtxMenu();
}

onMounted(() => {
  document.addEventListener('pointerdown', onDocPointerDown, true);
  void loadCatalog().then(() => {
    ensureDefaultOpenGroups();
  });
});

onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', onDocPointerDown, true);
});
</script>

<template>
  <aside class="meta-side" aria-label="元数据字段" v-loading="loading">
    <header class="meta-side__head">
      <div class="meta-side__title">元数据</div>
      <p class="meta-side__hint">
        点击或拖拽插入（选项类默认下拉）；右键选项类可改展示方式
      </p>
    </header>
    <ElInput v-model="keyword" clearable placeholder="搜索名称 / 编码" />
    <div class="meta-side__list">
      <div v-if="!groups.length" class="meta-side__empty">无匹配字段</div>
      <section v-for="g in groups" :key="g.group" class="meta-group">
        <button type="button" class="meta-group__head" @click="toggle(g.group)">
          <span class="meta-group__caret" :class="{ 'is-open': openGroups[g.group] }">▾</span>
          <span class="meta-group__label">{{ g.group }}</span>
          <span class="meta-group__count">{{ g.fields.length }}</span>
        </button>
        <div v-show="openGroups[g.group]" class="meta-group__body">
          <button
            v-for="f in g.fields"
            :key="f.fieldKey"
            type="button"
            class="meta-chip"
            draggable="true"
            :title="
              isMetaChoiceField(f)
                ? `${f.label}（${f.fieldKey}）· 左键插入下拉，右键改展示`
                : `${f.label}（${f.fieldKey}）· 可拖入纸面`
            "
            @click="onChipClick(f)"
            @contextmenu="onChipContextMenu($event, f)"
            @dragstart="onChipDragStart($event, f)"
          >
            <span class="meta-chip__dot" :class="f.editable ? 'is-edit' : 'is-lock'" />
            <span class="meta-chip__label">{{ f.label }}</span>
            <span class="meta-chip__badge" :class="f.editable ? 'is-edit' : 'is-lock'">
              {{ f.editable ? '可改' : '只读' }}
            </span>
          </button>
        </div>
      </section>
    </div>
    <ElButton
      v-if="showApply"
      class="meta-side__apply"
      type="primary"
      plain
      :disabled="!canApply"
      @click="emit('apply')"
    >
      带入当前患者
    </ElButton>

    <Teleport to="body">
      <div
        v-if="ctxMenu"
        class="meta-side__ctx"
        :style="{ left: `${ctxMenu.x}px`, top: `${ctxMenu.y}px` }"
        role="menu"
      >
        <button type="button" class="meta-side__ctx-item" @click="insertWithDisplay('select')">
          插入为下拉选择
        </button>
        <button type="button" class="meta-side__ctx-item" @click="insertWithDisplay('checkbox')">
          插入为复选框
        </button>
      </div>
    </Teleport>
  </aside>
</template>
