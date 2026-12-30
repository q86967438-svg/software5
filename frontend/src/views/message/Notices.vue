<template>
  <div>
    <div class="page-head">
      <div>
        <h2>报告通知</h2>
        <p>医生推送健康报告后，系统按接收人逐条生成站内通知；通知与报告已读状态相互独立</p>
      </div>
      <span class="tag warn">未读：{{ unreadCount }}</span>
    </div>

    <div class="card">
      <el-table :data="rows" v-loading="loading" stripe>
        <el-table-column label="接收时间" min-width="150">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="标题" min-width="200">
          <template #default="{ row }">
            <span v-if="row.readStatus === 0" class="dot-unread"></span>
            <strong>{{ row.title }}</strong>
            <div v-if="row.summary" class="muted" style="margin-top: 4px">{{ row.summary }}</div>
          </template>
        </el-table-column>
        <el-table-column label="发送状态" width="110">
          <template #default="{ row }">
            <span class="tag" :class="row.sendStatus === 'FAILED' ? 'danger' : 'ok'">
              {{ noticeStatusLabel(row.sendStatus) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="已读状态" width="100">
          <template #default="{ row }">
            <span class="tag" :class="row.readStatus === 1 ? 'ok' : 'warn'">
              {{ row.readStatus === 1 ? '已读' : '未读' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button
                v-if="row.readStatus === 0"
                size="small"
                :loading="readingId === row.noticeId"
                @click="markRead(row)"
              >
                标为已读
              </el-button>
              <el-button
                size="small"
                type="primary"
                plain
                :disabled="row.sendStatus === 'FAILED'"
                @click="openReport(row)"
              >
                查看报告
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && !rows.length" class="empty">暂无报告通知</div>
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
import { request } from '../../api/request'
import { fmtTime, noticeStatusLabel } from '../../utils/format'

const router = useRouter()
const loading = ref(false)
const readingId = ref(null)
const rows = ref([])
const unreadCount = ref(0)
const pager = reactive({ page: 1, size: 10, total: 0 })

async function loadUnread() {
  try {
    const data = await request('/message/notices/unread-count')
    unreadCount.value = data.unreadCount ?? 0
  } catch {
    unreadCount.value = 0
  }
}

async function load(page = 1) {
  loading.value = true
  pager.page = page
  try {
    const data = await request(`/message/notices?page=${pager.page}&size=${pager.size}`)
    rows.value = data.items || data.records || []
    pager.total = data.total || 0
  } catch (err) {
    ElMessage.error(err.message || '加载通知失败')
  } finally {
    loading.value = false
  }
  loadUnread()
}

async function markRead(row) {
  readingId.value = row.noticeId
  try {
    await request(`/message/notices/${row.noticeId}/read`, { method: 'PUT' })
    ElMessage.success('已标记为已读')
    await load(pager.page)
  } catch (err) {
    ElMessage.error(err.message || '操作失败')
  } finally {
    readingId.value = null
  }
}

async function openReport(row) {
  if (row.readStatus === 0) {
    try {
      await request(`/message/notices/${row.noticeId}/read`, { method: 'PUT' })
      row.readStatus = 1
      loadUnread()
    } catch {
      // 阅读通知失败不阻塞报告查看
    }
  }
  router.push({ path: `/analysis/reports/${row.reportId}`, query: { noticeId: row.noticeId } })
}

onMounted(() => load(1))
</script>

<style scoped>
.dot-unread {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--brand);
  margin-right: 6px;
}
</style>
