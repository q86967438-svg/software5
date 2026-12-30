<template>
  <div class="auth-page">
    <div class="auth-panel">
      <div class="auth-brand">
        <div>
          <div class="auth-logo"><BrandLogo :size="48" /><h1>邻安</h1></div>
          <p class="auth-lead">社区智慧养老健康监测平台</p>
          <p>连接老人、家属与家庭医生</p>
        </div>
        <ul class="auth-features">
          <li><UiIcon name="records" :size="20" /><span>健康记录</span></li>
          <li><UiIcon name="alert" :size="20" /><span>风险预警</span></li>
          <li><UiIcon name="chat" :size="20" /><span>医患沟通</span></li>
          <li><UiIcon name="trend" :size="20" /><span>趋势报告</span></li>
        </ul>
      </div>
      <div class="auth-form">
        <h2>欢迎登录</h2>
        <div class="sub">请使用邻安账号登录</div>
        <el-alert
          v-if="route.query.expired"
          title="登录已失效，请重新登录"
          type="warning"
          :closable="false"
          style="margin-bottom: 16px"
        />
        <el-form :model="form" label-position="top" @submit.prevent="submit">
          <el-form-item label="用户名">
            <el-input v-model="form.username" size="large" placeholder="请输入用户名" autocomplete="username" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input
              v-model="form.password"
              size="large"
              type="password"
              show-password
              placeholder="请输入密码"
              autocomplete="current-password"
            />
          </el-form-item>
          <el-button class="auth-submit" type="primary" size="large" :loading="loading" native-type="submit">
            登录
          </el-button>
        </el-form>
        <div class="auth-switch">
          <span class="muted">还没有账号？</span>
          <el-button link type="primary" @click="router.push('/register')">注册老人 / 家属账号</el-button>
        </div>
        <div class="login-tip">
          医生账号由管理员创建
          <el-alert v-if="statusText === '暂未连接'" title="暂时无法连接服务，请稍后重试" type="error" :closable="false" />
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { request } from '../../api/request'
import { session } from '../../store'
import UiIcon from '../../components/UiIcon.vue'
import BrandLogo from '../../components/BrandLogo.vue'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const statusText = ref('')
const form = reactive({
  username: route.query.username || '',
  password: '',
})

async function submit() {
  if (loading.value) return
  if (!form.username.trim() || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const data = await request('/user/auth/login', {
      method: 'POST',
      body: { username: form.username.trim(), password: form.password },
    })
    session.setAuth(data)
    ElMessage.success(`欢迎回来，${data.user?.realName || data.user?.username}`)
    if (data.mustChangePassword) {
      router.replace('/user/profile')
    } else {
      const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
      router.replace(redirect)
    }
  } catch (err) {
    ElMessage.error(err.message || '登录失败')
  } finally {
    loading.value = false
  }
}

async function loadStatus() {
  try {
    const data = await request('/system/status')
    statusText.value = data?.status === 'UP' ? '正常' : (data?.status || '已连接')
  } catch {
    statusText.value = '暂未连接'
  }
}

onMounted(loadStatus)
</script>
