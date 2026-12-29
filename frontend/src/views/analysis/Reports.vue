<template>
  <div>
    <div class="page-head">
      <div>
        <h2>健康报告</h2>
        <p>医生根据健康数据分析生成报告，经发布并推送后老人与绑定家属可查看</p>
      </div>
      <div class="table-actions">
        <ElderPicker v-if="session.user?.role === 'DOCTOR'" v-model="selectedId" />
        <el-button v-if="session.user?.role === 'DOCTOR'" type="primary" @click="router.push('/analysis/trends')">
          去生成报告
        </el-button>
      </div>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-radio-group v-model="statusFilter">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="DRAFT">草稿</el-radio-button>
          <el-radio-button value="PUBLISHED">已发布</el-radio-button>
        </el-radio-group>
        <div class="spacer"></div>
        <el-button @click="load(pager.page)">刷新</el-button>
      </div>

      <el-table :data="filteredRows" v-loading="loading" stripe>
        <el-table-column prop="reportId" label="报告编号" width="100" />
        <el-table-column prop="elderlyName" label="老人" min-width="100" />
        <el-table-column label="报告时段" min-width="200">
          <template #default="{ row }">{{ fmtDate(row.periodStart) }} 至 {{ fmtDate(row.periodEnd) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="tag" :class="row.status === 'PUBLISHED' ? 'ok' : 'warn'">
              {{ row.status === 'PUBLISHED' ? '已发布' : '草稿' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="版本" width="80">
          <template #default="{ row }">v{{ row.version }}</template>
        </el-table-column>
        <el-table-column prop="doctorName" label="医生" min-width="100" />
        <el-table-column label="关联原报告" width="110">
          <template #default="{ row }">
            <span v-if="row.correctsReportId">#{{ row.correctsReportId }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="发布时间" min-width="150">
          <template #default="{ row }">{{ fmtTime(row.publishedAt) }}</template>
        </el-table-column>
        <el-table-column v-if="session.user?.role !== 'DOCTOR'" label="推送 / 阅读" min-width="170">
          <template #default="{ row }">
            <span class="tag" :class="row.pushStatus === 'FAILED' ? 'danger' : 'ok'">
              {{ noticeStatusLabel(row.pushStatus || 'SENT') }}
            </span>
            <span style="margin-left: 8px" class="muted">
              {{ row.reportReadAt ? `已读 ${fmtTime(row.reportReadAt)}` : '未读' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="router.push(`/analysis/reports/${row.reportId}`)">
              查看详情
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && !filteredRows.length" class="empty">
        {{ session.user?.role === 'DOCTOR' ? '暂无报告，可前往趋势分析页面生成' : '暂无已发布的健康报告' }}
      </div>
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
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import ElderPicker from '../../components/ElderPicker.vue'
import { buildQuery, request } from '../../api/request'
import { session } from '../../store'
import { fmtDate, fmtTime, noticeStatusLabel } from '../../utils/format'

const route = useRoute()
const router = useRouter()
const selectedId = ref(route.query.elderlyId ? Number(route.query.elderlyId) : null)
const loading = ref(false)
const rows = ref([])
const statusFilter = ref('')
const pager = reactive({ page: 1, size: 10, total: 0 })

const filteredRows = computed(() => {
  if (!statusFilter.value) return rows.value
  return rows.value.filter((row) => row.status === statusFilter.value)
})

async function load(page = 1) {
  loading.value = true
  pager.page = page
  try {
    const params = {
      page: pager.page,
      size: pager.size,
      elderlyId: session.user?.role === 'DOCTOR' ? selectedId.value : undefined,
    }
    const data = await request(`/analysis/reports${buildQuery(params)}`)
    rows.value = data.items || data.records || []
    pager.total = data.total || 0
  } catch (err) {
    ElMessage.error(err.message || '加载报告失败')
  } finally {
    loading.value = false
  }
}

watch(selectedId, (value) => {
  if (session.user?.role === 'DOCTOR') {
    router.replace({ query: value ? { elderlyId: value } : {} })
    load(1)
  }
})

onMounted(() => load(1))
</script>