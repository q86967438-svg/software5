<template>
  <div>
    <div class="page-head">
      <div>
        <h2>预警处理</h2>
        <p>预警状态流转：待查看 → 已查看 → 已处理 / 已忽略；处理或忽略必须填写意见，终态不可回退</p>
      </div>
    </div>

    <div class="card">
      <div class="toolbar">
        <span v-if="filters.elderlyId" class="tag info">老人 #{{ filters.elderlyId }}</span>
        <el-select v-model="filters.status" placeholder="预警状态" clearable style="width: 140px">
          <el-option label="待查看" value="PENDING" />
          <el-option label="已查看" value="VIEWED" />
          <el-option label="已处理" value="HANDLED" />
          <el-option label="已忽略" value="IGNORED" />
        </el-select>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 260px"
        />
        <el-button type="primary" @click="load(1)">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>

      <el-table :data="rows" v-loading="loading" stripe>
        <el-table-column label="预警时间" min-width="150">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="elderlyName" label="老人" min-width="100" />
        <el-table-column label="指标" min-width="100">
          <template #default="{ row }">{{ row.indicatorName || indicatorName(row.indicatorType) }}</template>
        </el-table-column>
        <el-table-column label="异常分量" min-width="140">
          <template #default="{ row }">{{ componentsText(row.abnormalComponents) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <span class="tag" :class="statusClass(row.status)">{{ alertStatusLabel(row.status) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="处理意见" min-width="160">
          <template #default="{ row }">{{ row.handleNote || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="openDetail(row)">
              {{ row.status === 'PENDING' ? '查看' : '详情' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && !rows.length" class="empty">暂无预警记录</div>
      <div class="pagination">
        <el-pagination
          v-model:current-page="pager.page"
          v-model:page-size="pager.size"
          :total="pager.total"
          layout="total, prev, pager, next"
          @current-change="load"
        />
      </div>
    </div>

    <el-drawer v-model="drawerVisible" title="预警详情" size="520px">
      <template v-if="detail">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="老人">{{ detail.alert.elderlyName }}（ID: {{ detail.alert.elderlyId }}）</el-descriptions-item>
          <el-descriptions-item label="预警指标">
            {{ detail.alert.indicatorName || indicatorName(detail.alert.indicatorType) }}
          </el-descriptions-item>
          <el-descriptions-item label="异常分量">{{ componentsText(detail.alert.abnormalComponents) }}</el-descriptions-item>
          <el-descriptions-item label="当前状态">
            <span class="tag" :class="statusClass(detail.alert.status)">{{ alertStatusLabel(detail.alert.status) }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="测量数值">{{ recordValueText(detail.record) }}</el-descriptions-item>
          <el-descriptions-item label="异常说明">
            {{ (detail.record.abnormalDetails || []).join('、') || '—' }}
          </el-descriptions-item>
          <el-descriptions-item label="测量时间">{{ fmtTime(detail.record.measuredAt) }}</el-descriptions-item>
          <el-descriptions-item label="数据来源">{{ sourceLabel(detail.record.source) }}</el-descriptions-item>
          <el-descriptions-item label="首次查看">{{ fmtTime(detail.alert.viewedAt) }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.alert.handledAt" label="处理完成">
            {{ fmtTime(detail.alert.handledAt) }}（{{ detail.alert.handledByName || '—' }}）
          </el-descriptions-item>
        </el-descriptions>

        <div v-if="canOperate" class="card" style="margin-top: 16px">
          <h3 class="card-title">处理预警</h3>
          <el-input
            v-model="note"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            placeholder="请填写处理意见或忽略原因（必填）"
          />
          <div class="table-actions" style="margin-top: 12px">
            <el-button type="primary" :loading="acting" @click="act('handle')">标记已处理</el-button>
            <el-button type="warning" plain :loading="acting" @click="act('ignore')">忽略预警</el-button>
          </div>
        </div>
        <div v-else-if="detail.alert.status === 'PENDING'" class="muted" style="margin-top: 14px">
          <el-button type="primary" @click="openDetail(detail.alert)">标记为已查看，开始处理</el-button>
        </div>
        <div v-else class="report-advice" style="margin-top: 16px">
          <strong>处理结果：</strong>{{ alertStatusLabel(detail.alert.status) }}
          <div style="margin-top: 8px">{{ detail.alert.handleNote || '无处理意见' }}</div>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { buildQuery, request } from '../../api/request'
import {
  alertStatusLabel, componentsText, fmtTime, indicatorName, recordValueText, sourceLabel,
} from '../../utils/format'

const route = useRoute()
const loading = ref(false)
const rows = ref([])
const pager = reactive({ page: 1, size: 10, total: 0 })
const filters = reactive({ status: '', elderlyId: route.query.elderlyId || '' })
const dateRange = ref([])
const drawerVisible = ref(false)
const detail = ref(null)
const note = ref('')
const acting = ref(false)

const canOperate = computed(() => detail.value?.alert?.status === 'VIEWED')

function statusClass(status) {
  return { PENDING: 'danger', VIEWED: 'warn', HANDLED: 'ok', IGNORED: '' }[status] || ''
}

async function load(page = 1) {
  loading.value = true
  pager.page = page
  try {
    const params = {
      status: filters.status,
      elderlyId: filters.elderlyId || undefined,
      startDate: dateRange.value?.[0],
      endDate: dateRange.value?.[1],
      page: pager.page,
      size: pager.size,
    }
    const data = await request(`/health/alerts${buildQuery(params)}`)
    rows.value = data.items || data.records || []
    pager.total = data.total || 0
  } catch (err) {
    ElMessage.error(err.message || '加载预警失败')
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.status = ''
  filters.elderlyId = ''
  dateRange.value = []
  load(1)
}

async function openDetail(row) {
  note.value = row.handleNote || ''
  drawerVisible.value = true
  detail.value = null
  try {
    if (row.status === 'PENDING') {
      detail.value = await request(`/health/alerts/${row.id}/view`, { method: 'POST' })
      load(pager.page)
    } else {
      detail.value = await request(`/health/alerts/${row.id}`)
    }
  } catch (err) {
    ElMessage.error(err.message || '加载详情失败')
    drawerVisible.value = false
  }
}

async function act(type) {
  if (!note.value.trim()) {
    ElMessage.warning('请填写处理意见')
    return
  }
  acting.value = true
  try {
    detail.value = await request(`/health/alerts/${detail.value.alert.id}/${type}`, {
      method: 'POST',
      body: { note: note.value.trim() },
    })
    ElMessage.success(type === 'handle' ? '预警已标记为已处理' : '预警已忽略')
    load(pager.page)
  } catch (err) {
    ElMessage.error(err.message || '操作失败')
  } finally {
    acting.value = false
  }
}

onMounted(() => {
  load(1)
  const id = Number(route.query.alertId)
  if (Number.isSafeInteger(id) && id > 0) openDetail({ id })
})
</script>
