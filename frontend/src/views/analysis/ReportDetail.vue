<template>
  <div>
    <div class="page-head">
      <div>
        <h2>
          健康报告
          <span v-if="report" class="report-no">#{{ report.reportId }}</span>
        </h2>
        <p>报告内容为分析时段内的健康数据快照，发布后不可修改，更正需另发新报告并关联原报告</p>
      </div>
      <div class="table-actions">
        <el-button @click="router.push('/analysis/reports')">返回报告列表</el-button>
        <el-button v-if="isDoctor && report?.status === 'PUBLISHED'" @click="createCorrection">
          创建更正报告
        </el-button>
      </div>
    </div>

    <div v-loading="loading">
      <template v-if="report">
        <el-alert type="warning" :closable="false" show-icon style="margin-bottom: 16px">
          <template #title>
            <strong>{{ report.disclaimer || DISCLAIMER }}</strong>
          </template>
        </el-alert>

        <div class="card">
          <div class="toolbar">
            <h3 class="card-title" style="margin: 0">基本信息</h3>
            <div class="spacer"></div>
            <span class="tag" :class="report.status === 'PUBLISHED' ? 'ok' : 'warn'">
              {{ report.status === 'PUBLISHED' ? '已发布' : '草稿' }}
            </span>
            <span class="tag info">版本 v{{ report.version }}</span>
            <span v-if="report.correctsReportId" class="tag warn">更正报告 · 原报告 #{{ report.correctsReportId }}</span>
          </div>
          <el-descriptions :column="2" border style="margin-top: 14px">
            <el-descriptions-item label="老人">{{ report.elderlyName || '—' }}（ID: {{ report.elderlyId }}）</el-descriptions-item>
            <el-descriptions-item label="医生">{{ report.doctorName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="分析时段">{{ fmtDate(report.periodStart) }} 至 {{ fmtDate(report.periodEnd) }}</el-descriptions-item>
            <el-descriptions-item label="发布时间">{{ fmtTime(report.publishedAt) }}</el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ fmtTime(report.createdAt) }}</el-descriptions-item>
            <el-descriptions-item label="最近更新">{{ fmtTime(report.updatedAt) }}</el-descriptions-item>
            <el-descriptions-item v-if="!isDoctor && report.myReadAt" label="首次阅读" :span="2">
              {{ fmtTime(report.myReadAt) }}
            </el-descriptions-item>
          </el-descriptions>
        </div>

        <div class="card">
          <h3 class="card-title">医生健康建议</h3>
          <template v-if="isDoctor && report.status === 'DRAFT'">
            <el-input
              v-model="adviceInput"
              type="textarea"
              :rows="6"
              maxlength="2000"
              show-word-limit
              placeholder="请填写针对性的健康生活建议（必填，发布后将展示给老人及绑定家属）"
            />
            <div class="table-actions" style="margin-top: 12px">
              <el-button :loading="saving" @click="saveAdvice">保存草稿</el-button>
              <el-button type="primary" :loading="publishing" @click="publishReport">发布报告</el-button>
            </div>
          </template>
          <div v-else class="advice-content">{{ report.advice || '暂无健康建议' }}</div>
        </div>

        <div v-if="isDoctor && report.status === 'PUBLISHED'" class="card">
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
              @click="retryPush"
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

        <div v-if="isDoctor && report.status === 'PUBLISHED'" class="card">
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
            <el-table-column label="失败原因" min-width="170">
              <template #default="{ row }">{{ row.failReason || '—' }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!pushRecords.length" class="empty">尚未推送</div>
        </div>

        <div class="card">
          <h3 class="card-title">指标统计快照</h3>
          <el-table :data="snapshotStatistics" stripe>
            <el-table-column label="指标" min-width="130">
              <template #default="{ row }">
                {{ row.indicatorName || indicatorName(row.indicatorType) }}
                <span v-if="['SYSTOLIC', 'DIASTOLIC'].includes(row.component)" class="muted">
                  · {{ componentLabel(row.component) }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="有效条数" width="90">
              <template #default="{ row }">{{ row.validCount }}</template>
            </el-table-column>
            <el-table-column label="均值" min-width="110">
              <template #default="{ row }">{{ fmtNumber(row.avg) }} {{ row.hasData ? row.unit : '' }}</template>
            </el-table-column>
            <el-table-column label="最小 / 最大" min-width="130">
              <template #default="{ row }">{{ fmtNumber(row.min) }} / {{ fmtNumber(row.max) }}</template>
            </el-table-column>
            <el-table-column label="异常次数 / 异常率" min-width="130">
              <template #default="{ row }">{{ row.abnormalCount }} / {{ percentText(row.abnormalRate) }}</template>
            </el-table-column>
            <el-table-column label="较上期变化" min-width="110">
              <template #default="{ row }">{{ changeText(row.changeRate) }}</template>
            </el-table-column>
            <el-table-column label="最长连续异常" min-width="110">
              <template #default="{ row }">{{ row.longestAbnormalStreakDays }} 天</template>
            </el-table-column>
          </el-table>
          <div v-if="!snapshotStatistics.length" class="empty">快照中无统计数据</div>
        </div>

        <div class="card">
          <h3 class="card-title">报告时段内异常记录</h3>
          <el-table :data="snapshotAbnormalRecords" stripe>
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
              <template #default="{ row }">{{ componentsText(row.abnormalComponents) }}</template>
            </el-table-column>
            <el-table-column label="来源" width="100">
              <template #default="{ row }">{{ sourceLabel(row.source) }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!snapshotAbnormalRecords.length" class="empty">报告时段内无异常记录</div>
        </div>

        <div class="card">
          <h3 class="card-title">生成报告时采用的阈值快照</h3>
          <el-table :data="report.thresholds || report.snapshot?.thresholds || []" stripe>
            <el-table-column label="指标" min-width="140">
              <template #default="{ row }">
                {{ indicatorName(row.indicatorType) }}
                <span v-if="row.component !== 'SINGLE'" class="muted">· {{ componentLabel(row.component) }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="lowerLimit" label="下限" width="120" />
            <el-table-column prop="upperLimit" label="上限" width="120" />
          </el-table>
        </div>
      </template>
      <div v-else-if="!loading" class="card empty">报告不存在或无权查看</div>
    </div>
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

const DISCLAIMER = '本报告为健康生活建议，不作为诊断依据'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const saving = ref(false)
const publishing = ref(false)
const pushing = ref(false)
const retrying = ref(false)
const report = ref(null)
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
    if (err.status === 409) load(true)
  } finally {
    saving.value = false
  }
}

async function publishReport() {
  try {
    await ElMessageBox.confirm('发布后报告内容不可修改且将展示给老人和绑定家属，确认发布？', '发布报告', {
      type: 'warning', confirmButtonText: '确认发布', cancelButtonText: '取消',
    })
  } catch {
    return
  }
  publishing.value = true
  try {
    report.value = await request(`/analysis/reports/${reportId.value}/publish`, {
      method: 'POST',
      body: { version: report.value.version },
    })
    ElMessage.success('报告已发布，可继续推送给老人和家属')
    await load(true)
  } catch (err) {
    ElMessage.error(err.message || '发布失败')
    if (err.status === 409 || err.status === 400) load(true)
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

async function retryPush() {
  retrying.value = true
  try {
    const result = await request(`/analysis/reports/${reportId.value}/retry`, {
      method: 'POST',
      body: { receiverIds: failedReceivers.value.map((r) => r.receiverId) },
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
.report-no {
  color: var(--primary);
  font-weight: 600;
}
.advice-content {
  margin-top: 12px;
  padding: 16px 18px;
  border-radius: 12px;
  background: #f4faf9;
  border: 1px solid #d6e9e6;
  font-size: 16px;
  line-height: 1.9;
  white-space: pre-wrap;
  color: #243d3b;
}
.receiver-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 20px;
  margin-top: 10px;
}
</style>