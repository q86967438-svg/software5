<template>
  <router-view v-if="route.meta.public" />
  <div v-else class="app-shell">
    <aside class="sidebar">
      <router-link class="brand" to="/">
        <div class="brand-mark">邻</div>
        <div>
          <div class="brand-title">邻安</div>
          <div class="brand-sub">社区智慧养老守护</div>
        </div>
      </router-link>
      <nav class="nav">
        <router-link
          v-for="item in menus"
          :key="item.path"
          :to="item.path"
          class="nav-item"
          :class="{ active: isActive(item.path) }"
        >
          <span class="nav-dot"></span>
          <span>{{ item.label }}</span>
        </router-link>
      </nav>
      <div class="sidebar-foot">
        <strong>{{ session.user?.realName || '未登录' }}</strong>
        <span>{{ roleLabel(session.user?.role) }} · {{ session.user?.username }}</span>
      </div>
    </aside>
    <div class="main-wrap">
      <header class="topbar">
        <div class="topbar-title">{{ route.meta.title || '工作台' }}</div>
        <div class="topbar-right">
          <span class="role-badge">{{ roleLabel(session.user?.role) }}</span>
          <span>{{ session.user?.realName }}</span>
          <el-button link type="primary" @click="router.push('/user/profile')">个人中心</el-button>
          <el-button link @click="logout">退出登录</el-button>
        </div>
      </header>
      <main class="content">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { request } from './api/request'
import { session, ROLE_LABEL } from './store'

const route = useRoute()
const router = useRouter()

const MENUS = {
  ELDER: [
    { path: '/health/profile', label: '健康档案' },
    { path: '/health/records', label: '健康记录' },
    { path: '/message/announcements', label: '健康资讯' },
    { path: '/message/chat', label: '医患沟通' },
    { path: '/message/notices', label: '报告通知' },
    { path: '/analysis/reports', label: '我的报告' },
    { path: '/user/profile', label: '个人中心' },
  ],
  FAMILY: [
    { path: '/health/profile', label: '健康档案' },
    { path: '/health/records', label: '健康记录' },
    { path: '/message/announcements', label: '健康资讯' },
    { path: '/message/chat', label: '医患沟通' },
    { path: '/message/notices', label: '报告通知' },
    { path: '/analysis/reports', label: '我的报告' },
    { path: '/user/profile', label: '个人中心' },
  ],
  DOCTOR: [
    { path: '/health/workbench', label: '医生工作台' },
    { path: '/health/elders', label: '负责老人' },
    { path: '/health/records', label: '健康记录' },
    { path: '/health/alerts', label: '预警处理' },
    { path: '/health/thresholds', label: '阈值设置' },
    { path: '/message/announcements', label: '健康资讯' },
    { path: '/message/chat', label: '医患沟通' },
    { path: '/analysis/trends', label: '趋势分析' },
    { path: '/analysis/reports', label: '报告管理' },
    { path: '/message/notices', label: '消息通知' },
    { path: '/user/profile', label: '个人中心' },
  ],
  ADMIN: [
    { path: '/admin/users', label: '用户账号' },
    { path: '/admin/doctors', label: '医生账号' },
    { path: '/admin/relations', label: '关系绑定' },
    { path: '/message/admin/announcements', label: '公告管理' },
    { path: '/message/announcements', label: '资讯预览' },
    { path: '/user/profile', label: '个人中心' },
  ],
}

const menus = computed(() => {
  if (session.user?.mustChangePassword) {
    return [{ path: '/user/profile', label: '修改初始密码' }]
  }
  return MENUS[session.user?.role] || []
})

function isActive(path) {
  const current = route.path
  if (path === '/health/records') {
    return current.startsWith('/health/records') || current.startsWith('/health/profile')
  }
  if (path === '/health/elders') {
    return current.startsWith('/health/elders')
  }
  if (path === '/analysis/reports' || path === '/my/reports') {
    return current.startsWith('/analysis/reports')
  }
  if (path === '/message/announcements') {
    return current.startsWith('/message/announcements')
      && !current.startsWith('/message/admin')
  }
  if (path === '/user/profile') {
    return current.startsWith('/user/profile')
  }
  return current === path || current.startsWith(path + '/')
}

function roleLabel(role) {
  return ROLE_LABEL[role] || role || ''
}

async function logout() {
  try {
    await request('/user/auth/logout', { method: 'POST' })
  } catch {
    // 即使后端不可达也清理本地会话
  }
  session.clear()
  ElMessage.success('已安全退出')
  router.replace('/login')
}

async function onAuthExpired() {
  router.replace({ path: '/login', query: { expired: '1' } })
}

async function refreshMe() {
  if (!session.accessToken) return
  try {
    const me = await request('/user/auth/me')
    session.setMe(me)
    if (me.mustChangePassword && route.path !== '/user/profile') {
      router.replace('/user/profile')
    }
  } catch {
    // 401 时 request 内部已触发 auth-expired
  }
}

onMounted(() => {
  window.addEventListener('auth-expired', onAuthExpired)
  refreshMe()
})

onBeforeUnmount(() => {
  window.removeEventListener('auth-expired', onAuthExpired)
})
</script>