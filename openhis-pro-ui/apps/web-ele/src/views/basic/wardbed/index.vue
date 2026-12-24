<script lang="ts" setup>
/**
 * 病区病房列表（L2）：树表（病区→病房→床位）+ 病区筛选，无分页。
 */
import type { WardBed, WardBedInitResponse } from '#/api/basic/ward-bed';

import { computed, onActivated, onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  deleteWardBedApi,
  disableWardBedApi,
  enableWardBedApi,
  getWardBedPageApi,
  getWardListApi,
  wardBedInitApi,
  WARD_BED_FORM_CODE,
  WARD_BED_STATUS_CODE,
} from '#/api/basic/ward-bed';
import { unwrapApiList } from '#/utils/api/unwrap-api-list';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({
  name: 'WardBedManage',
});

type WardBedRow = WardBed & {
  children?: WardBedRow[];
};

interface WardSection {
  ward: WardBedRow;
  rooms: WardBedRow[];
}

/** 树表行：附带层级文案与所属病区上下文 */
type WardBedTreeRow = WardBedRow & {
  children?: WardBedTreeRow[];
  __section?: WardSection;
  __subCount?: string;
  __orgNames?: string;
};

const loading = ref(false);
/** 病区下拉筛选；空表示全部病区。 */
const selectedWardId = ref<string>('');
const initOptions = ref<WardBedInitResponse>();
const organizationOptions = ref<Array<{ label: string; value: string }>>([]);
const allWards = ref<WardBedRow[]>([]);
const wardSections = ref<WardSection[]>([]);

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<WardBed & { id: string; roomParentId?: string }>>({});
const dialogParentWard = ref<WardBedRow | null>(null);
const dialogRoomList = ref<WardBedRow[]>([]);
const dialogLockFormEnum = ref(false);

const statusLabelMap = computed(() => {
  const map = new Map<string, string>();
  (initOptions.value?.locationStatusOptions || []).forEach((item) => {
    map.set(String(item.value), item.label);
  });
  return map;
});

/** 科室 id → 名称（病区挂靠展示） */
const organizationNameById = computed(() => {
  const map = new Map<string, string>();
  for (const item of organizationOptions.value) {
    map.set(item.value, item.label);
  }
  return map;
});

/**
 * 解析病区挂靠科室展示名（主挂靠 + 多选挂靠）。
 *
 * @param ward 病区行
 */
function formatWardOrganizationNames(ward: WardBedRow): string {
  const ids: string[] = [];
  if (Array.isArray(ward.organizationIds)) {
    for (const raw of ward.organizationIds) {
      const id = preserveApiIdForRequest(raw);
      if (id && !ids.includes(id)) {
        ids.push(id);
      }
    }
  }
  if (ids.length === 0) {
    const single = preserveApiIdForRequest(ward.organizationId);
    if (single) {
      ids.push(single);
    }
  }
  if (ids.length === 0) {
    return '--';
  }
  return ids
    .map((id) => organizationNameById.value.get(id) || id)
    .join('、');
}

/** 病区下拉选项（按名称）。 */
const wardSelectOptions = computed(() =>
  allWards.value
    .filter((ward) => ward.id)
    .map((ward) => ({
      label: ward.name || String(ward.id),
      value: String(ward.id),
    })),
);

/**
 * 按病区下拉过滤；未选/点叉清空则展示全部病区（树默认收起，点行展开）。
 */
const filteredSections = computed(() => {
  // clearable 清空时可能是 null/undefined，禁止对空值调 trim
  const raw = selectedWardId.value;
  if (raw === null || raw === undefined || String(raw).trim() === '') {
    return wardSections.value;
  }
  const wardId = String(raw).trim();
  return wardSections.value.filter((section) => String(section.ward.id) === wardId);
});

/** 树表数据：病区 → 病房 → 床位（不默认展开） */
const treeTableData = computed(() => {
  return filteredSections.value.map((section) => {
    const bedCount = section.rooms.reduce((sum, room) => sum + getRoomBedCount(room), 0);
    const wardNode: WardBedTreeRow = {
      ...section.ward,
      __section: section,
      __subCount: `${section.rooms.length} 间病房 · ${bedCount} 张床`,
      __orgNames: formatWardOrganizationNames(section.ward),
      children: section.rooms.map((room) => ({
        ...room,
        __section: section,
        __subCount: `${getRoomBedCount(room)} 张床`,
        __orgNames: '--',
        children: ((room.children as WardBedRow[] | undefined) || []).map((bed) => ({
          ...bed,
          __section: section,
          __subCount: '--',
          __orgNames: '--',
        })),
      })),
    };
    return wardNode;
  });
});

/** 空单元格统一 `--` */
function cellText(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '--';
  }
  return String(value);
}

/** 统计病房下床位数量（由下级床位节点汇总，非手工填报） */
function getRoomBedCount(room: WardBedRow) {
  const children = (room.children as WardBedRow[] | undefined) || [];
  return children.length;
}

/** 层级类型文案 */
function getLevelLabel(formEnum?: string) {
  if (formEnum === WARD_BED_FORM_CODE.WARD) return '病区';
  if (formEnum === WARD_BED_FORM_CODE.HOUSE) return '病房';
  if (formEnum === WARD_BED_FORM_CODE.BED) return '床位';
  return '--';
}

/** 状态标签类型 */
function getStatusTagType(statusEnum?: string) {
  return statusEnum === WARD_BED_STATUS_CODE.ACTIVE ? 'success' : 'warning';
}

/** 加载住院科室选项（仅供挂靠展示与编辑弹窗，不作列表入口） */
async function loadInitOptions() {
  const response = await wardBedInitApi();
  initOptions.value = response;
  organizationOptions.value = (response?.organizationOptions || []).map((item) => ({
    label: item.label,
    value: String(item.value),
  }));
}

/**
 * 将接口行归一化：雪花 ID 统一 string，避免比较/树表 row-key 异常。
 *
 * @param item 接口病区/病房/床位
 */
function normalizeWardBedRow(item: WardBed): WardBedRow {
  const id = preserveApiIdForRequest(item.id);
  const organizationId = preserveApiIdForRequest(item.organizationId);
  const parentId = preserveApiIdForRequest(item.parentId);
  const organizationIds = Array.isArray(item.organizationIds)
    ? item.organizationIds
        .map((raw) => preserveApiIdForRequest(raw))
        .filter((value): value is string => !!value)
    : undefined;
  const children = unwrapApiList<WardBed>(item.children).map((child) => normalizeWardBedRow(child));
  return {
    ...item,
    id,
    organizationId,
    organizationIds,
    parentId,
    children: children.length > 0 ? children : undefined,
  };
}

/** 拉取全院病区列表（不按科室入口过滤） */
async function loadWards() {
  const response = await getWardListApi();
  allWards.value = unwrapApiList<WardBed>(response).map((item) => normalizeWardBedRow(item));
  // 刷新后若当前下拉选中的病区已不存在，清空筛选
  if (
    selectedWardId.value &&
    !allWards.value.some((ward) => String(ward.id) === selectedWardId.value)
  ) {
    selectedWardId.value = '';
  }
}

/** 并行加载每个病区的病房与床位 */
async function loadWardSections() {
  const wards = allWards.value.filter((ward) => ward.id);
  if (!wards.length) {
    wardSections.value = [];
    return;
  }
  wardSections.value = await Promise.all(
    wards.map(async (ward) => {
      const wardId = String(ward.id);
      const rooms = unwrapApiList<WardBed>(await getWardBedPageApi({ id: wardId })).map((item) =>
        normalizeWardBedRow(item),
      );
      return { ward, rooms };
    }),
  );
}

/** 刷新整页数据 */
async function refreshAll() {
  loading.value = true;
  try {
    await loadInitOptions();
    await loadWards();
    await loadWardSections();
  } catch (error) {
    console.error('加载病区病房病床失败:', error);
    ElMessage.error('加载数据失败，请稍后重试');
  } finally {
    loading.value = false;
  }
}

/** 查询：病区筛选为本地计算，仅触发视图刷新 */
function handleSearch() {
  // filteredSections 已依赖 selectedWardId，此处保留入口供查询条调用
}

/** 重置病区筛选并刷新 */
async function handleReset() {
  selectedWardId.value = '';
  await refreshAll();
}

/** 病区下拉变更即筛 */
function handleWardChange() {
  handleSearch();
}

/** 打开新增/编辑弹窗 */
function openDialog(options: {
  formData: Partial<WardBed & { id: string; roomParentId?: string }>;
  lockFormEnum?: boolean;
  parentWard?: WardBedRow | null;
  roomList?: WardBedRow[];
}) {
  dialogFormData.value = options.formData;
  dialogLockFormEnum.value = !!options.lockFormEnum;
  dialogParentWard.value = options.parentWard ?? null;
  dialogRoomList.value = options.roomList ?? [];
  dialogVisible.value = true;
}

/** 新增病区：在弹窗内选挂靠科室（可多选），不强制先选科室入口 */
function handleAddWard() {
  openDialog({
    lockFormEnum: true,
    formData: {
      formEnum: WARD_BED_FORM_CODE.WARD,
    },
  });
}

/**
 * 从病区解析创建病房/床位用的主挂靠科室。
 *
 * @param ward 所属病区
 */
function resolveOrganizationIdForWard(ward: WardBedRow): string | undefined {
  const fromWard = ward.organizationId;
  if (fromWard !== null && fromWard !== undefined && String(fromWard).trim() !== '') {
    return String(fromWard);
  }
  if (Array.isArray(ward.organizationIds) && ward.organizationIds.length > 0) {
    return preserveApiIdForRequest(ward.organizationIds[0]);
  }
  return undefined;
}

/** 在指定病区下新增病房 */
function handleAddRoom(section: WardSection) {
  openDialog({
    lockFormEnum: true,
    parentWard: section.ward,
    formData: {
      formEnum: WARD_BED_FORM_CODE.HOUSE,
      parentId: section.ward.id,
      organizationId: resolveOrganizationIdForWard(section.ward),
    },
  });
}

/** 在指定病房下新增床位 */
function handleAddBed(section: WardSection, room: WardBedRow) {
  openDialog({
    lockFormEnum: true,
    parentWard: section.ward,
    roomList: section.rooms,
    formData: {
      formEnum: WARD_BED_FORM_CODE.BED,
      parentId: section.ward.id,
      roomParentId: room.id,
      organizationId: resolveOrganizationIdForWard(section.ward),
    },
  });
}

/** 编辑病区/病房/床位 */
function handleEdit(row: WardBedTreeRow) {
  const section = row.__section;
  const formEnum = row.formEnum;
  if (formEnum === WARD_BED_FORM_CODE.BED) {
    openDialog({
      lockFormEnum: true,
      parentWard: section?.ward ?? null,
      roomList: section?.rooms ?? [],
      formData: {
        id: row.id,
        formEnum,
        roomParentId: row.parentId ? String(row.parentId) : undefined,
      },
    });
    return;
  }
  if (formEnum === WARD_BED_FORM_CODE.HOUSE) {
    openDialog({
      lockFormEnum: true,
      parentWard: section?.ward ?? null,
      formData: { id: row.id, formEnum },
    });
    return;
  }
  openDialog({
    lockFormEnum: true,
    formData: { id: row.id, formEnum: WARD_BED_FORM_CODE.WARD },
  });
}

/** 启用或停用位置 */
async function toggleStatus(row: WardBedRow) {
  if (!row.id) return;
  const enabled = row.statusEnum !== WARD_BED_STATUS_CODE.ACTIVE;
  const actionText = enabled ? '启用' : '停用';
  try {
    await ElMessageBox.confirm(`确定要${actionText}「${row.name || ''}」吗？`, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    if (enabled) await enableWardBedApi(String(row.id));
    else await disableWardBedApi(String(row.id));
    ElMessage.success(`${actionText}成功`);
    await refreshAll();
  } catch (error: unknown) {
    if (error === 'cancel') return;
    const message = error instanceof Error ? error.message : `${actionText}失败，请稍后重试`;
    ElMessage.error(message);
  }
}

/** 删除位置 */
async function handleDelete(row: WardBedRow) {
  if (!row.id) return;
  try {
    await ElMessageBox.confirm(`确定要删除「${row.name || ''}」吗？`, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await deleteWardBedApi(String(row.id));
    ElMessage.success('删除成功');
    await refreshAll();
  } catch (error: unknown) {
    if (error === 'cancel') return;
    const message = error instanceof Error ? error.message : '删除失败，请稍后重试';
    ElMessage.error(message);
  }
}

/** 床位状态展示文案 */
function getStatusLabel(statusEnum?: string) {
  if (!statusEnum) return '--';
  return statusLabelMap.value.get(statusEnum) || statusEnum;
}

/** 弹窗保存成功后刷新 */
async function handleDialogSuccess() {
  await refreshAll();
}

onMounted(() => {
  void refreshAll();
});

onActivated(async () => {
  const needRefresh = sessionStorage.getItem('wardBedRefresh');
  if (needRefresh === 'true') {
    sessionStorage.removeItem('wardBedRefresh');
    await refreshAll();
  }
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <L2ListShell :show-pagination="false">
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="病区">
            <ElSelect
              v-model="selectedWardId"
              clearable
              filterable
              placeholder="全部病区"
              @change="handleWardChange"
              @clear="selectedWardId = ''"
            >
              <ElOption
                v-for="item in wardSelectOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="handleAddWard">新增病区</ElButton>
        <ElButton @click="refreshAll">刷新</ElButton>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="treeTableData"
        border
        stripe
        row-key="id"
        :tree-props="{ children: 'children' }"
        highlight-current-row
        empty-text="--"
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
      >
        <ElTableColumn
          prop="name"
          label="名称"
          min-width="220"
          align="left"
          header-align="left"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.name) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="busNo"
          label="编号"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.busNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="类型" width="88" align="center">
          <template #default="{ row }">
            {{ getLevelLabel(row.formEnum) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="挂靠科室" min-width="180" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.__orgNames) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="下级数量" width="180" align="center">
          <template #default="{ row }">
            {{ cellText(row.__subCount) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="状态" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="getStatusTagType(row.statusEnum)" effect="plain">
              {{ getStatusLabel(row.statusEnum) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="280" fixed="right" align="center">
          <template #default="{ row }">
            <template v-if="row.formEnum === WARD_BED_FORM_CODE.WARD">
              <ElButton type="primary" link @click.stop="handleAddRoom(row.__section!)">
                新增病房
              </ElButton>
              <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
              <ElButton
                v-if="row.statusEnum !== WARD_BED_STATUS_CODE.ACTIVE"
                type="success"
                link
                @click.stop="toggleStatus(row)"
              >
                启用
              </ElButton>
              <ElButton v-else type="warning" link @click.stop="toggleStatus(row)">停用</ElButton>
              <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
            </template>
            <template v-else-if="row.formEnum === WARD_BED_FORM_CODE.HOUSE">
              <ElButton type="primary" link @click.stop="handleAddBed(row.__section!, row)">
                新增床位
              </ElButton>
              <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
              <ElButton
                v-if="row.statusEnum !== WARD_BED_STATUS_CODE.ACTIVE"
                type="success"
                link
                @click.stop="toggleStatus(row)"
              >
                启用
              </ElButton>
              <ElButton v-else type="warning" link @click.stop="toggleStatus(row)">停用</ElButton>
              <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
            </template>
            <template v-else>
              <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
              <ElButton
                v-if="row.statusEnum !== WARD_BED_STATUS_CODE.ACTIVE"
                type="success"
                link
                @click.stop="toggleStatus(row)"
              >
                启用
              </ElButton>
              <ElButton v-else type="warning" link @click.stop="toggleStatus(row)">停用</ElButton>
              <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
            </template>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <EditDialog
      v-model:visible="dialogVisible"
      :form-data="dialogFormData"
      :parent-ward="dialogParentWard"
      :ward-list="allWards"
      :room-list="dialogRoomList"
      :lock-form-enum="dialogLockFormEnum"
      @success="handleDialogSuccess"
    />
  </Page>
</template>
