<script lang="ts" setup>
/**
 * 基础数据 · 单据种类配置（单表 cus_kind_def_org；列表编辑/启停，无新增）。
 * 对齐 AS-BAS-CFG-002 / DM-CUS-016。
 */
import type { DocKindOrgItem } from '#/api/basic/dockind';
import type { DepartmentTree } from '#/api/core/system/department.types';

import { onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElSwitch,
  ElTable,
  ElTableColumn,
  ElTag,
  ElTreeSelect,
} from 'element-plus';

import {
  pageDocKindOrgsApi,
  setDocKindOrgEnabledApi,
  upsertDocKindOrgApi,
} from '#/api/basic/dockind';
import { getDepartmentTreeApi } from '#/api/core/system/department';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

defineOptions({ name: 'BasicDocKindIndex' });

const loading = ref(false);
const orgRows = ref<DocKindOrgItem[]>([]);
const orgTotal = ref(0);
const orgKeyword = ref('');
const filterOrgId = ref<number | string | undefined>();
const orgPageNo = ref(1);
const pageSize = 20;

const orgTree = ref<DepartmentTree[]>([]);
const orgDialogVisible = ref(false);
const orgForm = ref<DocKindOrgItem>({});

/**
 * 科室树 → TreeSelect 节点。
 *
 * @param nodes 科室树
 */
function mapDeptTree(nodes: DepartmentTree[]): Array<Record<string, unknown>> {
  return (nodes ?? []).map((n) => {
    const children = n.children?.length ? mapDeptTree(n.children) : undefined;
    return {
      value: preserveApiIdForRequest(n.id) ?? n.id,
      label: n.displayName || n.name || String(n.id),
      children,
    };
  });
}

/** 加载科室树 */
async function loadOrgTree() {
  const tree = await getDepartmentTreeApi();
  orgTree.value = Array.isArray(tree) ? tree : [];
}

/** 加载组织配置列表 */
async function loadOrgs() {
  loading.value = true;
  try {
    const res = await pageDocKindOrgsApi({
      pageNo: orgPageNo.value,
      pageSize,
      keyword: orgKeyword.value || undefined,
      orgId: filterOrgId.value,
    });
    const body = (res as { data?: typeof res })?.data ?? res;
    orgRows.value = body?.content ?? [];
    orgTotal.value = body?.totalElements ?? body?.totalCount ?? 0;
  } finally {
    loading.value = false;
  }
}

/** 打开编辑 */
function openEditOrg(row: DocKindOrgItem) {
  orgForm.value = { ...row };
  orgDialogVisible.value = true;
}

/** 保存编辑 */
async function saveOrg() {
  // 业务分支：配置页禁止新增，须带主键
  if (!orgForm.value.id) {
    ElMessage.warning('请选择已有配置行进行编辑');
    return;
  }
  // 业务分支：缺组织或表单名称时拒绝提交
  if (!orgForm.value.orgId || !orgForm.value.label?.trim()) {
    ElMessage.warning('请选择组织并填写单据名称');
    return;
  }
  await upsertDocKindOrgApi(orgForm.value);
  ElMessage.success('已保存');
  orgDialogVisible.value = false;
  await loadOrgs();
}

/** 切换启用 */
async function toggleOrgEnabled(row: DocKindOrgItem) {
  // 业务分支：无主键的草稿行不可启停
  if (!row.id) {
    return;
  }
  const next = !row.enabled;
  await setDocKindOrgEnabledApi(row.id, next);
  // 业务分支：按切换结果提示启用或停用
  if (next) {
    ElMessage.success('已启用');
  } else {
    ElMessage.success('已停用');
  }
  await loadOrgs();
}

onMounted(async () => {
  await loadOrgTree();
  await loadOrgs();
});
</script>

<template>
  <Page auto-content-height>
    <div class="dockind-page">
      <div class="toolbar">
        <ElTreeSelect
          v-model="filterOrgId"
          :data="mapDeptTree(orgTree)"
          clearable
          check-strictly
          filterable
          placeholder="筛选科室"
          style="width: 240px"
        />
        <ElInput
          v-model="orgKeyword"
          clearable
          placeholder="关键字：单据名称/编码"
          style="width: 220px"
          @keyup.enter="loadOrgs"
        />
        <ElButton type="primary" @click="loadOrgs">查询</ElButton>
      </div>
      <ElTable v-loading="loading" :data="orgRows" border stripe height="100%">
        <ElTableColumn label="科室" min-width="180" align="center" header-align="center">
          <template #default="{ row }">
            {{ row.orgName || row.orgId || '—' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="label"
          label="单据名称"
          min-width="160"
          align="center"
          header-align="center"
        />
        <ElTableColumn label="状态" width="100" align="center" header-align="center">
          <template #default="{ row }">
            <ElTag :type="row.enabled ? 'success' : 'warning'">
              {{ row.enabled ? '启用' : '停用' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="180" align="center" header-align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openEditOrg(row)">编辑</ElButton>
            <ElButton link type="primary" @click="toggleOrgEnabled(row)">
              {{ row.enabled ? '停用' : '启用' }}
            </ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
      <div class="pager">共 {{ orgTotal }} 条</div>
    </div>

    <ElDialog v-model="orgDialogVisible" title="编辑单据种类" width="560px">
      <ElForm label-width="110px">
        <ElFormItem label="科室" required>
          <ElTreeSelect
            v-model="orgForm.orgId"
            :data="mapDeptTree(orgTree)"
            check-strictly
            filterable
            style="width: 100%"
          />
        </ElFormItem>
        <ElFormItem label="种类编码">
          <ElInput v-model="orgForm.docKindCode" disabled />
        </ElFormItem>
        <ElFormItem label="单据名称" required>
          <ElInput v-model="orgForm.label" placeholder="下拉展示名称" />
        </ElFormItem>
        <ElFormItem label="UI 钥匙">
          <ElInput v-model="orgForm.uiKey" placeholder="可选" />
        </ElFormItem>
        <ElFormItem label="排序号">
          <ElInput v-model.number="orgForm.sortNo" type="number" />
        </ElFormItem>
        <ElFormItem label="默认选中">
          <ElSwitch v-model="orgForm.isDefault" />
        </ElFormItem>
        <ElFormItem label="启用">
          <ElSwitch v-model="orgForm.enabled" />
        </ElFormItem>
        <ElFormItem label="打印模板">
          <ElInput v-model="orgForm.printTemplateCode" />
        </ElFormItem>
        <ElFormItem label="备注">
          <ElInput v-model="orgForm.remark" type="textarea" />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="orgDialogVisible = false">取消</ElButton>
        <ElButton type="primary" @click="saveOrg">保存</ElButton>
      </template>
    </ElDialog>
  </Page>
</template>

<style scoped>
.dockind-page {
  display: flex;
  height: 100%;
  flex-direction: column;
  padding: 12px;
  background: #fff;
}
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}
.pager {
  margin-top: 8px;
  color: #666;
  font-size: 13px;
  text-align: center;
}
</style>
