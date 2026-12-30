import { createRouter, createWebHashHistory } from 'vue-router'
import { session } from './store'

const routes = [
  {
    path: '/login',
    component: () => import('./views/user/Login.vue'),
    meta: { public: true, title: '登录' },
  },
  {
    path: '/register',
    component: () => import('./views/user/Register.vue'),
    meta: { public: true, title: '注册' },
  },
  {
    path: '/',
    redirect: () => {
      if (!session.accessToken) return '/login'
      const role = session.user?.role
      if (role === 'ADMIN') return '/admin/users'
      if (role === 'DOCTOR') return '/health/workbench'
      return '/health/records'
    },
  },
  {
    path: '/health/profile/:elderlyId?',
    component: () => import('./views/health/HealthProfile.vue'),
    meta: { title: '健康档案', roles: ['ELDER', 'FAMILY', 'DOCTOR'] },
  },
  {
    path: '/health/records/:elderlyId?',
    component: () => import('./views/health/HealthRecords.vue'),
    meta: { title: '健康记录', roles: ['ELDER', 'FAMILY', 'DOCTOR'] },
  },
  {
    path: '/health/workbench',
    component: () => import('./views/health/DoctorWorkbench.vue'),
    meta: { title: '医生工作台', roles: ['DOCTOR'] },
  },
  {
    path: '/health/elders',
    component: () => import('./views/user/DoctorElders.vue'),
    meta: { title: '负责老人', roles: ['DOCTOR'] },
  },
  {
    path: '/health/alerts',
    component: () => import('./views/health/HealthAlerts.vue'),
    meta: { title: '预警处理', roles: ['DOCTOR'] },
  },
  {
    path: '/health/thresholds/:elderlyId?',
    component: () => import('./views/health/HealthThresholds.vue'),
    meta: { title: '阈值设置', roles: ['DOCTOR'] },
  },
  {
    path: '/message/announcements',
    component: () => import('./views/message/Announcements.vue'),
    meta: { title: '健康资讯' },
  },
  {
    path: '/message/announcements/:id',
    component: () => import('./views/message/AnnouncementDetail.vue'),
    meta: { title: '资讯详情' },
  },
  {
    path: '/message/admin/announcements',
    component: () => import('./views/message/AnnouncementAdmin.vue'),
    meta: { title: '公告管理', roles: ['ADMIN'] },
  },
  {
    path: '/message/chat',
    component: () => import('./views/message/Chat.vue'),
    meta: { title: '医患沟通', roles: ['ELDER', 'FAMILY', 'DOCTOR'] },
  },
  {
    path: '/message/notices',
    component: () => import('./views/message/Notices.vue'),
    meta: { title: '报告通知', roles: ['ELDER', 'FAMILY', 'DOCTOR'] },
  },
  {
    path: '/analysis/trends',
    component: () => import('./views/analysis/Trends.vue'),
    meta: { title: '趋势分析', roles: ['DOCTOR'] },
  },
  {
    path: '/analysis/reports',
    component: () => import('./views/analysis/Reports.vue'),
    meta: { title: '健康报告', roles: ['ELDER', 'FAMILY', 'DOCTOR'] },
  },
  {
    path: '/analysis/reports/:id',
    component: () => import('./views/analysis/ReportDetail.vue'),
    meta: { title: '报告详情', roles: ['ELDER', 'FAMILY', 'DOCTOR'] },
  },
  {
    path: '/admin/users',
    component: () => import('./views/user/AdminConsole.vue'),
    props: { mode: 'users' },
    meta: { title: '用户账号', roles: ['ADMIN'] },
  },
  {
    path: '/admin/doctors',
    component: () => import('./views/user/AdminConsole.vue'),
    props: { mode: 'doctors' },
    meta: { title: '医生账号', roles: ['ADMIN'] },
  },
  {
    path: '/admin/relations',
    component: () => import('./views/user/AdminConsole.vue'),
    props: { mode: 'relations' },
    meta: { title: '关系绑定', roles: ['ADMIN'] },
  },
  {
    path: '/user/profile',
    component: () => import('./views/user/Profile.vue'),
    meta: { title: '个人中心' },
  },
  {
    path: '/user',
    redirect: '/',
  },
  {
    path: '/health',
    redirect: () => (session.user?.role === 'DOCTOR' ? '/health/workbench' : '/health/records'),
  },
  {
    path: '/message',
    redirect: '/message/announcements',
  },
  {
    path: '/analysis',
    redirect: '/analysis/trends',
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/',
  },
]

const router = createRouter({
  history: createWebHashHistory(),
  routes,
  scrollBehavior() {
    return { top: 0 }
  },
})

router.beforeEach((to) => {
  if (to.meta.public) {
    return true
  }
  if (!session.accessToken) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (session.user?.mustChangePassword && to.path !== '/user/profile') {
    return { path: '/user/profile', query: { force: '1' } }
  }
  if (to.meta.roles && !to.meta.roles.includes(session.user?.role)) {
    return { path: '/' }
  }
  return true
})

router.afterEach((to) => {
  document.title = `${to.meta.title || '邻安'} · 邻安健康守护平台`
})

export default router
