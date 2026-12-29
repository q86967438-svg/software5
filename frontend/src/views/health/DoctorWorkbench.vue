<template>
  <div>
    <div class="page-head">
      <div>
        <h2>医生工作台</h2>
        <p>汇总当前负责老人的待处理预警，优先关注高风险老人</p>
      </div>
      <div class="table-actions">
        <el-button @click="router.push('/health/elders')">我负责的老人</el-button>
        <el-button type="primary" @click="router.push('/health/alerts')">进入预警处理</el-button>
      </div>
    </div>

    <div class="stat-grid">
      <div class="stat-card">
        <div class="label">负责老人总数</div>
        <div class="value">{{ workbench.totalElders ?? '—' }}</div>
      </div>
      <div class="stat-card" :class="workbench.pendingAlertCount > 0 ? 'warn' : ''">
        <div class="label">待处理预警（待查看 / 已查看）</div>
        <div class="value">{{ workbench.pendingAlertCount ?? 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="label">有预警老人数</div>
        <div class="value">{{ eldersWithPending }}</div>
      </div>
    </div>

    <div class="card">
      <h3 class="card-title">负责老人预警概览</h3>
      <el-table :data="workbench.elders || []" stripe>
        <el-table-column prop="elderlyId" label="老人ID" width="90" />
        <el-table-column prop="elderlyName" label="姓名" min-width="120" />
        <el-table-column label="待处理预警" width="130">
          <template #default="{ row }">
            <span class="tag" :class="row.pendingAlertCount > 0 ? 'warn' : 'ok'">
              {{ row.pendingAlertCount }} 条
            </span>
          </template>
        </el-table-column>
        <el-table-column label="快捷操作" min-width="420">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button size="small" @click="router.push({ path: '/health/profile', query: { elderlyId: row.elderlyId } })">健康档案</el-button>
              <el-button size="small" @click="router.push({ path: '/health/records', query: { elderlyId: row.elderlyId } })">健康记录</el-button>
              <el-button
                size="small"
                type="warning"
                plain
                @click="router.push({ path: '/health/alerts', query: { elderlyId: row.elderlyId } })"
              >
                处理预警
              </el-button>
              <el-button size="small" type="primary" plain @click="router.push({ path: '/analysis/trends', query: { elderlyId: row.elderlyId } })">趋势分析</el-button>
              <el-button size="small" @click="router.push({ path: '/health/thresholds', query: { elderlyId: row.elderlyId } })">阈值</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && !(workbench.elders || []).length" class="empty">
        当前没有负责的老人，请联系管理员完成医患关系绑定
      </div>
    </div>

    <div class="card">
      <h3 class="card-title">最新待查看预警</h3>
      <el-table :data="latestAlerts" stripe>
        <el-table-column label="发生时间" min-width="150">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="elderlyName" label="老人" min-width="100" />
        <el-table-column label="指标" min-width="100">
          <template #default="{ row }">{{ row.indicatorName || indicatorName(row.indicatorType) }}</template>
        </el-table-column>
        <el-table-column label="异常分量" min-width="140">
          <template #default="{ row }">{{ componentsText(row.abnormalComponents) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="tag warn">{{ alertStatusLabel(row.status) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="router.push('/health/alerts')">去处理</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!latestAlerts.length" class="empty">暂无待查看预警</div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { request } from '../../api/request'
import {
  alertStatusLabel, componentsText, fmtTime, indicatorName,
} from '../../utils/format'

const router = useRouter()
const loading = ref(false)
const workbench = ref({ elders: [], pendingAlertCount: 0, totalElders: 0 })
const latestAlerts = ref([])

const eldersWithPending = computed(() => (workbench.value.elders || [])
  .filter((item) => item.pendingAlertCount > 0).length)

async function load() {
  loading.value = true
  try {
    workbench.value = await request('/health/doctor/workbench')
  } catch (err) {
    ElMessage.error(err.message || '加载工作台失败')
  }
  try {
    const data = await request('/health/alerts?status=PENDING&page=1&size=5')
    latestAlerts.value = data.items || data.records || []
  } catch {
    latestAlerts.value = []
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>