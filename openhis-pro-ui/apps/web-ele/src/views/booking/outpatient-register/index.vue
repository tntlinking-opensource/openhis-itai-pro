<script setup lang="ts">
/** 门诊预约登记（L2 右栏列表） */
import type {
  BookableSlotDto,
  BookingDetailDto,
  BookingListItemDto,
} from '#/api/booking/booking-register';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  cancelBookingApi,
  listBookableSlotsApi,
  loadBookingDetailApi,
  pageBookingsApi,
  rescheduleBookingApi,
} from '#/api/booking/booking-register';
import BookingRegisterPanel from '#/views/booking/components/booking-register-panel.vue';
import { useBookingOrganization } from '#/views/booking/composables/use-booking-organization';
import { useRequest } from '#/hooks/use-request';
import { isStaleCrossRoleError } from '#/utils/http/stale-cross-role-error';
import {
  ElButton,
  ElDatePicker,
  ElDescriptions,
  ElDescriptionsItem,
  ElDialog,
  ElDrawer,
  ElMessage,
  ElMessageBox,
  ElInput,
  ElTable,
  ElTableColumn,
} from 'element-plus';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'BookingOutpatientRegister' });

const L2_TABLE_HEADER = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
} as const;

const L2_TABLE_CELL = { borderColor: '#b0b5bf' } as const;

function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

function rowIndexMethod(index: number) {
  return (query.pageNo - 1) * (query.pageSize || 20) + index + 1;
}

const { organizationId } = useBookingOrganization();
const list = ref<BookingListItemDto[]>([]);
const total = ref(0);
const detailVisible = ref(false);
const detail = ref<BookingDetailDto | null>(null);
const rescheduleVisible = ref(false);
const cancelSubmitting = ref(false);
const rescheduleRow = ref<BookingListItemDto | null>(null);
const rescheduleDate = ref('');
const rescheduleSlots = ref<BookableSlotDto[]>([]);
const selectedRescheduleSlotId = ref<number>();

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
});

const { run: runRescheduleSlots, loading: rescheduleSlotsLoading } = useRequest(
  listBookableSlotsApi,
  {
    manual: true,
    onSuccess: (res) => {
      rescheduleSlots.value = res?.slots ?? [];
      selectedRescheduleSlotId.value = undefined;
    },
  },
);

const { run: runReschedule, loading: rescheduleLoading } = useRequest(rescheduleBookingApi, {
  manual: true,
  refreshOnStale: () => loadData(),
  onSuccess: (res) => {
    ElMessage.success(`改约成功：${res?.busNo ?? ''}`);
    rescheduleVisible.value = false;
    void loadData();
  },
});

const { run: runPage, loading } = useRequest(pageBookingsApi, {
  manual: true,
  onSuccess: (res) => {
    list.value = res.content ?? [];
    total.value = Number(res.totalCount ?? 0);
  },
});

const { run: runDetail, loading: detailLoading } = useRequest(loadBookingDetailApi, {
  manual: true,
  onSuccess: (res) => {
    detail.value = res ?? null;
    detailVisible.value = true;
  },
});

async function loadData() {
  if (!organizationId.value) {
    ElMessage.warning('请先选择登录科室');
    return;
  }
  await runPage({
    organizationId: organizationId.value,
    keyword: String(query.keyword || '').trim() || undefined,
    pageNo: query.pageNo,
    pageSize: query.pageSize,
  });
}

function handleSearch() {
  query.pageNo = 1;
  void loadData();
}

function handleReset() {
  query.pageNo = 1;
  query.pageSize = 20;
  query.keyword = '';
  void loadData();
}

function handlePagination(pagination: { limit: number; page: number }) {
  query.pageNo = pagination.page;
  query.pageSize = pagination.limit;
  void loadData();
}

async function handleCancel(row: BookingListItemDto) {
  if (!row.appointmentId || cancelSubmitting.value) return;
  try {
    await ElMessageBox.confirm(`确认取消预约 ${row.busNo ?? ''}？`, '取消预约');
    cancelSubmitting.value = true;
    await cancelBookingApi({ appointmentId: row.appointmentId, reason: '窗口取消' });
    ElMessage.success('已取消');
    await loadData();
  } catch (error) {
    if (isStaleCrossRoleError(error)) {
      await loadData();
    }
  } finally {
    cancelSubmitting.value = false;
  }
}

function openReschedule(row: BookingListItemDto) {
  rescheduleRow.value = row;
  rescheduleDate.value = row.startInstant?.slice(0, 10) || new Date().toISOString().slice(0, 10);
  rescheduleVisible.value = true;
  void loadRescheduleSlots();
}

async function loadRescheduleSlots() {
  if (!organizationId.value || !rescheduleDate.value) return;
  await runRescheduleSlots({
    organizationId: organizationId.value,
    date: rescheduleDate.value,
  });
}

async function handleConfirmReschedule() {
  if (!rescheduleRow.value?.appointmentId || !selectedRescheduleSlotId.value) {
    ElMessage.warning('请选择新时段');
    return;
  }
  await runReschedule({
    appointmentId: rescheduleRow.value.appointmentId,
    newSlotId: selectedRescheduleSlotId.value,
    reason: '窗口改约',
  });
}

onMounted(loadData);
</script>

<template>
  <Page auto-content-height>
    <div class="booking-register-page">
      <div class="booking-register-page__left">
        <BookingRegisterPanel @booked="loadData" />
      </div>
      <div class="booking-register-page__right">
        <L2ListShell
          class="h-full min-h-0"
          :total="total"
          :page-no="query.pageNo"
          :page-size="query.pageSize"
          :page-sizes="[10, 20, 50]"
          @pagination="handlePagination"
        >
          <template #query>
            <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
              <L2QueryField label="预约单号">
                <ElInput
                  v-model="query.keyword"
                  clearable
                  placeholder="业务单号关键字"
                  @keyup.enter="handleSearch"
                  @clear="handleSearch"
                />
              </L2QueryField>
            </L2QueryBar>
          </template>
          <ElTable
            v-loading="loading"
            class="h-full"
            height="100%"
            :data="list"
            border
            stripe
            row-key="appointmentId"
            :header-cell-style="L2_TABLE_HEADER"
            :cell-style="L2_TABLE_CELL"
          >
            <ElTableColumn type="index" label="序号" width="56" align="center" :index="rowIndexMethod" />
            <ElTableColumn prop="busNo" label="预约单号" min-width="140" align="center" header-align="center" show-overflow-tooltip>
              <template #default="{ row }">{{ cellText(row.busNo) }}</template>
            </ElTableColumn>
            <ElTableColumn prop="patientName" label="患者" min-width="100" align="center" header-align="center">
              <template #default="{ row }">{{ cellText(row.patientName) }}</template>
            </ElTableColumn>
            <ElTableColumn prop="startInstant" label="开始" min-width="160" align="center" header-align="center">
              <template #default="{ row }">{{ cellText(row.startInstant) }}</template>
            </ElTableColumn>
            <ElTableColumn prop="endInstant" label="结束" min-width="160" align="center" header-align="center">
              <template #default="{ row }">{{ cellText(row.endInstant) }}</template>
            </ElTableColumn>
            <ElTableColumn prop="statusView" label="状态" width="100" align="center" header-align="center">
              <template #default="{ row }">{{ cellText(row.statusView) }}</template>
            </ElTableColumn>
            <ElTableColumn prop="slotId" label="号源" width="100" align="center" header-align="center">
              <template #default="{ row }">{{ row.slotId ?? '--' }}</template>
            </ElTableColumn>
            <ElTableColumn label="操作" width="200" align="center" header-align="center" fixed="right">
              <template #default="{ row }">
                <ElButton
                  link
                  type="primary"
                  @click="row.appointmentId && runDetail({ appointmentId: row.appointmentId })"
                >
                  详情
                </ElButton>
                <ElButton link type="primary" @click="openReschedule(row)">改约</ElButton>
                <ElButton link type="danger" :loading="cancelSubmitting" @click="handleCancel(row)">
                  取消
                </ElButton>
              </template>
            </ElTableColumn>
          </ElTable>
        </L2ListShell>
      </div>

      <ElDrawer v-model="detailVisible" title="预约详情" size="420px">
        <ElDescriptions v-if="detail" v-loading="detailLoading" :column="1" border>
          <ElDescriptionsItem label="预约单号">{{ detail.busNo }}</ElDescriptionsItem>
          <ElDescriptionsItem label="患者">{{ detail.patientName }}</ElDescriptionsItem>
          <ElDescriptionsItem label="状态">{{ detail.statusView }}</ElDescriptionsItem>
          <ElDescriptionsItem label="开始">{{ detail.startInstant }}</ElDescriptionsItem>
          <ElDescriptionsItem label="结束">{{ detail.endInstant }}</ElDescriptionsItem>
          <ElDescriptionsItem label="号源">{{ detail.slotId }}</ElDescriptionsItem>
        </ElDescriptions>
      </ElDrawer>

      <ElDialog v-model="rescheduleVisible" title="改约" width="520px">
        <div class="booking-register-page__reschedule">
          <div class="booking-register-page__reschedule-meta">
            预约单 {{ rescheduleRow?.busNo }} · {{ rescheduleRow?.patientName }}
          </div>
          <ElDatePicker
            v-model="rescheduleDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="新预约日期"
            style="width: 160px; margin-bottom: 12px"
            @change="loadRescheduleSlots"
          />
          <div v-loading="rescheduleSlotsLoading" class="booking-register-page__reschedule-slots">
            <button
              v-for="slot in rescheduleSlots"
              :key="slot.slotId"
              type="button"
              class="booking-register-page__slot-btn"
              :class="{
                'is-selected': selectedRescheduleSlotId === slot.slotId,
                'is-full': slot.fullFlag,
              }"
              :disabled="slot.fullFlag"
              @click="selectedRescheduleSlotId = slot.slotId"
            >
              {{ slot.startTime?.slice(11, 16) }} - {{ slot.endTime?.slice(11, 16) }} （余
              {{ slot.remainingCount ?? 0 }}）
            </button>
          </div>
        </div>
        <template #footer>
          <ElButton @click="rescheduleVisible = false">取消</ElButton>
          <ElButton type="primary" :loading="rescheduleLoading" @click="handleConfirmReschedule">
            确认改约
          </ElButton>
        </template>
      </ElDialog>
    </div>
  </Page>
</template>

<style scoped>
.booking-register-page {
  display: grid;
  grid-template-columns: minmax(360px, 40%) minmax(0, 1fr);
  gap: 12px;
  height: 100%;
  min-height: 0;
}

.booking-register-page__left,
.booking-register-page__right {
  min-height: 0;
  overflow: auto;
}

.booking-register-page__reschedule-meta {
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.booking-register-page__reschedule-slots {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  min-height: 72px;
}

.booking-register-page__slot-btn {
  padding: 8px 12px;
  cursor: pointer;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.booking-register-page__slot-btn.is-selected {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.booking-register-page__slot-btn.is-full {
  cursor: not-allowed;
  opacity: 0.55;
}
</style>
