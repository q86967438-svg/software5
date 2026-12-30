<template>
  <el-config-provider :locale="zhCn">
  <template v-if="route.meta.public">
    <div class="public-access">
      <button class="font-toggle" :aria-pressed="senior" @click="toggleFont">
        <UiIcon name="text" :size="18" /><span>{{ fontLabel }}</span>
      </button>
    </div>
    <router-view />
  </template>
  <div v-else class="app-shell">
    <aside class="sidebar">
      <router-link class="brand" to="/">
        <BrandLogo :size="40" />
        <div>
          <div class="brand-title">邻安</div>
          <div class="brand-sub">社区智慧养老守护</div>
        </div>
      </router-link>
      <button class="menu-toggle" aria-controls="main-nav" :aria-expanded="expanded" @click="expanded = !expanded">
        <UiIcon :name="expanded ? 'close' : 'menu'" :size="20" /><span>{{ expanded ? '收起菜单' : '打开菜单' }}</span>
      </button>
      <nav id="main-nav" aria-label="主导航" class="nav" :class="{ expanded }" @click="expanded = false">
        <router-link
          v-for="item in menus"
          :key="item.path"
          :to="item.path"
          class="nav-item"
          :class="{ active: isActive(item.path) }"
          :aria-current="isActive(item.path) ? 'page' : undefined"
        >
          <UiIcon class="nav-icon" :name="item.icon || 'dashboard'" :size="20" />
          <span>{{ item.label }}</span>
        </router-link>
      </nav>
    </aside>
    <div class="main-wrap">
      <header class="topbar">
        <div class="topbar-left">
          <span class="topbar-crumb">邻安</span><span class="topbar-sep" aria-hidden="true">/</span><span class="topbar-title">{{ route.meta.title || '首页' }}</span>
        </div>
        <div class="topbar-right">
          <button class="font-toggle" :aria-pressed="senior" @click="toggleFont">
            <UiIcon name="text" :size="18" /><span>{{ fontLabel }}</span>
          </button>
          <span class="identity">
            <span class="avatar" aria-hidden="true">{{ (session.user?.realName || '邻').slice(0, 1) }}</span>
            <span class="identity-text">
              <b>{{ session.user?.realName }}</b>
              <small>{{ roleLabel(session.user?.role) }}</small>
            </span>
          </span>
          <el-button class="logout-btn" link @click="logout"><UiIcon name="logout" :size="18" /><span>退出</span></el-button>
        </div>
      </header>
      <main class="content">
        <router-view />
      </main>
    </div>
  </div>
  </el-config-provider>
</template>

<script setup>
import { computed, ref, watch, onBeforeUnmount, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { ElConfigProvider, ElMessage } from 'element-plus'
import { request } from './api/request'
import { session, ROLE_LABEL } from './store'
import UiIcon from './components/UiIcon.vue'
import BrandLogo from './components/BrandLogo.vue'

const route = useRoute()
const router = useRouter()

const expanded = ref(false)
const senior = ref(false)
const fontLabel = computed(() => senior.value ? '标准字号' : '大字模式')
const preference = computed(() => 'la-senior:' + (session.user?.id ?? session.user?.username ?? 'guest'))
watch([preference, () => session.user?.role], ([key, role]) => {
  const stored = localStorage.getItem(key)
  senior.value = stored === null ? role === 'ELDER' : stored === 'true'
}, { immediate: true })
watch(senior, enabled => document.documentElement.classList.toggle('senior', enabled), { immediate: true })
watch(() => route.path, () => { expanded.value = false })

function toggleFont() {
  senior.value = !senior.value
  localStorage.setItem(preference.value, String(senior.value))
}

const MENUS = {
  ELDER: [
    { path: '/health/profile', label: '健康档案', icon: 'profile' },
    { path: '/health/records', label: '健康记录', icon: 'records' },
    { path: '/message/announcements', label: '健康资讯', icon: 'news' },
    { path: '/message/chat', label: '医患沟通', icon: 'chat' },
    { path: '/message/notices', label: '报告通知', icon: 'inbox' },
    { path: '/analysis/reports', label: '我的报告', icon: 'report' },
    { path: '/user/profile', label: '个人中心', icon: 'user' },
  ],
  FAMILY: [
    { path: '/health/profile', label: '健康档案', icon: 'profile' },
    { path: '/health/records', label: '健康记录', icon: 'records' },
    { path: '/message/announcements', label: '健康资讯', icon: 'news' },
    { path: '/message/chat', label: '医患沟通', icon: 'chat' },
    { path: '/message/notices', label: '报告通知', icon: 'inbox' },
    { path: '/analysis/reports', label: '我的报告', icon: 'report' },
    { path: '/user/profile', label: '个人中心', icon: 'user' },
  ],
  DOCTOR: [
    { path: '/health/workbench', label: '医生工作台', icon: 'dashboard' },
    { path: '/health/elders', label: '负责老人', icon: 'elders' },
    { path: '/health/records', label: '健康记录', icon: 'records' },
    { path: '/health/alerts', label: '预警处理', icon: 'alert' },
    { path: '/health/thresholds', label: '阈值设置', icon: 'threshold' },
    { path: '/message/announcements', label: '健康资讯', icon: 'news' },
    { path: '/message/chat', label: '医患沟通', icon: 'chat' },
    { path: '/analysis/trends', label: '趋势分析', icon: 'trend' },
    { path: '/analysis/reports', label: '报告管理', icon: 'report' },
    { path: '/message/notices', label: '消息通知', icon: 'inbox' },
    { path: '/user/profile', label: '个人中心', icon: 'user' },
  ],
  ADMIN: [
    { path: '/admin/users', label: '用户账号', icon: 'user' },
    { path: '/admin/doctors', label: '医生账号', icon: 'doctor' },
    { path: '/admin/relations', label: '关系绑定', icon: 'link' },
    { path: '/message/admin/announcements', label: '公告管理', icon: 'megaphone' },
    { path: '/message/announcements', label: '资讯预览', icon: 'eye' },
    { path: '/user/profile', label: '个人中心', icon: 'user' },
  ],
}

const menus = computed(() => {
  if (session.user?.mustChangePassword) {
    return [{ path: '/user/profile', label: '修改初始密码', icon: 'key' }]
  }
  return MENUS[session.user?.role] || []
})

function isActive(path) {
  const current = route.path
  if (path === '/health/records') {
    return current.startsWith('/health/records')
  }
  if (path === '/health/elders') {
    return current.startsWith('/health/elders') || (session.user?.role === 'DOCTOR' && current.startsWith('/health/profile'))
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
