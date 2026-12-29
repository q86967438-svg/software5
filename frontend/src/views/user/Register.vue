<template>
  <div class="auth-page">
    <div class="auth-panel">
      <div class="auth-brand">
        <div>
          <div class="brand-mark" style="margin-bottom: 18px">邻</div>
          <h1>邻安</h1>
          <p>注册后，老人可记录自己的健康数据；家属绑定老人后可协助代报、查看记录与接收报告通知。</p>
        </div>
        <p style="font-size: 13px">医生账号仅由管理员创建，不开放自助注册</p>
      </div>
      <div class="auth-form">
        <h2>创建账号</h2>
        <div class="sub">请填写真实信息，便于医生与家属识别</div>
        <el-form :model="form" label-position="top">
          <el-form-item label="账号角色">
            <el-radio-group v-model="form.role">
              <el-radio-button value="ELDER">老人</el-radio-button>
              <el-radio-button value="FAMILY">家属</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="用户名">
            <el-input v-model="form.username" placeholder="3～32位字母、数字或下划线" />
          </el-form-item>
          <el-form-item label="真实姓名">
            <el-input v-model="form.realName" placeholder="请输入姓名" />
          </el-form-item>
          <el-form-item label="手机号">
            <el-input v-model="form.phone" maxlength="11" placeholder="11位手机号" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input v-model="form.password" type="password" show-password placeholder="6～32位密码" />
          </el-form-item>
          <el-form-item label="确认密码">
            <el-input v-model="form.confirmPassword" type="password" show-password placeholder="再次输入密码" />
          </el-form-item>
          <el-button type="primary" size="large" style="width: 100%" :loading="loading" @click="submit">
            注册
          </el-button>
        </el-form>
        <div style="margin-top: 14px; text-align: right">
          <el-button link type="primary" @click="router.push('/login')">已有账号，返回登录</el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { request } from '../../api/request'

const router = useRouter()
const loading = ref(false)
const form = reactive({
  role: 'ELDER',
  username: '',
  realName: '',
  phone: '',
  password: '',
  confirmPassword: '',
})

async function submit() {
  if (!form.username.trim() || !form.realName.trim() || !form.phone.trim() || !form.password) {
    ElMessage.warning('请完整填写注册信息')
    return
  }
  if (!/^1\d{10}$/.test(form.phone.trim())) {
    ElMessage.warning('请输入11位手机号')
    return
  }
  if (form.password.length < 6 || form.password.length > 32) {
    ElMessage.warning('密码长度须为6～32位')
    return
  }
  if (form.password !== form.confirmPassword) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  loading.value = true
  try {
    await request('/user/auth/register', {
      method: 'POST',
      body: {
        username: form.username.trim(),
        realName: form.realName.trim(),
        phone: form.phone.trim(),
        password: form.password,
        confirmPassword: form.confirmPassword,
        role: form.role,
      },
    })
    ElMessage.success('注册成功，请登录')
    router.replace({ path: '/login', query: { username: form.username.trim() } })
  } catch (err) {
    ElMessage.error(err.message || '注册失败')
  } finally {
    loading.value = false
  }
}
</script>