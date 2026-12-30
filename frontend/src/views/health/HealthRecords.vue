<template>
  <div>
    <div class="page-head">
      <div>
        <h2>健康记录</h2>

      </div>
      <ElderPicker v-show="!isElder" v-model="selectedId" />
      <div v-if="isElder" class="table-actions">
        <el-button @click="router.push('/analysis/reports')">我的报告</el-button>
        <el-button type="primary" :disabled="!selectedId" @click="openDialog">录入新记录</el-button>
      </div>
    </div>

    <div class="card">
      <el-button v-if="isElder" link type="primary" :aria-expanded="showFilters" @click="showFilters = !showFilters">
        {{ showFilters ? '收起筛选' : '按指标或日期筛选' }}
      </el-button>
      <div v-show="!isElder || showFilters" class="toolbar">
        <el-select v-model="filters.indicatorType" placeholder="指标类型" clearable style="width: 130px">
          <el-option v-for="item in INDICATOR_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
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
        <div class="spacer"></div>
        <el-button v-if="!isElder" type="primary" :disabled="!selectedId" @click="openDialog">
          录入新记录
        </el-button>
      </div>

      <div v-if="session.user?.role !== 'DOCTOR'" v-loading="loading" class="measurements">
        <article v-for="row in rows" :key="row.id">
          <div>
            <b>{{ row.indicatorName || indicatorName(row.indicatorType) }}</b>
            <div class="muted">{{ fmtTime(row.measuredAt) }}</div>
          </div>
          <strong :class="{ abnormal: row.isAbnormal }">{{ recordValueText(row) }}</strong>
          <div>
            <span class="tag" :class="row.isAbnormal ? 'danger' : 'ok'">{{ row.isAbnormal ? '异常' : '正常' }}</span>
            <div v-if="row.isAbnormal" class="abnormal">{{ row.abnormalDetails?.join('、') || componentsText(row.abnormalComponents) }}</div>
          </div>
          <details>
            <summary>来源与核实</summary>
            {{ sourceLabel(row.source) }} · {{ row.deviceId || row.recorderName || row.recorderId || '—' }}
            · {{ row.verified ? '已核实' : '未核实' }} · {{ row.alertStatus ? alertStatusLabel(row.alertStatus) : '无预警' }}
          </details>
        </article>
      </div>
      <el-table v-else :data="rows" v-loading="loading" stripe>
        <el-table-column label="测量时间" min-width="150">
          <template #default="{ row }">{{ fmtTime(row.measuredAt) }}</template>
        </el-table-column>
        <el-table-column label="指标" min-width="90">
          <template #default="{ row }">{{ row.indicatorName || indicatorName(row.indicatorType) }}</template>
        </el-table-column>
        <el-table-column label="数值" min-width="130">
          <template #default="{ row }">{{ recordValueText(row) }}</template>
        </el-table-column>
        <el-table-column label="判定" min-width="180">
          <template #default="{ row }">
            <template v-if="row.isAbnormal">
              <span class="tag danger">异常</span>
              <span class="abnormal-text">
                {{ (row.abnormalDetails || []).join('、') || componentsText(row.abnormalComponents) }}
              </span>
            </template>
            <span v-else class="tag ok">正常</span>
          </template>
        </el-table-column>
        <el-table-column label="来源" width="100">
          <template #default="{ row }">{{ sourceLabel(row.source) }}</template>
        </el-table-column>
        <el-table-column label="录入人 / 设备" min-width="132">
          <template #default="{ row }">{{ row.deviceId || row.recorderName || (row.recorderId ? '用户 #' + row.recorderId : '—') }}</template>
        </el-table-column>
        <el-table-column label="预警状态" width="108">
          <template #default="{ row }">{{ row.alertStatus ? alertStatusLabel(row.alertStatus) : '无预警' }}</template>
        </el-table-column>
        <el-table-column label="核实" width="100">
          <template #default="{ row }">
            <span class="tag" :class="row.verified ? 'ok' : ''">{{ row.verified ? '已核实' : '未核实' }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="session.user?.role === 'DOCTOR'" label="操作" width="110">
          <template #default="{ row }">
            <el-button
              v-if="!row.verified"
              size="small"
              type="primary"
              plain
              @click="verifyRecord(row)"
            >
              核实
            </el-button>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && !rows.length" class="empty">暂无健康记录</div>
      <div class="pagination">
        <el-pagination
          v-model:current-page="pager.page"
          v-model:page-size="pager.size"
          :total="pager.total"
          layout="total, sizes, prev, pager, next"
          :page-sizes="[10, 20, 50]"
          @current-change="load"
          @size-change="load(1)"
        />
      </div>
    </div>

    <el-dialog v-model="dialogVisible" title="录入健康记录" width="480px">
      <el-form :label-position="isElder ? 'top' : 'right'" :model="recordForm" label-width="95px">
        <el-form-item label="记录归属">
          <span>{{ selectedName || '当前老人' }}（ID: {{ selectedId }}）</span>
        </el-form-item>
        <el-form-item label="指标类型">
          <el-select v-model="recordForm.indicatorType" style="width: 100%">
            <el-option v-for="item in INDICATOR_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <template v-if="recordForm.indicatorType === 'BLOOD_PRESSURE'">
          <el-form-item label="收缩压">
            <el-input-number v-model="recordForm.systolic" :min="60" :max="260" :step="1" />
            <span class="muted" style="margin-left: 8px">mmHg（60～260）</span>
          </el-form-item>
          <el-form-item label="舒张压">
            <el-input-number v-model="recordForm.diastolic" :min="30" :max="160" :step="1" />
            <span class="muted" style="margin-left: 8px">mmHg（30～160）</span>
          </el-form-item>
        </template>
        <el-form-item v-else label="数值">
          <el-input-number
            v-model="recordForm.valueNum"
            :precision="currentIndicator.scale"
            :step="currentIndicator.step"
            :min="currentIndicator.min"
            :max="currentIndicator.max"
          />
          <span class="muted" style="margin-left: 8px">{{ currentIndicator.unit }}</span>
        </el-form-item>
        <el-form-item label="测量时间">
          <el-date-picker
            v-model="recordForm.measuredAt"
            type="datetime"
            value-format="YYYY-MM-DD[T]HH:mm:ss"
            format="YYYY-MM-DD HH:mm"
            placeholder="请选择测量时间"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitRecord">提交记录</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import ElderPicker from '../../components/ElderPicker.vue'
import { buildQuery, request } from '../../api/request'
import { session } from '../../store'
import {
  INDICATOR_OPTIONS, alertStatusLabel, componentsText, fmtTime, indicatorName, nowInputValue,
  recordValueText, sourceLabel,
} from '../../utils/format'

const route = useRoute()
const router = useRouter()
const isElder = computed(() => session.user?.role === 'ELDER')
const showFilters = ref(false)
const selectedId = ref(route.query.elderlyId ? Number(route.query.elderlyId) : null)
const loading = ref(false)
const rows = ref([])
const pager = reactive({ page: 1, size: 10, total: 0 })
const filters = reactive({ indicatorType: '' })
const dateRange = ref([])
const dialogVisible = ref(false)
const submitting = ref(false)
const recordForm = reactive({
  indicatorType: 'BLOOD_PRESSURE',
  systolic: 120,
  diastolic: 80,
  valueNum: 5.6,
  measuredAt: nowInputValue() + ':00',
})

const selectedName = computed(() => {
  if (session.user?.role === 'ELDER') return session.user.realName
  return `老人 ${selectedId.value || ''}`
})

const currentIndicator = computed(() => {
  switch (recordForm.indicatorType) {
    case 'BLOOD_GLUCOSE':
      return { scale: 1, step: 0.1, min: 1, max: 35, unit: 'mmol/L' }
    case 'HEART_RATE':
      return { scale: 0, step: 1, min: 30, max: 220, unit: '次/分' }
    case 'WEIGHT':
      return { scale: 1, step: 0.1, min: 2, max: 300, unit: 'kg' }
    case 'SPO2':
      return { scale: 0, step: 1, min: 50, max: 100, unit: '%' }
    default:
      return { scale: 1, step: 0.1, min: 1, max: 35, unit: '' }
  }
})

let loadVersion = 0
async function load(page = 1) {
  const version = ++loadVersion
  if (!selectedId.value) {
    loading.value = false
    rows.value = []
    pager.total = 0
    return
  }
  loading.value = true
  pager.page = page
  try {
    const params = {
      page: pager.page,
      size: pager.size,
      indicatorType: filters.indicatorType,
      startDate: dateRange.value?.[0],
      endDate: dateRange.value?.[1],
    }
    const data = await request(`/health/elders/${selectedId.value}/records${buildQuery(params)}`)
    if (version !== loadVersion) return
    rows.value = data.items || data.records || []
    pager.total = data.total || 0
  } catch (err) {
    if (version === loadVersion) ElMessage.error(err.message || '加载记录失败')
  } finally {
    if (version === loadVersion) loading.value = false
  }
}

function resetFilters() {
  filters.indicatorType = ''
  dateRange.value = []
  load(1)
}

function openDialog() {
  if (!selectedId.value) {
    ElMessage.warning('请先选择老人')
    return
  }
  Object.assign(recordForm, {
    indicatorType: 'BLOOD_PRESSURE',
    systolic: 120,
    diastolic: 80,
    valueNum: 5.6,
    measuredAt: nowInputValue() + ':00',
  })
  dialogVisible.value = true
}

async function submitRecord() {
  if (!recordForm.measuredAt) {
    ElMessage.warning('请选择测量时间')
    return
  }
  const body = {
    indicatorType: recordForm.indicatorType,
    measuredAt: recordForm.measuredAt,
  }
  if (recordForm.indicatorType === 'BLOOD_PRESSURE') {
    if (recordForm.systolic === null || recordForm.diastolic === null) {
      ElMessage.warning('请填写收缩压和舒张压')
      return
    }
    body.systolic = recordForm.systolic
    body.diastolic = recordForm.diastolic
  } else {
    if (recordForm.valueNum === null || recordForm.valueNum === undefined) {
      ElMessage.warning('请填写指标数值')
      return
    }
    body.valueNum = recordForm.valueNum
  }
  submitting.value = true
  try {
    const data = await request(`/health/elders/${selectedId.value}/records`, { method: 'POST', body })
    if (data.isAbnormal) {
      ElMessage.warning(`记录已保存，判定异常：${(data.abnormalDetails || []).join('、') || componentsText(data.abnormalComponents)}`)
    } else {
      ElMessage.success('记录已保存，指标正常')
    }
    dialogVisible.value = false
    load(1)
  } catch (err) {
    ElMessage.error(err.message || '保存失败')
  } finally {
    submitting.value = false
  }
}

async function verifyRecord(row) {
  try {
    await request(`/health/records/${row.id}/verify`, { method: 'POST' })
    ElMessage.success('记录已核实')
    load(pager.page)
  } catch (err) {
    ElMessage.error(err.message || '核实失败')
  }
}

watch(selectedId, (value) => {
  rows.value = []
  pager.total = 0
  dialogVisible.value = false
  router.replace({ query: { ...route.query, elderlyId: value || undefined } })
  load(1)
})
onMounted(() => {
  if (selectedId.value) load(1)
})
</script>

<style scoped>
.measurements article {
  display:grid; border-radius:10px; padding-inline:10px !important; margin-inline:-10px; grid-template-columns:1fr 1fr 1fr 1fr; align-items:center;
  gap:12px; padding:16px 0; border-bottom:1px solid var(--line); overflow-wrap:anywhere;
}
.measurements { font-size:max(16px,1rem) }
.measurements strong { font-size:1.12em }
.abnormal { color:var(--danger) }
.abnormal-text { margin-left:6px; color:var(--danger) }
summary { color:var(--brand); font-weight:600; cursor:pointer; padding:8px 0; min-height:44px }
.measurements article:hover { background:var(--brand-soft) }
details[open] { color:var(--ink-2) }
@media(max-width:760px) {
  .measurements article { grid-template-columns:1fr 1fr; gap:8px }
  .measurements .muted { font-size:16px }
}
</style>
