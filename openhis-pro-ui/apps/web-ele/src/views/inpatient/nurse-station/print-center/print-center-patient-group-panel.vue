<script setup lang="ts">
import type { PrintColumnDef } from './doc-registry';
import type { PrintPendingRow } from './print-center.types';

import { computed } from 'vue';

import { buildPrintCenterPatientGroups } from './build-patient-groups';

defineOptions({
  name: 'PrintCenterPatientGroupPanel',
});

const props = defineProps<{
  rows: PrintPendingRow[];
  /** 项目列（不含床号/患者；床号、患者分列固定靠前） */
  columns: PrintColumnDef[];
  selectedIds: string[];
  /** 内容列是否折行 */
  wrapTitle?: boolean;
}>();

const emit = defineEmits<{
  'update:selectedIds': [ids: string[]];
}>();

const selectedIdSet = computed(() => new Set(props.selectedIds));

const groups = computed(() => buildPrintCenterPatientGroups(props.rows));

/** 首列（通常为标签内容）与勾选贴在一起；其余列照常 */
const leadColumn = computed(() => props.columns[0] ?? null);
const restColumns = computed(() => props.columns.slice(1));

/** 表头总列数：床号 + 患者 + 项目列 */
const colCount = computed(() => 2 + props.columns.length);

/** 读行字段展示文案 */
function cellText(row: PrintPendingRow, key: PrintColumnDef['key']): string {
  const value = row[key];
  if (value == null || value === '') {
    return '—';
  }
  return String(value);
}

/** 长临 Tag 色 */
function therapyTagType(code?: string): 'info' | 'primary' | 'warning' {
  const normalized = String(code ?? '')
    .trim()
    .toUpperCase();
  if (normalized === 'LONG_TERM') {
    return 'primary';
  }
  if (normalized === 'TEMPORARY') {
    return 'warning';
  }
  return 'info';
}

/** 业务状态 Tag 色 */
function statusTagType(row: PrintPendingRow): 'info' | 'warning' {
  if (
    row.statusCode === 'pending' ||
    row.statusCode === 'ready' ||
    row.statusCode === 'executable'
  ) {
    return 'warning';
  }
  return 'info';
}

function isRowSelected(id: string): boolean {
  return selectedIdSet.value.has(id);
}

function setSelectedIds(ids: string[]) {
  emit('update:selectedIds', ids);
}

function toggleRow(rowId: string, checked: boolean) {
  const next = new Set(selectedIdSet.value);
  if (checked) {
    next.add(rowId);
  } else {
    next.delete(rowId);
  }
  setSelectedIds([...next]);
}

/** 行点击切换勾选 */
function handleRowClick(row: PrintPendingRow) {
  toggleRow(row.id, !isRowSelected(row.id));
}

/** 点床号/患者：整组全选或全不选 */
function handleGroupHeaderClick(group: (typeof groups.value)[number]) {
  const ids = group.rows.map((row) => row.id);
  const allSelected = ids.length > 0 && ids.every((id) => selectedIdSet.value.has(id));
  const next = new Set(selectedIdSet.value);
  for (const id of ids) {
    if (allSelected) {
      next.delete(id);
    } else {
      next.add(id);
    }
  }
  setSelectedIds([...next]);
}
</script>

<template>
  <!-- 床号/患者分列靠前顶对齐；勾选贴项目；组间浅分隔（对齐发药扁平面） -->
  <div class="pc-patient-list">
    <table class="pc-patient-list__table">
      <thead>
        <tr>
          <th class="pc-patient-list__col-bed" scope="col">床号</th>
          <th class="pc-patient-list__col-name" scope="col">患者</th>
          <th
            v-if="leadColumn"
            scope="col"
            class="pc-patient-list__col-lead"
            :style="{
              width: leadColumn.width ? `${leadColumn.width}px` : undefined,
              minWidth: leadColumn.minWidth ? `${leadColumn.minWidth}px` : undefined,
              textAlign: leadColumn.align ?? 'left',
            }"
          >
            {{ leadColumn.label }}
          </th>
          <th
            v-for="col in restColumns"
            :key="col.key"
            scope="col"
            :style="{
              width: col.width ? `${col.width}px` : undefined,
              minWidth: col.minWidth ? `${col.minWidth}px` : undefined,
              textAlign: col.align ?? 'left',
            }"
          >
            {{ col.label }}
          </th>
        </tr>
      </thead>
      <tbody v-for="(group, groupIndex) in groups" :key="group.key">
        <tr
          v-for="(row, rowIndex) in group.rows"
          :key="row.id"
          class="pc-patient-list__row"
          :class="{
            'is-selected': isRowSelected(row.id),
            'is-first': rowIndex === 0,
            'is-last': rowIndex === group.rows.length - 1,
          }"
          @click="handleRowClick(row)"
        >
          <td
            v-if="rowIndex === 0"
            class="pc-patient-list__merge-cell"
            :rowspan="group.rows.length"
            @click.stop="handleGroupHeaderClick(group)"
          >
            {{ group.bedNo }}
          </td>
          <td
            v-if="rowIndex === 0"
            class="pc-patient-list__merge-cell"
            :rowspan="group.rows.length"
            @click.stop="handleGroupHeaderClick(group)"
          >
            {{ group.patientName }}
          </td>
          <td
            v-if="leadColumn"
            class="pc-patient-list__lead-cell"
            :class="{ 'pc-patient-list__cell-wrap': wrapTitle && leadColumn.key === 'title' }"
            :style="{ textAlign: leadColumn.align ?? 'left' }"
          >
            <div class="pc-patient-list__lead">
              <ElCheckbox
                class="pc-patient-list__check"
                :model-value="isRowSelected(row.id)"
                @click.stop
                @update:model-value="
                  (val: boolean | string | number) => toggleRow(row.id, val === true)
                "
              />
              <div class="pc-patient-list__lead-body">
                <template v-if="leadColumn.key === 'therapyTypeText'">
                  <ElTag
                    v-if="row.therapyTypeText"
                    size="small"
                    :type="therapyTagType(row.therapyTypeCode)"
                  >
                    {{ row.therapyTypeText }}
                  </ElTag>
                  <span v-else>—</span>
                </template>
                <template v-else-if="leadColumn.key === 'urgencyText'">
                  <ElTag v-if="row.urgencyText" size="small" type="danger">
                    {{ row.urgencyText }}
                  </ElTag>
                  <span v-else>—</span>
                </template>
                <template v-else-if="leadColumn.key === 'statusText'">
                  <ElTag size="small" :type="statusTagType(row)">
                    {{ row.statusText }}
                  </ElTag>
                </template>
                <template v-else-if="leadColumn.key === 'printStatusText'">
                  <ElTag
                    size="small"
                    :type="row.printStatusCode === 'printed' ? 'success' : 'warning'"
                  >
                    {{ row.printStatusText || '未打印' }}
                  </ElTag>
                </template>
                <template v-else-if="leadColumn.key === 'title' && wrapTitle">
                  <span class="print-center-cell-wrap">{{ cellText(row, leadColumn.key) }}</span>
                </template>
                <template v-else>
                  {{ cellText(row, leadColumn.key) }}
                </template>
              </div>
            </div>
          </td>
          <td
            v-for="col in restColumns"
            :key="col.key"
            :style="{ textAlign: col.align ?? 'left' }"
            :class="{ 'pc-patient-list__cell-wrap': wrapTitle && col.key === 'title' }"
          >
            <template v-if="col.key === 'therapyTypeText'">
              <ElTag
                v-if="row.therapyTypeText"
                size="small"
                :type="therapyTagType(row.therapyTypeCode)"
              >
                {{ row.therapyTypeText }}
              </ElTag>
              <span v-else>—</span>
            </template>
            <template v-else-if="col.key === 'urgencyText'">
              <ElTag v-if="row.urgencyText" size="small" type="danger">
                {{ row.urgencyText }}
              </ElTag>
              <span v-else>—</span>
            </template>
            <template v-else-if="col.key === 'statusText'">
              <ElTag size="small" :type="statusTagType(row)">
                {{ row.statusText }}
              </ElTag>
            </template>
            <template v-else-if="col.key === 'printStatusText'">
              <ElTag
                size="small"
                :type="row.printStatusCode === 'printed' ? 'success' : 'warning'"
              >
                {{ row.printStatusText || '未打印' }}
              </ElTag>
            </template>
            <template v-else-if="col.key === 'title' && wrapTitle">
              <span class="print-center-cell-wrap">{{ cellText(row, col.key) }}</span>
            </template>
            <template v-else>
              {{ cellText(row, col.key) }}
            </template>
          </td>
        </tr>
        <tr v-if="groupIndex < groups.length - 1" class="pc-patient-list__gap" aria-hidden="true">
          <td :colspan="colCount"></td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
