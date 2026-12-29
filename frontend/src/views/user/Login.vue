<template>
  <div class="auth-page">
    <div class="auth-panel">
      <div class="auth-brand">
        <div>
          <div class="brand-mark" style="margin-bottom: 18px">邻</div>
          <h1>邻安</h1>
          <p>社区智慧养老健康监测平台<br />连接老人、家属与家庭医生，让每一次健康变化都被温柔看见。</p>
        </div>
        <p style="font-size: 13px">健康记录 · 风险预警 · 医患沟通 · 趋势报告</p>
      </div>
      <div class="auth-form">
        <h2>欢迎登录</h2>
        <div class="sub">使用账号进入邻安健康守护平台</div>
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
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-button type="primary" size="large" style="width: 100%" :loading="loading" @click="submit">
            登录
          </el-button>
        </el-form>
        <div style="margin-top: 16px; display: flex; justify-content: space-between; align-items: center">
          <span class="muted">还没有账号？</span>
          <el-button link type="primary" @click="router.push('/register')">注册老人 / 家属账号</el-button>
        </div>
        <div class="login-tip">
          老人与家属可自助注册；医生账号由管理员创建；管理员账号通过部署环境变量初始化，不在页面提供默认凭据。
          <span v-if="statusText" style="display: block; margin-top: 6px">服务状态：{{ statusText }}</span>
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

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const statusText = ref('')
const form = reactive({
  username: route.query.username || '',
  password: '',
})

async function submit() {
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