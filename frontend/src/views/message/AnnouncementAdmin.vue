<template>
  <div>
    <div class="page-head">
      <div>
        <h2>公告与资讯管理</h2>
        <p>管理员可新建草稿、编辑、发布和删除公告；已发布内容可继续编辑并同步更新</p>
      </div>
      <el-button type="primary" @click="openCreate">新建公告 / 资讯</el-button>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-select v-model="filters.category" placeholder="分类" clearable style="width: 130px" @change="load(1)">
          <el-option label="通知公告" value="NOTICE" />
          <el-option label="健康知识" value="KNOWLEDGE" />
        </el-select>
        <el-select v-model="filters.status" placeholder="状态" clearable style="width: 130px" @change="load(1)">
          <el-option label="草稿" value="DRAFT" />
          <el-option label="已发布" value="PUBLISHED" />
        </el-select>
        <el-input
          v-model="filters.keyword"
          placeholder="关键词"
          clearable
          style="width: 220px"
          @keyup.enter="load(1)"
          @clear="load(1)"
        />
        <el-button type="primary" @click="load(1)">查询</el-button>
      </div>

      <el-table :data="rows" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
        <el-table-column label="分类" width="110">
          <template #default="{ row }">
            <span class="tag" :class="row.category === 'NOTICE' ? 'warn' : 'ok'">
              {{ row.categoryName || row.category }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="tag" :class="row.status === 'PUBLISHED' ? 'ok' : ''">{{ noticeStatusLabel(row.status) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="viewCount" label="阅读数" width="80" />
        <el-table-column label="发布时间" min-width="150">
          <template #default="{ row }">{{ fmtTime(row.publishTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="310">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button size="small" @click="openEdit(row)">编辑</el-button>
              <el-button
                v-if="row.status === 'DRAFT'"
                size="small"
                type="primary"
                plain
                @click="publish(row)"
              >
                发布
              </el-button>
              <el-button
                v-else
                size="small"
                @click="router.push(`/message/announcements/${row.id}`)"
              >
                查看
              </el-button>
              <el-button size="small" type="danger" plain @click="remove(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!loading && !rows.length" class="empty">暂无公告数据</div>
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

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="680px">
      <el-form :model="form" label-width="80px">
        <el-form-item label="分类">
          <el-radio-group v-model="form.category">
            <el-radio-button label="NOTICE">通知公告</el-radio-button>
            <el-radio-button label="KNOWLEDGE">健康知识</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="form.title" maxlength="200" show-word-limit placeholder="请输入标题" />
        </el-form-item>
        <el-form-item label="正文">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="10"
            maxlength="5000"
            show-word-limit
            placeholder="请输入正文内容"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">{{ editingId ? '保存修改' : '保存草稿' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { buildQuery, request } from '../../api/request'
import { fmtTime, noticeStatusLabel } from '../../utils/format'

const router = useRouter()
const loading = ref(false)
const saving = ref(false)
const rows = ref([])
const pager = reactive({ page: 1, size: 10, total: 0 })
const filters = reactive({ category: '', status: '', keyword: '' })
const dialogVisible = ref(false)
const editingId = ref(null)
const form = reactive({ title: '', category: 'NOTICE', content: '' })

const dialogTitle = computed(() => (editingId.value ? '编辑公告' : '新建公告 / 资讯'))

async function load(page = 1) {
  loading.value = true
  pager.page = page
  try {
    const data = await request(`/message/admin/announcements${buildQuery({
      category: filters.category,
      status: filters.status,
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

function openCreate() {
  editingId.value = null
  Object.assign(form, { title: '', category: 'NOTICE', content: '' })
  dialogVisible.value = true
}

async function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, { title: row.title, category: row.category, content: '' })
  dialogVisible.value = true
  try {
    const detail = await request(`/message/announcements/${row.id}`)
    form.content = detail.content || ''
  } catch (err) {
    ElMessage.error(err.message || '加载正文失败')
    dialogVisible.value = false
  }
}

async function save() {
  if (!form.title.trim()) {
    ElMessage.warning('请输入标题')
    return
  }
  if (!form.content.trim()) {
    ElMessage.warning('请输入正文')
    return
  }
  saving.value = true
  try {
    const body = { title: form.title.trim(), category: form.category, content: form.content }
    if (editingId.value) {
      await request(`/message/admin/announcements/${editingId.value}`, { method: 'PUT', body })
      ElMessage.success('修改已保存')
    } else {
      await request('/message/admin/announcements', { method: 'POST', body })
      ElMessage.success('已保存为草稿')
    }
    dialogVisible.value = false
    load(editingId.value ? pager.page : 1)
  } catch (err) {
    ElMessage.error(err.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function publish(row) {
  try {
    await ElMessageBox.confirm(`确认发布《${row.title}》？发布后所有用户可见。`, '发布公告', {
      type: 'warning', confirmButtonText: '确认发布', cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await request(`/message/admin/announcements/${row.id}/publish`, { method: 'POST' })
    ElMessage.success('发布成功')
    load(pager.page)
  } catch (err) {
    ElMessage.error(err.message || '发布失败')
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(`确认删除《${row.title}》？删除后不可恢复。`, '删除公告', {
      type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await request(`/message/admin/announcements/${row.id}`, { method: 'DELETE' })
    ElMessage.success('已删除')
    load(pager.page)
  } catch (err) {
    ElMessage.error(err.message || '删除失败')
  }
}

onMounted(() => load(1))
</script>