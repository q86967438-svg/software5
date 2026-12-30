<template>
  <section v-loading="loading">
    <div class="page-head">
      <h2>医生工作台 <small>{{ new Date().toLocaleDateString('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }) }}</small></h2>
      <el-button type="primary" @click="router.push('/health/alerts')">进入预警处理</el-button>
    </div>
    <div class="stat-strip">
      <div><span>待处理预警</span><strong :class="{ urgent: workbench?.pendingAlertCount }">{{ workbench?.pendingAlertCount ?? '—' }}</strong></div>
      <div><span>其中待查看</span><strong>{{ pending ?? '—' }}</strong></div>
      <div><span>有预警的老人</span><strong>{{ workbench ? eldersWithPending : '—' }}</strong></div>
      <div><span>负责老人</span><strong>{{ workbench?.totalElders ?? '—' }}</strong></div>
    </div>
    <div class="wb-grid">
      <section class="card">
        <header><h3>最新待查看预警</h3><el-button link type="primary" @click="load" :disabled="loading">刷新</el-button></header>
        <router-link v-for="row in latestAlerts" :key="row.id" class="alert-item"
          :to="{ path: '/health/alerts', query: { elderlyId: row.elderlyId, alertId: row.id } }">
          <div>
            <b>{{ row.elderlyName }}</b> · {{ row.indicatorName || indicatorName(row.indicatorType) }}
            <small>{{ componentsText(row.abnormalComponents) === '单值' ? '数值' : componentsText(row.abnormalComponents) }}异常 · {{ fmtTime(row.createdAt) }}</small>
          </div>
          <span>查看 ›</span>
        </router-link>
        <div v-if="!loading && !latestAlerts.length" class="empty">{{ pending == null ? '预警加载失败，请刷新' : '暂无待查看预警' }}</div>
      </section>
      <section class="card">
        <header><h3>负责老人</h3><router-link to="/health/elders">完整名单 →</router-link></header>
        <div class="search">
          <el-input v-model="keyword" aria-label="搜索老人姓名或编号" placeholder="搜索姓名或编号" clearable />
          <el-checkbox v-model="onlyPending">仅有预警</el-checkbox>
        </div>
        <div class="person" v-for="row in visible" :key="row.elderlyId">
          <div><b>{{ row.elderlyName }}</b><small>编号 {{ row.elderlyId }}</small></div>
          <router-link :class="{ warn: row.pendingAlertCount }" :to="target('/health/alerts', row)">{{ row.pendingAlertCount }} 条待处理</router-link>
          <div class="table-actions">
            <router-link :to="target('/health/records', row)">记录</router-link>
            <el-dropdown trigger="click" @command="path => router.push(target(path, row))">
              <el-button link type="primary" :aria-label="row.elderlyName + '更多操作'">更多 ▾</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="/health/profile">健康档案</el-dropdown-item>
                  <el-dropdown-item command="/analysis/trends">趋势分析</el-dropdown-item>
                  <el-dropdown-item command="/health/thresholds">阈值设置</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </div>
        <div class="empty" v-if="!loading && !visible.length">{{ workbench ? '没有符合条件的老人' : '名单加载失败，请刷新' }}</div>
        <div class="pagination" v-if="filtered.length > size">
          <el-pagination v-model:current-page="page" :page-size="size" :total="filtered.length" layout="prev, pager, next" :pager-count="5" />
        </div>
      </section>
    </div>
  </section>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElDropdown, ElDropdownMenu, ElDropdownItem } from 'element-plus'
import { request } from '../../api/request'
import { componentsText, fmtTime, indicatorName } from '../../utils/format'

const router = useRouter()
const loading = ref(false)
const workbench = ref(null)
const latestAlerts = ref([])
const pending = ref(null)
const keyword = ref('')
const onlyPending = ref(false)
const page = ref(1)
const size = 5
const elders = computed(() => workbench.value?.elders || [])
const eldersWithPending = computed(() => elders.value.filter(row => row.pendingAlertCount > 0).length)
const filtered = computed(() => {
  const term = keyword.value.trim().toLowerCase()
  return elders.value.filter(row => (!onlyPending.value || row.pendingAlertCount > 0)
    && (String(row.elderlyId).includes(term) || row.elderlyName?.toLowerCase().includes(term)))
    .sort((a, b) => b.pendingAlertCount - a.pendingAlertCount)
})
const visible = computed(() => filtered.value.slice((page.value - 1) * size, page.value * size))
watch([keyword, onlyPending], () => { page.value = 1 })

function target(path, row) {
  return { path, query: { elderlyId: row.elderlyId } }
}

async function load() {
  loading.value = true
  const [summary, alerts] = await Promise.allSettled([
    request('/health/doctor/workbench'),
    request('/health/alerts?status=PENDING&page=1&size=5'),
  ])
  workbench.value = summary.value ?? null
  latestAlerts.value = alerts.value?.items || alerts.value?.records || []
  pending.value = alerts.value?.total ?? null
  loading.value = false
}

onMounted(load)
</script>

<style scoped>
.stat-strip, .wb-grid { display:grid; gap:16px; grid-template-columns:minmax(0,5fr) minmax(0,7fr); align-items:start }
.stat-strip { background:white; border:1px solid var(--line); border-radius:var(--radius); box-shadow:var(--shadow-sm); margin-bottom:16px; gap:0; grid-template-columns:repeat(4,1fr); overflow:hidden }
.stat-strip div { padding:16px 22px; border-left:1px solid var(--line-soft) }
.stat-strip div:first-child { background:linear-gradient(180deg,var(--danger-bg),#fff 70%) }
.stat-strip div:first-child { border:0 }
.stat-strip span, small { color:var(--muted); font-size:var(--small); font-weight:400 }
.stat-strip strong { display:block; font-size:30px; font-weight:700; line-height:1.3; color:var(--ink) }
.stat-strip strong.urgent { color:var(--danger) }
.wb-grid .card { margin:0; min-width:0 }
header, .search, .person, .alert-item { display:flex; justify-content:space-between; align-items:center; gap:12px }
header { margin-bottom:12px; min-height:36px }
@media(min-width:1121px) {
  .wb-grid { align-items:stretch }
  .wb-grid .alert-item { min-height:93px }
}
h3 { margin:0; font-size:1.12rem; font-weight:600; display:flex; align-items:center; gap:8px }
h3::before { content:''; width:4px; height:1em; border-radius:2px; background:var(--brand) }
.person, .alert-item { padding:12px 10px; margin:0 -10px; min-height:74px; border-top:1px solid var(--line-soft); border-radius:10px; color:var(--ink); flex-wrap:wrap; transition:background .15s }
.alert-item::before { content:''; height:36px; width:4px; background:var(--danger); border-radius:2px }
.alert-item div, .person div:first-child { flex:1; overflow-wrap:anywhere }
.alert-item:hover, .person:hover { background:var(--brand-soft) }
.alert-item span, .person a { font-weight:600; color:var(--brand) }
.person .warn { color:var(--danger); background:var(--danger-bg); border:1px solid var(--danger-line); padding:2px 10px; border-radius:999px; font-size:var(--small) }
.person > a:not(.warn) { color:var(--muted); font-weight:500; font-size:var(--small) }
.person .table-actions { align-items:center; gap:16px }
.search { margin-bottom:12px }
small { display:block; margin-top:2px }
h2 small { display:inline; margin-left:8px }
@media(max-width:1120px) { .wb-grid { grid-template-columns:1fr } }
@media(max-width:600px) {
  .stat-strip { grid-template-columns:repeat(2,1fr) }
  .stat-strip div { padding:12px }
  .person .table-actions { width:100%; justify-content:space-around }
  .person a, header a { display:inline-flex; align-items:center; min-height:44px }
}
</style>
