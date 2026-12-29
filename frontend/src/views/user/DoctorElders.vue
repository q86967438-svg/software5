<template>
  <div>
    <div class="page-head">
      <div>
        <h2>我负责的老人</h2>
        <p>查看当前签约负责的老人，并快速进入健康档案、记录、阈值、趋势与报告</p>
      </div>
    </div>
    <div class="card">
      <div class="toolbar">
        <el-input
          v-model="keyword"
          placeholder="搜索老人姓名或用户名"
          clearable
          style="width: 240px"
          @keyup.enter="load(1)"
        />
        <el-button type="primary" @click="load(1)">查询</el-button>
      </div>
      <el-table :data="rows" v-loading="loading" stripe>
        <el-table-column prop="elderlyId" label="老人ID" width="90" />
        <el-table-column prop="elderName" label="姓名" min-width="110" />
        <el-table-column prop="username" label="用户名" min-width="120" />
        <el-table-column prop="phone" label="手机号" min-width="130" />
        <el-table-column label="绑定时间" min-width="150">
          <template #default="{ row }">{{ fmtTime(row.boundAt) }}</template>
        </el-table-column>
        <el-table-column label="快捷入口" min-width="420">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button size="small" @click="router.push({ path: '/health/profile', query: { elderlyId: row.elderlyId } })">健康档案</el-button>
              <el-button size="small" @click="router.push({ path: '/health/records', query: { elderlyId: row.elderlyId } })">健康记录</el-button>
              <el-button size="small" @click="router.push({ path: '/health/thresholds', query: { elderlyId: row.elderlyId } })">阈值设置</el-button>
              <el-button size="small" type="primary" plain @click="router.push({ path: '/analysis/trends', query: { elderlyId: row.elderlyId } })">趋势分析</el-button>
              <el-button size="small" @click="router.push({ path: '/message/chat' })">沟通</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && !rows.length" class="empty">暂无绑定老人，请联系管理员完成医患关系绑定</div>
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
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { buildQuery, request } from '../../api/request'
import { fmtTime } from '../../utils/format'

const router = useRouter()
const keyword = ref('')
const loading = ref(false)
const rows = ref([])
const pager = reactive({ page: 1, size: 10, total: 0 })

async function load(page = 1) {
  loading.value = true
  pager.page = page
  try {
    const data = await request(`/user/doctor/elders${buildQuery({
      keyword: keyword.value, page: pager.page, size: pager.size,
    })}`)
    rows.value = data.items || data.records || []
    pager.total = data.total || 0
  } catch (err) {
    ElMessage.error(err.message || '加载失败')
  } finally {
    loading.value = false
  }
}

onMounted(() => load(1))
</script>