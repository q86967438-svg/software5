<template>
  <div class="report-view" :class="{ 'elder-view': session.user?.role === 'ELDER' }">
    <div class="report-scroll" tabindex="0" aria-label="健康报告正文">
    <div class="page-head">
      <div>
        <h2>
          健康报告
          <span v-if="report" class="report-no">#{{ report.reportId }}</span>
        </h2>
      </div>
      <div class="table-actions">
        <el-button v-if="report?.status === 'PUBLISHED'" @click="printReport">打印报告</el-button>
        <el-button @click="router.push('/analysis/reports')">返回报告列表</el-button>
        <el-button v-if="isDoctor && report?.status === 'PUBLISHED'" @click="createCorrection">
          创建更正报告
        </el-button>
      </div>
    </div>

    <div v-loading="loading">
      <template v-if="report">

        <article class="card report-sheet">
          <header>
            <strong>{{ report.elderlyName }}</strong>
            <span class="tag" :class="report.status === 'PUBLISHED' ? 'ok' : 'warn'">
              {{ report.status === 'PUBLISHED' ? '已发布' : '草稿' }} · v{{ report.version }}
            </span>
            <span v-if="report.correctsReportId" class="tag warn">更正自 #{{ report.correctsReportId }}</span>
          </header>
          <div class="period">{{ fmtDate(report.periodStart) }} 至 {{ fmtDate(report.periodEnd) }}</div>
          <div>负责医生 · {{ report.doctorName || '—' }}
            <span class="publication" v-if="report.publishedAt">发布于 {{ fmtTime(report.publishedAt) }}</span>
          </div>
          <button class="fold" :aria-expanded="metaOpen" @click="metaOpen = !metaOpen">{{ metaOpen ? '收起' : '查看' }}报告信息</button>
          <div v-show="metaOpen" class="muted printable">
            老人编号 {{ report.elderlyId }} · 创建于 {{ fmtTime(report.createdAt) }} · 更新于 {{ fmtTime(report.updatedAt) }}
            <span v-if="!isDoctor && report.myReadAt"> · 首次阅读 {{ fmtTime(report.myReadAt) }}</span>
          </div>

          <section class="advice-box">
          <h3>医生健康建议</h3>
          <template v-if="isDoctor && report.status === 'DRAFT'">
            <el-input
              v-model="adviceInput"
              :disabled="saving || publishing"
              type="textarea"
              :rows="6"
              maxlength="2000"
              show-word-limit
              placeholder="请填写针对性的健康生活建议（必填，发布后老人可见，家属需收到推送）"
            />
            <div class="table-actions" style="margin-top: 12px">
              <el-button :disabled="publishing" :loading="saving" @click="saveAdvice">保存草稿</el-button>
              <el-button type="primary" :disabled="saving || !adviceInput.trim()" :loading="publishing" @click="publishReport">发布报告</el-button>
            </div>
          </template>
          <div v-else class="advice-content">{{ report.advice || '暂无健康建议' }}</div>
          </section>

        <div v-if="isDoctor && report.status === 'PUBLISHED'" class="delivery">
          <h3 class="card-title">推送给老人 / 家属</h3>
          <p class="muted" style="margin-top: 0">
            报告发布后可逐人推送站内通知；重复推送同一接收人不会重复发送通知，仅发送失败的记录可重试。
          </p>
          <div v-loading="candidatesLoading">
            <el-checkbox-group v-model="selectedReceivers" class="receiver-list">
              <el-checkbox
                v-for="candidate in candidates"
                :key="candidate.id"
                :value="candidate.id"
              >
                {{ candidate.realName }}
                <span class="tag info" style="margin-left: 6px">{{ roleLabel(candidate.role) }}</span>
                <span v-if="pushedReceiverMap[candidate.id]" class="tag ok" style="margin-left: 6px">
                  {{ noticeStatusLabel(pushedReceiverMap[candidate.id]) }}
                </span>
              </el-checkbox>
            </el-checkbox-group>
            <div v-if="!candidatesLoading && !candidates.length" class="muted">
              暂无可推送接收人（当前老人未绑定家属且无法推送本人时）
            </div>
          </div>
          <div class="table-actions" style="margin-top: 14px">
            <el-button
              type="primary"
              :loading="pushing"
              :disabled="!selectedReceivers.length"
              @click="pushReport"
            >
              推送给所选接收人（{{ selectedReceivers.length }}）
            </el-button>
            <el-button
              v-if="failedReceivers.length"
              type="warning"
              plain
              :loading="retrying"
              @click="retryPush()"
            >
              重试失败推送（{{ failedReceivers.length }}）
            </el-button>
          </div>
          <el-alert
            v-if="lastPushResult"
            :type="lastPushResult.failedCount > 0 ? 'warning' : 'success'"
            :closable="true"
            style="margin-top: 12px"
            :title="`推送结果：成功 ${lastPushResult.successCount} 人，失败 ${lastPushResult.failedCount} 人`"
          />
        </div>

        <div v-if="isDoctor && report.status === 'PUBLISHED'" class="delivery">
          <h3 class="card-title">推送与阅读记录</h3>
          <el-table :data="pushRecords" stripe>
            <el-table-column prop="receiverName" label="接收人" min-width="100" />
            <el-table-column label="角色" width="90">
              <template #default="{ row }">{{ roleLabel(row.receiverRole) }}</template>
            </el-table-column>
            <el-table-column label="推送状态" width="110">
              <template #default="{ row }">
                <span class="tag" :class="row.pushStatus === 'FAILED' ? 'danger' : row.pushStatus === 'PENDING' ? 'warn' : 'ok'">
                  {{ noticeStatusLabel(row.pushStatus) }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="尝试次数" width="90">
              <template #default="{ row }">{{ row.attempts }}</template>
            </el-table-column>
            <el-table-column label="发送时间" min-width="150">
              <template #default="{ row }">{{ fmtTime(row.sentAt) }}</template>
            </el-table-column>
            <el-table-column label="报告阅读时间" min-width="150">
              <template #default="{ row }">{{ fmtTime(row.reportReadAt) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="108" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.pushStatus === 'FAILED'" :disabled="retrying || pushing"
                  @click="retryPush(row.receiverId)">单独重试</el-button>
              </template>
            </el-table-column>
            <el-table-column label="失败原因" min-width="170">
              <template #default="{ row }">{{ row.failReason || '—' }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!pushRecords.length" class="empty">尚未推送</div>
        </div>

          <h3>指标统计</h3>
          <table class="stats" v-if="snapshotStatistics.length" aria-label="指标统计">
            <thead><tr><th>指标</th><th>平均值</th><th>有效条数</th><th>异常次数 / 异常率</th></tr></thead>
            <tbody v-for="row in snapshotStatistics" :key="row.indicatorType + row.component">
              <tr>
                <th>{{ row.indicatorName || indicatorName(row.indicatorType) }}
                  <small v-if="['SYSTOLIC','DIASTOLIC'].includes(row.component)">{{ componentLabel(row.component) }}</small>
                </th>
                <td>{{ fmtNumber(row.avg) }} {{ row.hasData ? row.unit : '' }}</td>
                <td>{{ row.validCount }} 条</td>
                <td :class="{ abnormal: row.abnormalCount }">{{ row.abnormalCount }} 次 / {{ percentText(row.abnormalRate) }}</td>
              </tr>
              <tr v-show="moreStats" class="printable"><td colspan="4" class="muted">
                最小 / 最大 {{ fmtNumber(row.min) }} / {{ fmtNumber(row.max) }}　较上期 {{ changeText(row.changeRate) }}　最长连续异常 {{ row.longestAbnormalStreakDays }} 天
              </td></tr>
            </tbody>
          </table>
          <div v-else class="empty">暂无统计数据</div>
          <button v-if="snapshotStatistics.length" class="fold" :aria-expanded="moreStats" @click="moreStats = !moreStats">
            {{ moreStats ? '收起详细统计' : '查看极值、变化及连续异常天数' }}
          </button>
          <h3>异常记录 · {{ snapshotAbnormalRecords.length }} 条</h3>
          <div v-for="(row, index) in snapshotAbnormalRecords" :key="row.id ?? index"
            v-show="allRecords || index < 3" class="reading printable">
            <div>{{ row.indicatorName || indicatorName(row.indicatorType) }} · {{ sourceLabel(row.source) }}
              <small>{{ fmtTime(row.measuredAt) }}</small>
            </div>
            <strong class="abnormal">{{ recordValueText(row) }}</strong>
            <span class="abnormal">{{ row.abnormalDetails?.join('、') || componentsText(row.abnormalComponents) + '异常（历史方向未记录）' }}</span>
          </div>
          <button v-if="snapshotAbnormalRecords.length > 3" class="fold" :aria-expanded="allRecords" @click="allRecords = !allRecords">
            {{ allRecords ? '收起异常记录' : '查看全部 ' + snapshotAbnormalRecords.length + ' 条异常记录' }}
          </button>
          <section>
            <button class="fold" :aria-expanded="limitsOpen" @click="limitsOpen = !limitsOpen">
              {{ limitsOpen ? '收起' : '查看' }}生成报告时的阈值
            </button>
            <table class="printable" v-show="limitsOpen">
              <thead><tr><th>指标</th><th>下限</th><th>上限</th></tr></thead>
              <tbody><tr v-for="row in report.thresholds || report.snapshot?.thresholds || []" :key="row.indicatorType + row.component">
                <th>{{ indicatorName(row.indicatorType) }} {{ row.component === 'SINGLE' ? '' : componentLabel(row.component) }}</th>
                <td>{{ row.lowerLimit }}</td><td>{{ row.upperLimit }}</td>
              </tr></tbody>
            </table>
          </section>
        </article>
      </template>
      <div v-else-if="!loading" class="card empty">报告不存在或无权查看</div>
    </div>
    </div>
    <footer v-if="report" class="disclaimer">{{ report.disclaimer || DISCLAIMER }}</footer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { request } from '../../api/request'
import { session } from '../../store'
import {
  changeText, componentLabel, componentsText, fmtDate, fmtNumber, fmtTime,
  indicatorName, noticeStatusLabel, percentText, recordValueText, roleLabel, sourceLabel,
} from '../../utils/format'

import { publishBlocker } from '../../utils/report'

const DISCLAIMER = '本报告为健康生活建议，不作为诊断依据'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const saving = ref(false)
const publishing = ref(false)
const pushing = ref(false)
const retrying = ref(false)
const report = ref(null)
const metaOpen = ref(false)
const moreStats = ref(false)
const allRecords = ref(false)
const limitsOpen = ref(false)
const adviceInput = ref('')
const pushRecords = ref([])
const candidates = ref([])
const candidatesLoading = ref(false)
const selectedReceivers = ref([])
const lastPushResult = ref(null)

const isDoctor = computed(() => session.user?.role === 'DOCTOR')
const reportId = computed(() => route.params.id)
const snapshotStatistics = computed(() => report.value?.snapshot?.statistics || [])
const snapshotAbnormalRecords = computed(() => report.value?.snapshot?.abnormalRecords || [])
const pushedReceiverMap = computed(() => {
  const map = {}
  pushRecords.value.forEach((item) => { map[item.receiverId] = item.pushStatus })
  return map
})
const failedReceivers = computed(() => pushRecords.value.filter((r) => r.pushStatus === 'FAILED'))

async function load(full = true) {
  loading.value = true
  try {
    const data = await request(`/analysis/reports/${reportId.value}`)
    report.value = data
    adviceInput.value = data.advice || ''
    pushRecords.value = data.pushRecords || []
    if (isDoctor.value && data.status === 'PUBLISHED') {
      await loadCandidates(data.elderlyId)
      if (full) {
        try {
          pushRecords.value = await request(`/analysis/reports/${reportId.value}/pushes`)
          const pushedIds = pushRecords.value.map((p) => p.receiverId)
          selectedReceivers.value = (candidates.value || [])
            .filter((c) => !pushedIds.includes(c.id))
            .map((c) => c.id)
        } catch {
          // 详情中的 pushRecords 仍可展示
        }
      }
    }
  } catch (err) {
    report.value = null
    ElMessage.error(err.message || '加载报告失败')
  } finally {
    loading.value = false
  }
}

async function loadCandidates(elderlyId) {
  candidatesLoading.value = true
  try {
    candidates.value = await request(`/analysis/elders/${elderlyId}/report-candidates`)
  } catch (err) {
    candidates.value = []
  } finally {
    candidatesLoading.value = false
  }
}

async function loadPushes() {
  try {
    pushRecords.value = await request(`/analysis/reports/${reportId.value}/pushes`)
  } catch {
    // ignore
  }
}

async function saveAdvice() {
  saving.value = true
  try {
    report.value = await request(`/analysis/reports/${reportId.value}`, {
      method: 'PUT',
      body: { advice: adviceInput.value, version: report.value.version },
    })
    adviceInput.value = report.value.advice || ''
    ElMessage.success('建议已保存为草稿')
  } catch (err) {
    ElMessage.error(err.message || '保存失败')
    if (err.status === 409) ElMessage.warning('已保留输入，请复制后刷新页面核对新版本')
  } finally {
    saving.value = false
  }
}

async function publishReport() {
  if (saving.value || publishing.value) return
  const reason = publishBlocker(report.value, adviceInput.value)
  if (reason) {
    ElMessage.warning(reason)
    return
  }
  const version = report.value.version
  publishing.value = true
  try {
    await ElMessageBox.confirm(`发布后不可修改，老人可立即查看，家属需收到推送。确认发布以下建议？\n\n${report.value.advice}`, '发布报告', {
      customClass: 'advice-confirm',
      type: 'warning', confirmButtonText: '确认发布', cancelButtonText: '取消',
    })
  } catch {
    publishing.value = false
    return
  }
  try {
    report.value = await request(`/analysis/reports/${reportId.value}/publish`, {
      method: 'POST',
      body: { version },
    })
    ElMessage.success('报告已发布，可继续推送给老人和家属')
    await load(true)
  } catch (err) {
    ElMessage.error(err.message || '发布失败')
    if (err.status === 409) ElMessage.warning('已保留输入，请复制后刷新页面核对新版本')
  } finally {
    publishing.value = false
  }
}

async function pushReport() {
  if (!selectedReceivers.value.length) {
    ElMessage.warning('请选择至少一位接收人')
    return
  }
  pushing.value = true
  try {
    const result = await request(`/analysis/reports/${reportId.value}/push`, {
      method: 'POST',
      body: { receiverIds: selectedReceivers.value },
    })
    lastPushResult.value = result
    if (result.failedCount > 0) {
      ElMessage.warning(`推送完成：成功 ${result.successCount} 人，失败 ${result.failedCount} 人`)
    } else {
      ElMessage.success(`推送成功 ${result.successCount} 人`)
    }
    await loadPushes()
    report.value = await request(`/analysis/reports/${reportId.value}`)
    const pushedIds = pushRecords.value.map((p) => p.receiverId)
    selectedReceivers.value = candidates.value.filter((c) => !pushedIds.includes(c.id)).map((c) => c.id)
  } catch (err) {
    ElMessage.error(err.message || '推送失败')
  } finally {
    pushing.value = false
  }
}

function printReport() {
  window.print()
}

async function retryPush(receiverId) {
  retrying.value = true
  try {
    const result = await request(`/analysis/reports/${reportId.value}/retry`, {
      method: 'POST',
      body: { receiverIds: receiverId != null ? [receiverId] : failedReceivers.value.map((r) => r.receiverId) },
    })
    lastPushResult.value = result
    ElMessage.success(`重试完成：成功 ${result.successCount} 人，仍失败 ${result.failedCount} 人`)
    await loadPushes()
    report.value = await request(`/analysis/reports/${reportId.value}`)
  } catch (err) {
    ElMessage.error(err.message || '重试失败')
  } finally {
    retrying.value = false
  }
}

function createCorrection() {
  router.push({
    path: '/analysis/trends',
    query: { elderlyId: report.value.elderlyId, correctsId: report.value.reportId },
  })
}

onMounted(() => load(true))
</script>

<style scoped>
:global(.advice-confirm .el-message-box__message) { white-space:pre-wrap; max-height:50vh; overflow:auto }
.report-view { font-size:max(16px,1rem); line-height:1.7; overflow-wrap:anywhere }
.report-scroll { padding:20px; min-height:0; overflow:auto }
.report-scroll:focus-visible { outline-offset:-3px }
.page-head, .report-sheet { max-width:880px; margin:0 auto }
.page-head { margin-bottom:16px }
.report-sheet { padding:30px 38px; border-radius:16px }
.report-sheet header strong { font-size:1.15em }
.report-sheet header, .receiver-list { display:flex; align-items:center; gap:12px; flex-wrap:wrap }
.report-no, small { color:var(--muted); font-size:var(--small) }
small { display:block }
.publication { margin-left:16px }
.period { font-size:1.3em; font-weight:700; margin:8px 0 4px; color:var(--ink) }
h3 { margin:26px 0 12px; font-size:1.1em; font-weight:600; color:var(--ink); break-after:avoid }
.advice-box { background:var(--brand-soft); padding:18px 22px; border:1px solid var(--brand-line); border-left:4px solid var(--brand); border-radius:var(--radius-sm); margin-top:14px; -webkit-print-color-adjust:exact; print-color-adjust:exact }
.advice-box h3 { margin:0 0 6px; color:var(--brand-dark) }
.advice-content { white-space:pre-wrap; line-height:1.85 }
.fold { border:0; background:none; font:inherit; cursor:pointer; color:var(--brand); padding:6px 0; min-height:44px; text-align:left }
.fold::after { content:' ▾' }
.fold[aria-expanded=true]::after { content:' ▴' }
table { width:100%; border-collapse:collapse }
th, td { text-align:right; padding:12px 10px; border-bottom:1px solid var(--line-soft) }
thead { background:#f5f7fb; font-size:0.93em; color:var(--muted) }
th { font-weight:600 }
th:first-child, td:first-child { text-align:left }
.abnormal { color:var(--danger); font-weight:600 }
.reading { display:grid; grid-template-columns:1.1fr 1fr 1fr; gap:8px; padding:12px 0; border-bottom:1px solid var(--line) }
.disclaimer { margin:0; border:0; border-top:1px solid var(--line); background:rgba(255,255,255,.96); border-radius:0; text-align:center; color:var(--ink-2); font-size:1em; padding:10px }
@media screen {
  :global(.app-shell:has(.report-view)) { height:100dvh; min-height:0 }
  :global(.main-wrap:has(.report-view)) { min-height:0 }
  :global(.content:has(.report-view)) { display:flex; min-height:0; flex:1; padding:0 }
  .report-view { display:flex; flex-direction:column; width:100% }
  .report-scroll { flex:1 }
}
@media screen and (max-width:700px) {
  .publication { display:block; margin:0 }
  .report-scroll { padding:10px }
  .report-sheet { padding:16px }
  .stats, .stats tbody { display:block }
  .stats thead { display:none }
  .stats tr { display:grid; grid-template-columns:1fr 1fr; padding:8px 0; border-bottom:1px solid var(--line) }
  .stats th, .stats td { border:none; padding:4px 0 }
  .stats td:nth-child(2)::before { content:'均值 ' }
  .stats td:nth-child(3) { text-align:left }
  .stats td:nth-child(3)::before { content:'有效 ' }
  .stats td:nth-child(4)::before { content:'异常 ' }
  .stats td[colspan] { grid-column:1/-1 }
  .reading { grid-template-columns:1fr 1fr }
  .reading span { grid-column:1/-1 }
}
@media print {
  :global(body:has(.report-view) .sidebar), :global(body:has(.report-view) .topbar),
  .table-actions, .delivery, .fold { display:none!important }
  :global(body:has(.report-view) .app-shell), :global(body:has(.report-view) .main-wrap),
  :global(body:has(.report-view) .content), .report-scroll, .report-sheet {
    display:block; margin:0; padding:0; border:0; max-width:none; overflow:visible;
  }
  .report-view, .report-view small, .report-view .muted { font-size:10pt }
  .printable { display:block!important }
  table.printable::before { content:'生成报告时的阈值'; display:table-caption; font-weight:600; margin-top:12px }
  tr.printable { display:table-row!important }
  table.printable { display:table!important; break-inside:avoid }
  .reading { padding:7px 0 }
  th, td { padding:8px 6px }
  .reading.printable { display:grid!important }
  tbody, tr, .reading { break-inside:avoid }
}
</style>
