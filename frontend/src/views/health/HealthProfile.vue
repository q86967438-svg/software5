<template>
  <div>
    <div class="page-head">
      <div>
        <h2>健康档案</h2>
        <p>老人健康档案与紧急联系人信息（仅负责医生可编辑）</p>
      </div>
      <ElderPicker v-model="selectedId" />
    </div>

    <div class="card">
      <div class="toolbar">
        <h3 class="card-title" style="margin: 0">档案信息</h3>
        <div class="spacer"></div>
        <el-button v-if="!editing && session.user?.role === 'DOCTOR'" type="primary" :disabled="!profile" @click="startEdit">
          编辑档案
        </el-button>
        <template v-if="editing">
          <el-button @click="editing = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="save">保存档案</el-button>
        </template>
      </div>

      <el-skeleton v-if="loading" :rows="5" animated />
      <template v-else-if="profile">
        <el-descriptions v-if="!editing" :column="2" border>
          <el-descriptions-item label="老人姓名">{{ profile.elderlyName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="性别">{{ genderText(profile.gender) }}</el-descriptions-item>
          <el-descriptions-item label="出生日期">{{ profile.birthDate || '—' }}</el-descriptions-item>
          <el-descriptions-item label="紧急联系人">{{ profile.emergencyContactName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="紧急联系电话">{{ profile.emergencyContactPhone || '—' }}</el-descriptions-item>
          <el-descriptions-item label="档案版本">v{{ profile.version }}</el-descriptions-item>
          <el-descriptions-item label="慢病史" :span="2">{{ profile.medicalHistory || '无' }}</el-descriptions-item>
          <el-descriptions-item label="过敏史" :span="2">{{ profile.allergy || '无' }}</el-descriptions-item>
          <el-descriptions-item label="最近更新" :span="2">{{ fmtTime(profile.updatedAt) }}</el-descriptions-item>
        </el-descriptions>

        <el-form v-else :model="form" label-width="110px" style="max-width: 720px">
          <el-form-item label="性别">
            <el-select v-model="form.gender" clearable placeholder="请选择">
              <el-option label="男" value="MALE" />
              <el-option label="女" value="FEMALE" />
            </el-select>
          </el-form-item>
          <el-form-item label="出生日期">
            <el-date-picker
              v-model="form.birthDate"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="请选择出生日期"
              style="width: 220px"
            />
          </el-form-item>
          <el-form-item label="慢病史">
            <el-input v-model="form.medicalHistory" type="textarea" :rows="3" maxlength="1000" show-word-limit />
          </el-form-item>
          <el-form-item label="过敏史">
            <el-input v-model="form.allergy" type="textarea" :rows="2" maxlength="500" show-word-limit />
          </el-form-item>
          <el-form-item label="紧急联系人">
            <el-input v-model="form.emergencyContactName" maxlength="32" />
          </el-form-item>
          <el-form-item label="紧急联系电话">
            <el-input v-model="form.emergencyContactPhone" maxlength="11" placeholder="11位手机号" />
          </el-form-item>
        </el-form>
      </template>
      <div v-else class="empty">请选择一位老人查看健康档案</div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import ElderPicker from '../../components/ElderPicker.vue'
import { request } from '../../api/request'
import { session } from '../../store'
import { fmtTime } from '../../utils/format'

const route = useRoute()
const selectedId = ref(route.query.elderlyId ? Number(route.query.elderlyId) : null)
const loading = ref(false)
const saving = ref(false)
const editing = ref(false)
const profile = ref(null)
const form = reactive({
  gender: '', birthDate: '', medicalHistory: '', allergy: '',
  emergencyContactName: '', emergencyContactPhone: '', version: 0,
})

function genderText(gender) {
  return { MALE: '男', FEMALE: '女' }[gender] || '—'
}

function fillForm() {
  const p = profile.value || {}
  Object.assign(form, {
    gender: p.gender || '',
    birthDate: p.birthDate || '',
    medicalHistory: p.medicalHistory || '',
    allergy: p.allergy || '',
    emergencyContactName: p.emergencyContactName || '',
    emergencyContactPhone: p.emergencyContactPhone || '',
    version: p.version || 0,
  })
}

let version = 0
async function load() {
  const current = ++version
  editing.value = false
  profile.value = null
  if (!selectedId.value) {
    loading.value = false
    return
  }
  loading.value = true
  try {
    const data = await request(`/health/elders/${selectedId.value}/profile`)
    if (current !== version) return
    profile.value = data
    fillForm()
  } catch (err) {
    if (current !== version) return
    ElMessage.error(err.message || '加载健康档案失败')
  } finally {
    if (current === version) loading.value = false
  }
}

function startEdit() {
  fillForm()
  editing.value = true
}

async function save() {
  if (form.emergencyContactPhone && !/^1\d{10}$/.test(form.emergencyContactPhone.trim())) {
    ElMessage.warning('请输入正确的11位紧急联系电话')
    return
  }
  saving.value = true
  const current = version
  try {
    const data = await request(`/health/elders/${selectedId.value}/profile`, {
      method: 'PUT',
      body: {
        gender: form.gender || null,
        birthDate: form.birthDate || null,
        medicalHistory: form.medicalHistory || null,
        allergy: form.allergy || null,
        emergencyContactName: form.emergencyContactName || null,
        emergencyContactPhone: form.emergencyContactPhone || null,
        version: form.version,
      },
    })
    if (current !== version) return
    profile.value = data
    editing.value = false
    fillForm()
    ElMessage.success('健康档案已保存')
  } catch (err) {
    if (current !== version) return
    ElMessage.error(err.message || '保存失败')
    if (err.status === 409) load()
  } finally {
    saving.value = false
  }
}

watch(selectedId, load)
onMounted(load)
</script>
