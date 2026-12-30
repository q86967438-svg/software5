<template>
  <div>
    <div class="page-head">
      <div>
        <h2>健康趋势分析</h2>
        <p>按时间段聚合健康指标，展示均值、极值、异常率与变化率，并可直接生成健康报告</p>
      </div>
      <ElderPicker v-model="selectedId" />
    </div>

    <div class="card">
      <div class="toolbar">
        <el-radio-group v-model="rangeMode" @change="onRangeModeChange">
          <el-radio-button value="7">近7天</el-radio-button>
          <el-radio-button value="30">近30天</el-radio-button>
          <el-radio-button value="90">近90天</el-radio-button>
          <el-radio-button value="custom">自定义</el-radio-button>
        </el-radio-group>
        <el-date-picker
          v-if="rangeMode === 'custom'"
          v-model="customRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 260px"
        />
        <el-select
          v-model="indicatorTypes"
          multiple
          collapse-tags
          collapse-tags-tooltip
          placeholder="全部指标"
          style="width: 230px"
        >
          <el-option v-for="item in INDICATOR_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-radio-group v-model="granularity">
          <el-radio-button value="DAY">按日</el-radio-button>
          <el-radio-button value="WEEK">按周</el-radio-button>
        </el-radio-group>
        <el-button type="primary" :disabled="!selectedId" :loading="loading" @click="load(1)">开始分析</el-button>
        <div class="spacer"></div>
        <el-button type="primary" plain :disabled="!selectedId" @click="openReportDialog">
          {{ correctsId ? '创建更正报告' : '生成健康报告' }}
        </el-button>
      </div>

      <el-alert
        v-if="correctsId"
        type="warning"
        :closable="false"
        style="margin-top: 12px"
        :title="`当前将基于报告 #${correctsId} 创建更正报告；已发布报告不可修改，更正需另发生成新报告并关联原报告。`"
      />

      <div v-if="!selectedId" class="empty">请选择一位老人开始分析</div>
      <div v-else-if="result" v-loading="loading">
        <div class="muted" style="margin: 14px 0 10px">
          统计时段：{{ result.period?.startDate }} 至 {{ result.period?.endDate }}
          <span v-if="result.period?.previousStartDate">（对比上期 {{ result.period.previousStartDate }} 至 {{ result.period.previousEndDate }}）</span>
          ，聚合粒度：{{ result.period?.granularity === 'WEEK' ? '按周' : '按日' }}
        </div>

        <div class="stat-grid">
          <div class="stat-card">
            <div class="label">有数据统计项</div>
            <div class="value">{{ validStatCount }}</div>
          </div>
          <div class="stat-card">
            <div class="label">异常记录总数</div>
            <div class="value">{{ abnormalRecordCount }}</div>
          </div>
          <div class="stat-card">
            <div class="label">异常记录占比</div>
            <div class="value">{{ percentText(overallAbnormalRate) }}</div>
          </div>
        </div>

        <h3 class="card-title" style="margin-top: 18px">指标统计汇总</h3>
        <el-table :data="result.statistics || []" stripe>
          <el-table-column label="指标" min-width="130">
            <template #default="{ row }">
              {{ row.indicatorName || indicatorName(row.indicatorType) }}
              <span v-if="row.component === 'SYSTOLIC' || row.component === 'DIASTOLIC'" class="muted">
                · {{ componentLabel(row.component) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="有效条数" width="90">
            <template #default="{ row }">{{ row.validCount }}</template>
          </el-table-column>
          <el-table-column label="均值" min-width="90">
            <template #default="{ row }">{{ fmtNumber(row.avg) }} {{ row.hasData ? row.unit : '' }}</template>
          </el-table-column>
          <el-table-column label="最小 / 最大" min-width="130">
            <template #default="{ row }">
              {{ fmtNumber(row.min) }} / {{ fmtNumber(row.max) }}
            </template>
          </el-table-column>
          <el-table-column label="异常次数 / 异常率" min-width="130">
            <template #default="{ row }">
              {{ row.abnormalCount }} 次 / {{ percentText(row.abnormalRate) }}
            </template>
          </el-table-column>
          <el-table-column label="较上期变化" min-width="120">
            <template #default="{ row }">
              <span :class="changeClass(row.changeRate)">{{ changeText(row.changeRate) }}</span>
              <div v-if="row.prevHasData" class="muted">上期均值 {{ fmtNumber(row.prevAvg) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="最长连续异常" min-width="110">
            <template #default="{ row }">{{ row.longestAbnormalStreakDays }} 天</template>
          </el-table-column>
        </el-table>

        <h3 class="card-title" style="margin-top: 20px">趋势曲线</h3>
        <template v-if="chartTypes.length">
          <el-radio-group v-model="chartType" aria-label="选择趋势指标">
            <el-radio-button v-for="type in chartTypes" :key="type" :value="type">{{ indicatorName(type) }}</el-radio-button>
          </el-radio-group>
          <p class="muted">实线为测量均值，虚线为当前上下限。历史异常按录入时的阈值判定。</p>
          <div ref="trendChartRef" class="chart-box"></div>
        </template>
        <div v-else class="empty">所选时段内没有可展示的趋势数据</div>

        <h3 class="card-title" style="margin-top: 20px">异常时段分布</h3>
        <div v-if="(result.abnormalDistribution || []).some((d) => d.total > 0)" ref="distChartRef" class="chart-box"></div>
        <div v-else class="empty">所选时段内没有异常记录</div>

        <h3 class="card-title" style="margin-top: 20px">测量记录明细</h3>
        <el-checkbox v-model="abnormalOnly" @change="abnormalPage = 1">只看异常（{{ abnormalRecordCount }}）</el-checkbox>
        <el-table :data="visibleRows" stripe empty-text="此范围内暂无记录">
          <el-table-column label="测量时间" min-width="150">
            <template #default="{ row }">{{ fmtTime(row.measuredAt) }}</template>
          </el-table-column>
          <el-table-column label="指标" min-width="100">
            <template #default="{ row }">{{ row.indicatorName || indicatorName(row.indicatorType) }}</template>
          </el-table-column>
          <el-table-column label="数值" min-width="130">
            <template #default="{ row }">{{ recordValueText(row) }}</template>
          </el-table-column>
          <el-table-column label="异常分量" min-width="150">
            <template #default="{ row }">{{ row.abnormalDetails?.join('、') || componentsText(row.abnormalComponents) }}</template>
          </el-table-column>
          <el-table-column label="来源" width="100">
            <template #default="{ row }">{{ sourceLabel(row.source) }}</template>
          </el-table-column>
        </el-table>
        <div v-if="abnormalOnly && abnormalRecordCount" class="pagination">
          <el-pagination v-model:current-page="abnormalPage" :page-size="detailSize"
            :total="abnormalRecordCount" layout="total, prev, pager, next" />
        </div>
        <div v-else-if="!abnormalOnly && detailTotal > 0" class="pagination">
          <el-pagination
            v-model:current-page="detailPage"
            v-model:page-size="detailSize"
            :total="detailTotal"
            layout="total, prev, pager, next"
            @current-change="loadDetail"
          />
        </div>
      </div>
      <div v-else-if="loading" class="empty">正在分析数据…</div>
      <div v-else class="empty">点击“开始分析”加载趋势与统计结果</div>
    </div>

    <el-dialog v-model="reportDialogVisible" :title="correctsId ? '创建更正报告' : '生成健康报告'" width="540px">
      <el-form label-width="95px">
        <el-form-item label="老人">
          <span>{{ selectedName || `老人 ${selectedId}` }}</span>
        </el-form-item>
        <el-form-item label="报告时段">
          <el-date-picker
            v-model="reportRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="包含指标">
          <el-select v-model="reportTypes" multiple collapse-tags placeholder="默认全部指标" style="width: 100%">
            <el-option v-for="item in INDICATOR_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="correctsId" label="更正报告">
          <span>关联原报告 #{{ correctsId }}（新报告发布后可替代原报告）</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reportDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="createReport">生成报告草稿</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import {
  computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch,
} from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts/core'
import { LineChart, BarChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent, MarkLineComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { abnormalRate, trendAxis } from '../../utils/trends'
import ElderPicker from '../../components/ElderPicker.vue'
import { buildQuery, request } from '../../api/request'
import { fetchElders } from '../../utils/elders'
import {
  INDICATOR_OPTIONS, changeText, componentLabel, componentsText, fmtNumber,
  fmtTime, indicatorName, percentText, recordValueText, sourceLabel,
} from '../../utils/format'

echarts.use([LineChart, BarChart, GridComponent, LegendComponent, TooltipComponent, MarkLineComponent, CanvasRenderer])

let loadVersion = 0
const route = useRoute()
const router = useRouter()
const selectedId = ref(route.query.elderlyId ? Number(route.query.elderlyId) : null)
const correctsId = ref(route.query.correctsId ? Number(route.query.correctsId) : null)
const selectedName = ref('')
const rangeMode = ref('30')
const customRange = ref([])
const indicatorTypes = ref([])
const granularity = ref('DAY')
const loading = ref(false)
const result = ref(null)
const detailPage = ref(1)
const detailSize = ref(10)
const detailTotal = ref(0)
const detailRows = ref([])
const abnormalOnly = ref(false)
const abnormalPage = ref(1)
const visibleRows = computed(() => {
  if (!abnormalOnly.value) return detailRows.value
  const start = (abnormalPage.value - 1) * detailSize.value
  return (result.value?.abnormalRecords || []).slice(start, start + detailSize.value)
})
const chartType = ref('')
const chartTypes = computed(() => [...new Set((result.value?.trends || [])
  .filter((series) => series.points?.length).map((series) => series.indicatorType))])
watch(chartType, renderCharts, { flush: 'post' })

const trendChartRef = ref(null)
const distChartRef = ref(null)
let trendChart = null
let distChart = null

const reportDialogVisible = ref(false)
const creating = ref(false)
const reportRange = ref([])
const reportTypes = ref([])

const validStatCount = computed(() => (result.value?.statistics || []).filter((s) => s.hasData).length)
const abnormalRecordCount = computed(() => result.value?.abnormalRecords?.length || 0)
const overallAbnormalRate = computed(() => abnormalRate(result.value))

function isoDate(date) {
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function currentQuery() {
  const params = {
    elderlyId: selectedId.value,
    indicatorTypes: indicatorTypes.value,
    granularity: granularity.value,
  }
  if (rangeMode.value === 'custom') {
    params.startDate = customRange.value?.[0]
    params.endDate = customRange.value?.[1]
  } else {
    params.period = Number(rangeMode.value)
  }
  return params
}

function onRangeModeChange() {
  if (rangeMode.value === 'custom' && !customRange.value?.length) {
    const end = new Date()
    const start = new Date()
    start.setDate(end.getDate() - 29)
    customRange.value = [isoDate(start), isoDate(end)]
  }
}

function changeClass(value) {
  if (value === null || value === undefined) return 'muted'
  return Number(value) > 0 ? 'up-warn' : 'down-ok'
}

function renderCharts() {
  if (trendChart && trendChart.getDom() !== trendChartRef.value) {
    trendChart.dispose()
    trendChart = null
  }
  if (distChart && distChart.getDom() !== distChartRef.value) {
    distChart.dispose()
    distChart = null
  }
  const trends = (result.value?.trends || []).filter((trend) => trend.indicatorType === chartType.value)
  if (trendChartRef.value && trends.length) {
    if (!trendChart) trendChart = echarts.init(trendChartRef.value)
    const { dates, labels } = trendAxis(trends)
    const palette = ['#4b57d1', '#d9487a', '#1f8fb8', '#8a5cf0', '#e0892b', '#5d6782']
    const series = []
    trends.forEach((trend, index) => {
      const name = `${trend.indicatorName || indicatorName(trend.indicatorType)}${['SYSTOLIC', 'DIASTOLIC'].includes(trend.component) ? `·${componentLabel(trend.component)}` : ''}`
      const map = new Map((trend.points || []).map((p) => [p.bucketStart, p]))
      series.push({
        name,
        type: 'line',
        smooth: false,
        connectNulls: false,
        symbolSize: 6,
        lineStyle: { width: 2 },
        itemStyle: { color: palette[index % palette.length] },
        data: dates.map((date) => {
          const point = map.get(date)
          return point ? { value: Number(point.avg), min: point.min, max: point.max } : null
        }),
      })
      const limits = result.value.thresholds?.find((rule) =>
        rule.indicatorType === trend.indicatorType && rule.component === trend.component)
      if (limits) {
        for (const [label, limit] of [['下限', limits.lowerLimit], ['上限', limits.upperLimit]]) {
          if (limit == null) continue
          series.push({
            name: name + label, type: 'line', showSymbol: false,
            lineStyle: { type: 'dashed', width: 1.5, color: palette[index % palette.length] },
            itemStyle: { color: palette[index % palette.length] },
            data: dates.map(() => Number(limit)),
            markLine: dates.length === 1 ? {
              silent: true, symbol: 'none', label: { show: false },
              lineStyle: { type: 'dashed', color: palette[index % palette.length] },
              data: [{ yAxis: Number(limit) }],
            } : undefined,
          })
        }
      }
    })
    trendChart.setOption({
      color: palette,
      tooltip: {
        trigger: 'axis', renderMode: 'richText', confine: true,
        formatter: (points) => [points[0]?.axisValue, ...points.map((p) => {
          const range = p.data?.min == null ? '' : `（最低 ${p.data.min}，最高 ${p.data.max}）`
          return `${p.seriesName}  ${p.value ?? '无数据'}${range}`
        })].join('\n'),
      },
      legend: { type: 'scroll', top: 0, icon: 'roundRect', itemWidth: 14, itemHeight: 8, textStyle: { color: '#3b4661' } },
      grid: { left: 48, right: 24, top: 42, bottom: 32 },
      xAxis: { type: 'category', data: labels, axisLine: { lineStyle: { color: '#c9cfdd' } }, axisTick: { show: false }, axisLabel: { color: '#5d6782' } },
      yAxis: { type: 'value', name: trends[0].unit, scale: true, nameTextStyle: { color: '#5d6782' }, splitLine: { lineStyle: { color: '#eef1f6' } }, axisLabel: { color: '#5d6782' } },
      series,
    }, true)
    trendChart.resize()
  } else if (trendChart) {
    trendChart.clear()
  }

  const dist = (result.value?.abnormalDistribution || []).filter((d) => d.total > 0)
  if (distChartRef.value && dist.length) {
    if (!distChart) distChart = echarts.init(distChartRef.value)
    const names = dist.map((d) => {
      const suffix = ['SYSTOLIC', 'DIASTOLIC'].includes(d.component) ? `·${componentLabel(d.component)}` : ''
      return `${d.indicatorName || indicatorName(d.indicatorType)}${suffix}`
    })
    distChart.setOption({
      color: ['#4b57d1', '#8f98ea', '#c9cdf6'],
      tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
      legend: { top: 0, icon: 'roundRect', itemWidth: 14, itemHeight: 8, data: ['早晨(06-11)', '中午(12-17)', '晚间(其余)'], textStyle: { color: '#3b4661' } },
      grid: { left: 48, right: 24, top: 42, bottom: 32 },
      xAxis: { type: 'category', data: names, axisLine: { lineStyle: { color: '#c9cfdd' } }, axisTick: { show: false }, axisLabel: { color: '#5d6782', interval: 0 } },
      yAxis: { type: 'value', name: '异常次数', minInterval: 1, nameTextStyle: { color: '#5d6782' }, axisLabel: { color: '#5d6782' }, splitLine: { lineStyle: { color: '#eef1f6' } } },
      series: [
        { name: '早晨(06-11)', type: 'bar', barMaxWidth: 28, data: dist.map((d) => d.morning) },
        { name: '中午(12-17)', type: 'bar', barMaxWidth: 28, data: dist.map((d) => d.noon) },
        { name: '晚间(其余)', type: 'bar', barMaxWidth: 28, data: dist.map((d) => d.evening) },
      ],
    }, true)
    distChart.resize()
  } else if (distChart) {
    distChart.clear()
  }
}

async function load(page = 1) {
  if (!selectedId.value) {
    ElMessage.warning('请先选择老人')
    return
  }
  if (rangeMode.value === 'custom' && (!customRange.value || customRange.value.length !== 2)) {
    ElMessage.warning('请选择自定义起止日期')
    return
  }
  const version = ++loadVersion
  loading.value = true
  try {
    const params = { ...currentQuery(), page, size: detailSize.value }
    const data = await request(`/analysis/trends${buildQuery(params)}`)
    if (version !== loadVersion) return
    result.value = data
    abnormalPage.value = 1
    if (!chartTypes.value.includes(chartType.value)) chartType.value = chartTypes.value[0] || ''
    const detail = data.detail || {}
    detailRows.value = detail.items || detail.records || []
    detailTotal.value = detail.total || 0
    detailPage.value = page
    await nextTick()
    if (version === loadVersion) renderCharts()
  } catch (err) {
    if (version === loadVersion) ElMessage.error(err.message || '分析失败')
  } finally {
    if (version === loadVersion) loading.value = false
  }
}

async function loadDetail(page = 1) {
  await load(page)
}

async function openReportDialog() {
  if (!selectedId.value) {
    ElMessage.warning('请先选择老人')
    return
  }
  if (!selectedName.value) {
    const id = selectedId.value
    const elders = await fetchElders().catch(() => [])
    if (id !== selectedId.value) return
    selectedName.value = elders.find((e) => e.id === id)?.name || ''
  }
  if (rangeMode.value === 'custom' && customRange.value?.length === 2) {
    reportRange.value = [...customRange.value]
  } else {
    const end = new Date()
    const start = new Date()
    start.setDate(end.getDate() - (Number(rangeMode.value) - 1))
    reportRange.value = [isoDate(start), isoDate(end)]
  }
  reportTypes.value = [...indicatorTypes.value]
  reportDialogVisible.value = true
}

async function createReport() {
  if (!reportRange.value || reportRange.value.length !== 2) {
    ElMessage.warning('请选择报告时段')
    return
  }
  creating.value = true
  try {
    const body = {
      elderlyId: selectedId.value,
      periodStart: reportRange.value[0],
      periodEnd: reportRange.value[1],
      indicatorTypes: reportTypes.value.length ? reportTypes.value : null,
      correctsReportId: correctsId.value || null,
    }
    const report = await request('/analysis/reports', { method: 'POST', body })
    ElMessage.success('报告草稿已生成，请填写健康建议后发布')
    reportDialogVisible.value = false
    router.push(`/analysis/reports/${report.reportId}`)
  } catch (err) {
    ElMessage.error(err.message || '生成报告失败')
  } finally {
    creating.value = false
  }
}

function onResize() {
  trendChart?.resize()
  distChart?.resize()
}

watch(selectedId, (value) => {
  loadVersion++
  loading.value = false
  result.value = null
  detailRows.value = []
  abnormalOnly.value = false
  detailTotal.value = 0
  selectedName.value = ''
  reportDialogVisible.value = false
  correctsId.value = null
  router.replace({ query: { ...route.query, elderlyId: value || undefined, correctsId: undefined } })
  if (value) load(1)
})

watch(() => route.query.elderlyId, (value) => {
  const num = value ? Number(value) : null
  if (num !== selectedId.value) selectedId.value = num
})

onMounted(() => {
  window.addEventListener('resize', onResize)
  if (selectedId.value) load(1)
})

onBeforeUnmount(() => {
  loadVersion++
  window.removeEventListener('resize', onResize)
  trendChart?.dispose()
  distChart?.dispose()
})
</script>

<style scoped>
.chart-box {
  width: 100%;
  height: 320px;
  margin-top: 8px;
}
.up-warn {
  color: var(--danger);
  font-weight: 600;
}
.down-ok {
  color: var(--success);
  font-weight: 600;
}
</style>
