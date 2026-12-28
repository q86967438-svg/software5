<script setup>
import { ref, onMounted } from 'vue'
import { request } from '../api/request'
import { ElButton } from 'element-plus'
import 'element-plus/es/components/button/style/css'

const modules = [
  { path: '/user', owner: 'A', title: '用户与权限', description: '账号管理、医患关系与访问授权' },
  { path: '/health', owner: 'B', title: '健康监测', description: '健康档案、指标上报与异常提醒' },
  { path: '/message', owner: 'C', title: '资讯与沟通', description: '健康知识、公告与医患消息' },
  { path: '/analysis', owner: 'D', title: '趋势与报告', description: '指标趋势、建议报告与推送' },
]
const status = ref('')
const loading = ref(false)
const online = ref(false)

async function check() {
  loading.value = true
  online.value = false
  status.value = '正在检查连接…'
  try {
    const data = await request('/system/status', { signal: AbortSignal.timeout(6000) })
    online.value = data.database === 'UP'
    status.value = online.value ? '后端与数据库已连接' : '数据库未连接'
  } catch (error) {
    status.value = error.name === 'TimeoutError' ? '连接超时' : error.message
  } finally {
    loading.value = false
  }
}
onMounted(check)
</script>

<template>
  <small>第 5 组　/　选题 10</small>
  <h1>开发工作台</h1>
  <div class="connection">
    <span role="status" :class="{ online }">{{ status }}</span>
    <ElButton round :loading="loading" @click="check">重新检测</ElButton>
  </div>
  <div class="grid">
    <RouterLink v-for="item in modules" :key="item.path" :to="item.path" class="panel">
      <small>成员 {{ item.owner }} · 待开发</small>
      <h2>{{ item.title }} <span aria-hidden="true">→</span></h2>
      <p>{{ item.description }}</p>
    </RouterLink>
  </div>
</template>
