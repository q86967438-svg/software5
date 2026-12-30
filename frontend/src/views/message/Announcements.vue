<template>
  <div>
    <div class="page-head">
      <div>
        <h2>健康资讯与公告</h2>
        <p>浏览团队发布的健康知识文章与平台公告</p>
      </div>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-radio-group v-model="filters.category" @change="load(1)">
          <el-radio-button label="">全部</el-radio-button>
          <el-radio-button label="NOTICE">通知公告</el-radio-button>
          <el-radio-button label="KNOWLEDGE">健康知识</el-radio-button>
        </el-radio-group>
        <el-input
          v-model="filters.keyword"
          placeholder="搜索标题或正文关键词"
          clearable
          style="width: 260px"
          @keyup.enter="load(1)"
          @clear="load(1)"
        />
        <el-button type="primary" @click="load(1)">搜索</el-button>
      </div>

      <div v-loading="loading" class="announcement-list">
        <div
          v-for="item in rows"
          :key="item.id"
          class="announcement-card"
          @click="router.push(`/message/announcements/${item.id}`)"
        >
          <div class="announcement-main">
            <div class="announcement-title">
              <span class="tag" :class="item.category === 'NOTICE' ? 'warn' : 'ok'">
                {{ item.categoryName || (item.category === 'NOTICE' ? '通知公告' : '健康知识') }}
              </span>
              <span>{{ item.title }}</span>
            </div>
            <div class="announcement-meta">
              <span>发布人：{{ item.authorName || '管理员' }}</span>
              <span>发布时间：{{ fmtTime(item.publishTime || item.updatedAt) }}</span>
              <span>阅读：{{ item.viewCount ?? 0 }} 次</span>
            </div>
          </div>
          <span class="arrow">查看全文</span>
        </div>
        <div v-if="!loading && !rows.length" class="empty">暂无已发布的公告或健康资讯</div>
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
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { buildQuery, request } from '../../api/request'
import { fmtTime } from '../../utils/format'

const router = useRouter()
const loading = ref(false)
const rows = ref([])
const pager = reactive({ page: 1, size: 8, total: 0 })
const filters = reactive({ category: '', keyword: '' })

async function load(page = 1) {
  loading.value = true
  pager.page = page
  try {
    const data = await request(`/message/announcements${buildQuery({
      category: filters.category,
      keyword: filters.keyword,
      page: pager.page,
      size: pager.size,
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

<style scoped>
.announcement-list {
  min-height: 160px;
}
.announcement-card {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  padding: 18px 20px;
  border: 1px solid var(--line);
  border-radius: var(--radius);
  margin-bottom: 12px;
  background: #fff;
  cursor: pointer;
  transition: box-shadow 0.2s ease, border-color 0.2s ease;
}
.announcement-card:hover {
  border-color: var(--brand-line);
  box-shadow: var(--shadow-md);
}
.announcement-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 1.1rem;
  font-weight: 600;
  color: var(--ink);
}
.announcement-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 18px;
  margin-top: 8px;
  color: var(--muted);
  font-size: var(--small);
}
.arrow {
  color: var(--brand);
  font-weight: 600;
  white-space: nowrap;
  font-size: var(--small);
}
</style>
