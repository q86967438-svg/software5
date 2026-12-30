<template>
  <div>
    <div class="page-head">
      <div>
        <h2>{{ forceChange ? '首次登录请修改密码' : '个人中心' }}</h2>
        <p v-if="forceChange">当前账号使用初始密码，请先修改密码后再使用其他功能。</p>
        <p v-else>维护个人资料与登录密码</p>
      </div>
    </div>

    <el-alert
      v-if="forceChange"
      title="为保障账号安全，修改密码后需要重新登录"
      type="warning"
      :closable="false"
      style="margin-bottom: 16px"
    />

    <div v-if="!forceChange" class="card">
      <h3 class="card-title">基本资料</h3>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="用户名">{{ me.username }}</el-descriptions-item>
        <el-descriptions-item label="角色">{{ roleLabel(me.role) }}</el-descriptions-item>
        <el-descriptions-item label="真实姓名">{{ me.realName }}</el-descriptions-item>
        <el-descriptions-item label="手机号">{{ me.phone || '—' }}</el-descriptions-item>
      </el-descriptions>
      <el-form :model="profileForm" label-width="90px" style="margin-top: 18px; max-width: 480px">
        <el-form-item label="真实姓名">
          <el-input v-model="profileForm.realName" maxlength="32" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="profileForm.phone" maxlength="11" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="savingProfile" @click="saveProfile">保存资料</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="card">
      <h3 class="card-title">{{ forceChange ? '设置新密码' : '修改密码' }}</h3>
      <el-form :model="pwdForm" label-width="100px" style="max-width: 480px">
        <el-form-item label="原密码">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="6～32位" />
        </el-form-item>
        <el-form-item label="确认新密码">
          <el-input v-model="pwdForm.confirmPassword" type="password" show-password />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="savingPwd" @click="changePassword">修改密码</el-button>
        </el-form-item>
      </el-form>
      <div class="muted">修改密码后，该账号所有已登录会话的令牌都会失效，需要重新登录。</div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { request } from '../../api/request'
import { session } from '../../store'
import { roleLabel } from '../../utils/format'

const route = useRoute()
const router = useRouter()
const me = ref({ ...(session.user || {}) })
const savingProfile = ref(false)
const savingPwd = ref(false)
const profileForm = reactive({ realName: '', phone: '' })
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const forceChange = computed(() => !!me.value.mustChangePassword || route.query.force === '1')

async function loadMe() {
  try {
    const data = await request('/user/auth/me')
    me.value = data
    session.setMe(data)
    profileForm.realName = data.realName || ''
    profileForm.phone = data.phone || ''
  } catch (err) {
    ElMessage.error(err.message || '加载失败')
  }
}

async function saveProfile() {
  if (!profileForm.realName.trim()) {
    ElMessage.warning('请填写真实姓名')
    return
  }
  if (!/^1\d{10}$/.test(profileForm.phone.trim())) {
    ElMessage.warning('请输入11位手机号')
    return
  }
  savingProfile.value = true
  try {
    const data = await request('/user/profile', { method: 'PUT', body: profileForm })
    me.value = data
    session.setMe(data)
    ElMessage.success('资料已更新')
  } catch (err) {
    ElMessage.error(err.message || '保存失败')
  } finally {
    savingProfile.value = false
  }
}

async function changePassword() {
  if (!pwdForm.oldPassword || !pwdForm.newPassword) {
    ElMessage.warning('请填写原密码和新密码')
    return
  }
  if (pwdForm.newPassword.length < 6 || pwdForm.newPassword.length > 32) {
    ElMessage.warning('新密码长度须为6～32位')
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  savingPwd.value = true
  try {
    await request('/user/password', {
      method: 'PUT',
      body: {
        oldPassword: pwdForm.oldPassword,
        newPassword: pwdForm.newPassword,
        confirmPassword: pwdForm.confirmPassword,
      },
    })
    ElMessage.success('密码修改成功，请重新登录')
    session.clear()
    router.replace('/login')
  } catch (err) {
    ElMessage.error(err.message || '修改失败')
  } finally {
    savingPwd.value = false
  }
}

onMounted(loadMe)
</script>