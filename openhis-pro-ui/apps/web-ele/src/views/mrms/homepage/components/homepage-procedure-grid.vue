<script setup lang="ts">
import type { ProcedureLineDto } from '#/api/mrms/types';
import type { ApiOptionItem } from '#/types/api-response';
import type { ProcedurePickPayload } from './mrms-procedure-picker.vue';

import { onMounted, ref, watch } from 'vue';

import {
  ElButton,
  ElDatePicker,
  ElInput,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
} from 'element-plus';

import {
  ANST_MTD_OPTIONS,
  MAIN_OPRN_FLAG_OPTIONS,
  OPRN_LEVEL_OPTIONS,
  resolveIncisionHealDisplay,
  resolveOptionLabel,
  SINC_HEAL_LV_PAPER_LABEL,
} from '../../mrms.constants';
import { useSelectOptionKeywordFilter } from '#/composables/use-select-option-keyword-filter';

import { HOMEPAGE_EMPTY_DISPLAY } from '../homepage.constants';
import { displayHomepageEmpty, newProcedureRow } from '../homepage-form.util';
import { loadHomepageProcedureOptions } from '../services/load-homepage-procedure-options';
import MrmsProcedurePicker from './mrms-procedure-picker.vue';

defineOptions({ name: 'HomepageProcedureGrid' });

interface Props {
  readonly?: boolean;
  /** 住院就诊主键；用于拉麻醉室医师下拉（与开麻醉医嘱 Init 同池） */
  encounterId?: string;
}

const props = withDefaults(defineProps<Props>(), {
  readonly: false,
  encounterId: '',
});

const rows = defineModel<ProcedureLineDto[]>('modelValue', { default: () => [] });

const emit = defineEmits<{
  dirty: [];
}>();

const levelOptions = ref<ApiOptionItem[]>([]);
const incisionHealOptions = ref<ApiOptionItem[]>([]);
const anesthesiaMethodOptions = ref<ApiOptionItem[]>([]);
const practitionerOptions = ref<ApiOptionItem[]>([]);
const nurseOptions = ref<ApiOptionItem[]>([]);
const anesthetistOptions = ref<ApiOptionItem[]>([]);
/** 麻醉医师：按姓名/拼音/五笔过滤（局麻可选临床住院医生） */
const {
  displayedOptions: displayedAnesthetistOptions,
  filterMethod: filterAnesthetistOptions,
  onVisibleChange: onAnesthetistSelectVisibleChange,
} = useSelectOptionKeywordFilter(anesthetistOptions);
/** 已成功用非空 encounterId 拉过麻醉室池则不再因同值重入 */
const loadedAnesthEncounterId = ref('');

/** 手术选码弹窗 */
const procedurePickerVisible = ref(false);
/** 当前正在选码的手术行 */
const procedurePickTarget = ref<null | ProcedureLineDto>(null);

/**
 * 加载手术行字典与人员下拉；有就诊主键时巡回护士/麻醉医师与手麻 Init 同池。
 *
 * @param encounterId 住院就诊主键；可空（空时缺巡回护士池，麻醉医师回落出诊医生）
 */
async function refreshProcedureOptions(encounterId?: string) {
  try {
    const bundle = await loadHomepageProcedureOptions(encounterId);
    levelOptions.value = bundle.levelOptions;
    incisionHealOptions.value = bundle.incisionHealOptions;
    anesthesiaMethodOptions.value = bundle.anesthesiaMethodOptions;
    practitionerOptions.value = bundle.practitionerOptions;
    nurseOptions.value = bundle.nurseOptions;
    anesthetistOptions.value = bundle.anesthetistOptions;
    const key = String(encounterId ?? '').trim();
    // 仅在本次确实带就诊拉过麻醉池时记键，便于主档回填 encounterId 后补拉
    if (key) {
      loadedAnesthEncounterId.value = key;
    }
  } catch {
    levelOptions.value = [];
    incisionHealOptions.value = [];
    anesthesiaMethodOptions.value = [];
    practitionerOptions.value = [];
    nurseOptions.value = [];
    anesthetistOptions.value = [];
  }
}

/** 进页先拉一版（encounterId 可能尚未从主档回填） */
onMounted(async () => {
  await refreshProcedureOptions(props.encounterId);
});

// 按 caseRecordId 打开时 encounterId 常晚于挂载才从主档回填，须补拉麻醉室医师池
watch(
  () => String(props.encounterId ?? '').trim(),
  async (next) => {
    // 空就诊：保持当前选项（可能是出诊医生回落），不反复清空
    if (!next) {
      return;
    }
    // 同就诊已拉过：避免无谓重入
    if (next === loadedAnesthEncounterId.value) {
      return;
    }
    await refreshProcedureOptions(next);
  },
);

/** 标记脏数据 */
function markDirty() {
  emit('dirty');
}

/** 新增手术行 */
function handleAdd() {
  const nextSort = (rows.value?.length ?? 0) + 1;
  const list = [...(rows.value ?? [])];
  list.push(newProcedureRow(nextSort));
  rows.value = list;
  markDirty();
}

/** 按当前顺序重写 sortNo（1 起） */
function reindex(list: ProcedureLineDto[]) {
  list.forEach((row, i) => {
    row.sortNo = i + 1;
  });
}

/** 删除手术行 */
function handleRemove(index: number) {
  const list = [...(rows.value ?? [])];
  list.splice(index, 1);
  reindex(list);
  rows.value = list;
  markDirty();
}

/**
 * 上移/下移手术行（与诊断出院组同构）。
 *
 * @param index 当前行下标
 * @param direction -1 上移 / 1 下移
 */
function handleMove(index: number, direction: -1 | 1) {
  const list = [...(rows.value ?? [])];
  const target = index + direction;
  if (target < 0 || target >= list.length) {
    return;
  }
  const current = list[index];
  const neighbor = list[target];
  if (!current || !neighbor) {
    return;
  }
  list[index] = neighbor;
  list[target] = current;
  reindex(list);
  rows.value = list;
  markDirty();
}

/**
 * 手术时间变更：同步 oprnDate（YYYY-MM-DD），供 4401 日期列。
 *
 * @param row 手术行
 */
function handleOprnTimeChange(row: ProcedureLineDto) {
  const raw = String(row.oprnTime ?? '').trim();
  if (raw.length >= 10) {
    row.oprnDate = raw.slice(0, 10);
  }
  markDirty();
}

/**
 * 打开手术选码弹窗（绑定当前行）。
 *
 * @param row 手术行
 */
function openProcedurePicker(row: ProcedureLineDto) {
  if (props.readonly) {
    return;
  }
  procedurePickTarget.value = row;
  procedurePickerVisible.value = true;
}

/**
 * 弹窗确认：同步编码与名称到目标行。
 *
 * @param payload 选码结果
 */
function handleProcedureConfirm(payload: ProcedurePickPayload) {
  const row = procedurePickTarget.value;
  procedurePickTarget.value = null;
  if (!row) {
    return;
  }
  row.oprnOprtCode = payload.code;
  row.oprnOprtName = payload.name;
  markDirty();
}

/**
 * 清空手术选码。
 *
 * @param row 手术行
 */
function handleProcedureClear(row: ProcedureLineDto) {
  row.oprnOprtCode = '';
  row.oprnOprtName = '';
  markDirty();
}

/**
 * 主手术「是/否」变更：落库 1/0；选「是」时其余行自动改「否」（至多一条主手术）。
 *
 * @param row 当前行
 * @param value 选中值 1/0
 */
function handleMainOprnChange(row: ProcedureLineDto, value: string) {
  const flag = String(value ?? '').trim();
  row.mainOprnFlag = flag === '1' ? '1' : '0';
  // 选「是」时清空其他行主手术，避免保存被 EX-MRMS-HP-PR-203 拦截
  if (row.mainOprnFlag === '1') {
    for (const other of rows.value ?? []) {
      if (other !== row) {
        other.mainOprnFlag = '0';
      }
    }
  }
  markDirty();
}

/**
 * 切口愈合等级变更：国标纸表单列组合码（医保 sinc_heal_lv_code）。
 * 同时写入 healGradeCode（4401 真源）与 oprnIncisionCode（历史双列兼容）。
 *
 * @param row 手术行
 * @param value 选中码
 */
function handleIncisionHealChange(row: ProcedureLineDto, value: null | string | undefined) {
  const code = String(value ?? '').trim();
  row.healGradeCode = code;
  row.oprnIncisionCode = code;
  markDirty();
}

/**
 * 选项码 → 展示名；未知码回落纸表/静态字典，再回落原文。
 *
 * @param code 字典码或姓名
 * @param options 下拉
 * @param kind 手术规范字段种类（用于静态回落）
 */
function displayOptionLabel(
  code?: string,
  options: ApiOptionItem[] = [],
  kind?: 'anst' | 'heal' | 'level',
): string {
  const raw = String(code ?? '').trim();
  if (!raw) {
    return HOMEPAGE_EMPTY_DISPLAY;
  }
  const hit = options.find((opt) => String(opt.value) === raw);
  if (hit?.label) {
    return hit.label;
  }
  // 术语未加载时：切口愈合用纸表 I/甲；级别/麻醉用静态表
  if (kind === 'heal') {
    const paper = SINC_HEAL_LV_PAPER_LABEL[raw];
    if (paper) {
      return paper;
    }
  }
  if (kind === 'level') {
    const label = resolveOptionLabel(OPRN_LEVEL_OPTIONS, raw);
    if (label && label !== raw) {
      return label;
    }
  }
  if (kind === 'anst') {
    const label = resolveOptionLabel(ANST_MTD_OPTIONS, raw);
    if (label && label !== raw) {
      return label;
    }
  }
  return raw;
}

/**
 * 切口愈合等级只读展示：组合码单值，禁止 11/11。
 *
 * @param row 手术行
 */
function displayIncisionHeal(row: ProcedureLineDto): string {
  const text = resolveIncisionHealDisplay(row.oprnIncisionCode, row.healGradeCode);
  if (!text) {
    return HOMEPAGE_EMPTY_DISPLAY;
  }
  const code = String(row.healGradeCode || row.oprnIncisionCode || '').trim();
  const fromDict = incisionHealOptions.value.find((opt) => String(opt.value) === code);
  if (fromDict?.label) {
    return fromDict.label;
  }
  return text;
}

/**
 * 下拉选项：历史手填值不在字典时临时插入，避免回显空白。
 *
 * @param current 当前值
 * @param options 基础选项
 */
function optionsWithCurrent(current: string | undefined, options: ApiOptionItem[]): ApiOptionItem[] {
  const raw = String(current ?? '').trim();
  if (!raw) {
    return options;
  }
  if (options.some((opt) => String(opt.value) === raw)) {
    return options;
  }
  return [{ label: raw, value: raw }, ...options];
}

/**
 * 主手术只读展示：1→是，0→否。
 *
 * @param flag 主手术标志
 */
function displayMainOprn(flag?: string): string {
  if (flag === '1') {
    return '是';
  }
  if (flag === '0') {
    return '否';
  }
  return displayHomepageEmpty(flag);
}
</script>

<template>
  <div class="hp-proc-grid">
    <div v-if="!props.readonly" class="mb-2 flex justify-end">
      <ElButton type="primary" size="small" @click="handleAdd">新增手术</ElButton>
    </div>
    <ElTable :data="rows" border>
      <ElTableColumn type="index" label="序号" width="72" align="center" class-name="hp-col-index" label-class-name="hp-col-index" />
      <ElTableColumn label="编码" width="140" align="center">
        <template #default="{ row }">
          <span>{{ displayHomepageEmpty(row.oprnOprtCode) }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn label="手术操作名称" min-width="220">
        <template #default="{ row }">
          <ElInput
            v-if="!props.readonly"
            :model-value="row.oprnOprtName"
            readonly
            clearable
            size="small"
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            class="cursor-pointer"
            @click="openProcedurePicker(row)"
            @clear="handleProcedureClear(row)"
          />
          <span v-else>{{ displayHomepageEmpty(row.oprnOprtName) }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn label="手术时间" width="178" align="center">
        <template #default="{ row }">
          <ElDatePicker
            v-model="row.oprnTime"
            type="datetime"
            size="small"
            value-format="YYYY-MM-DD HH:mm:ss"
            :disabled="props.readonly"
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            style="width: 100%"
            @change="handleOprnTimeChange(row)"
          />
        </template>
      </ElTableColumn>
      <ElTableColumn label="麻醉开始" width="178" align="center">
        <template #default="{ row }">
          <ElDatePicker
            v-model="row.anstStartTime"
            type="datetime"
            size="small"
            value-format="YYYY-MM-DD HH:mm:ss"
            :disabled="props.readonly"
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            style="width: 100%"
            @change="markDirty"
          />
        </template>
      </ElTableColumn>
      <ElTableColumn label="麻醉结束" width="178" align="center">
        <template #default="{ row }">
          <ElDatePicker
            v-model="row.anstEndTime"
            type="datetime"
            size="small"
            value-format="YYYY-MM-DD HH:mm:ss"
            :disabled="props.readonly"
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            style="width: 100%"
            @change="markDirty"
          />
        </template>
      </ElTableColumn>
      <ElTableColumn label="级别" width="110" align="center">
        <template #default="{ row }">
          <ElSelect
            v-if="!props.readonly"
            v-model="row.oprnLevelCode"
            size="small"
            clearable
            filterable
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            class="w-full"
            @change="markDirty"
          >
            <ElOption
              v-for="opt in optionsWithCurrent(row.oprnLevelCode, levelOptions)"
              :key="String(opt.value)"
              :label="opt.label"
              :value="String(opt.value)"
            />
          </ElSelect>
          <span v-else>{{ displayOptionLabel(row.oprnLevelCode, levelOptions, 'level') }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn label="切口愈合等级" width="200" align="center">
        <template #default="{ row }">
          <ElSelect
            v-if="!props.readonly"
            :model-value="row.healGradeCode || row.oprnIncisionCode"
            size="small"
            clearable
            filterable
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            class="w-full"
            @change="(v: string) => handleIncisionHealChange(row, v)"
          >
            <ElOption
              v-for="opt in optionsWithCurrent(
                row.healGradeCode || row.oprnIncisionCode,
                incisionHealOptions,
              )"
              :key="'heal-' + opt.value"
              :label="opt.label"
              :value="String(opt.value)"
            />
          </ElSelect>
          <span v-else>{{ displayIncisionHeal(row) }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn label="麻醉" width="120" align="center">
        <template #default="{ row }">
          <ElSelect
            v-if="!props.readonly"
            v-model="row.anstWayCode"
            size="small"
            clearable
            filterable
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            class="w-full"
            @change="markDirty"
          >
            <ElOption
              v-for="opt in optionsWithCurrent(row.anstWayCode, anesthesiaMethodOptions)"
              :key="'anst-' + opt.value"
              :label="opt.label"
              :value="String(opt.value)"
            />
          </ElSelect>
          <span v-else>{{
            displayOptionLabel(row.anstWayCode, anesthesiaMethodOptions, 'anst')
          }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn label="术者" width="110" align="center">
        <template #default="{ row }">
          <ElSelect
            v-if="!props.readonly"
            v-model="row.operDrName"
            size="small"
            clearable
            filterable
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            class="w-full"
            @change="markDirty"
          >
            <ElOption
              v-for="opt in optionsWithCurrent(row.operDrName, practitionerOptions)"
              :key="'op-' + opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
          <span v-else>{{ displayHomepageEmpty(row.operDrName) }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn label="一助" width="110" align="center">
        <template #default="{ row }">
          <ElSelect
            v-if="!props.readonly"
            v-model="row.asit1Name"
            size="small"
            clearable
            filterable
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            class="w-full"
            @change="markDirty"
          >
            <ElOption
              v-for="opt in optionsWithCurrent(row.asit1Name, practitionerOptions)"
              :key="'a1-' + opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
          <span v-else>{{ displayHomepageEmpty(row.asit1Name) }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn label="二助" width="110" align="center">
        <template #default="{ row }">
          <ElSelect
            v-if="!props.readonly"
            v-model="row.asit2Name"
            size="small"
            clearable
            filterable
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            class="w-full"
            @change="markDirty"
          >
            <ElOption
              v-for="opt in optionsWithCurrent(row.asit2Name, practitionerOptions)"
              :key="'a2-' + opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
          <span v-else>{{ displayHomepageEmpty(row.asit2Name) }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn label="巡回护士" width="120" align="center">
        <template #default="{ row }">
          <ElSelect
            v-if="!props.readonly"
            v-model="row.nurseName"
            size="small"
            clearable
            filterable
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            class="w-full"
            @change="markDirty"
          >
            <ElOption
              v-for="opt in optionsWithCurrent(row.nurseName, nurseOptions)"
              :key="'n-' + opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
          <span v-else>{{ displayHomepageEmpty(row.nurseName) }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn label="麻醉医师" width="110" align="center">
        <template #default="{ row }">
          <ElSelect
            v-if="!props.readonly"
            v-model="row.anstDrName"
            size="small"
            clearable
            filterable
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            class="w-full"
            :filter-method="filterAnesthetistOptions"
            @visible-change="onAnesthetistSelectVisibleChange"
            @change="markDirty"
          >
            <ElOption
              v-for="opt in optionsWithCurrent(row.anstDrName, displayedAnesthetistOptions)"
              :key="'an-' + opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
          <span v-else>{{ displayHomepageEmpty(row.anstDrName) }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn label="主手术" width="88" align="center">
        <template #default="{ row }">
          <ElSelect
            v-if="!props.readonly"
            :model-value="row.mainOprnFlag || '0'"
            size="small"
            :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            class="w-full"
            @change="(v: string) => handleMainOprnChange(row, v)"
          >
            <ElOption
              v-for="opt in MAIN_OPRN_FLAG_OPTIONS"
              :key="String(opt.value)"
              :label="opt.label"
              :value="String(opt.value)"
            />
          </ElSelect>
          <span v-else>{{ displayMainOprn(row.mainOprnFlag) }}</span>
        </template>
      </ElTableColumn>
      <ElTableColumn v-if="!props.readonly" label="操作" width="156" align="center" fixed="right">
        <template #default="{ $index }">
          <ElButton link type="primary" :disabled="$index <= 0" @click="handleMove($index, -1)">
            上移
          </ElButton>
          <ElButton
            link
            type="primary"
            :disabled="$index >= (rows?.length ?? 0) - 1"
            @click="handleMove($index, 1)"
          >
            下移
          </ElButton>
          <ElButton link type="danger" @click="handleRemove($index)">删除</ElButton>
        </template>
      </ElTableColumn>
    </ElTable>

    <MrmsProcedurePicker
      v-model="procedurePickerVisible"
      @confirm="handleProcedureConfirm"
    />
  </div>
</template>
