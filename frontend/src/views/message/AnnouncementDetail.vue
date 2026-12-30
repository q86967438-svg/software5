<template>
  <div>
    <div class="page-head">
      <div>
        <h2>公告详情</h2>
        <p>健康资讯与平台公告正文</p>
      </div>
      <el-button @click="router.back()">返回列表</el-button>
    </div>

    <div class="card" v-loading="loading">
      <template v-if="item">
        <h1 class="detail-title">{{ item.title }}</h1>
        <div class="detail-meta">
          <span class="tag" :class="item.category === 'NOTICE' ? 'warn' : 'ok'">
            {{ item.categoryName || (item.category === 'NOTICE' ? '通知公告' : '健康知识') }}
          </span>
          <span>发布人：{{ item.authorName || '管理员' }}</span>
          <span>发布时间：{{ fmtTime(item.publishTime || item.updatedAt) }}</span>
          <span>阅读：{{ item.viewCount ?? 0 }} 次</span>
        </div>
        <div class="detail-content">{{ item.content }}</div>
      </template>
      <div v-else-if="!loading" class="empty">公告不存在或已删除</div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { request } from '../../api/request'
import { fmtTime } from '../../utils/format'
import { session } from '../../store'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const item = ref(null)

async function load() {
  const id = route.params.id
  if (!id) return
  loading.value = true
  try {
    item.value = await request(`/message/announcements/${id}`)
  } catch (err) {
    item.value = null
    ElMessage.error(err.message || '加载公告失败')
  } finally {
    loading.value = false
  }
}

watch(() => route.params.id, (value) => {
  if (value) load()
})
onMounted(() => {
  if (!session.accessToken) return
  load()
})
</script>

<style scoped>
.detail-title {
  margin: 0 0 12px;
  font-size: 24px;
  line-height: 1.4;
  color: var(--ink);
}
.detail-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 18px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--line);
  color: var(--muted);
  font-size: var(--small);
}
.detail-content {
  margin-top: 22px;
  font-size: max(17px, 1rem);
  line-height: 1.9;
  color: var(--ink-2);
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
