<template>
  <div>
    <div class="page-head">
      <div>
        <h2>{{ title }}</h2>
        <p>{{ subtitle }}</p>
      </div>
    </div>

    <!-- 用户账号 -->
    <div v-if="mode === 'users' || mode === 'doctors'" class="card">
      <div class="toolbar">
        <el-select v-if="mode === 'users'" v-model="filters.role" placeholder="账号角色" clearable style="width: 130px">
          <el-option label="老人" value="ELDER" />
          <el-option label="家属" value="FAMILY" />
        </el-select>
        <el-select v-model="filters.status" placeholder="状态" clearable style="width: 130px">
          <el-option label="启用" value="ENABLED" />
          <el-option label="禁用" value="DISABLED" />
        </el-select>
        <el-input
          v-model="filters.keyword"
          placeholder="搜索用户名 / 姓名 / 手机号"
          clearable
          style="width: 230px"
          @keyup.enter="loadList(1)"
        />
        <el-button type="primary" @click="loadList(1)">查询</el-button>
        <div class="spacer"></div>
        <el-button type="primary" @click="openCreate">
          {{ mode === 'users' ? '新增老人 / 家属' : '新增医生' }}
        </el-button>
      </div>

      <el-table :data="rows" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="username" label="用户名" min-width="120" />
        <el-table-column prop="realName" label="姓名" min-width="100" />
        <el-table-column prop="phone" label="手机号" min-width="130" />
        <el-table-column v-if="mode === 'users'" label="角色" width="90">
          <template #default="{ row }">{{ roleLabel(row.role) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <span class="tag" :class="row.status === 'ENABLED' ? 'ok' : 'danger'">
              {{ row.status === 'ENABLED' ? '启用' : '禁用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="首次改密" width="95">
          <template #default="{ row }">{{ row.mustChangePassword ? '待改密' : '否' }}</template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="150">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button size="small" @click="openEdit(row)">编辑</el-button>
              <el-button size="small" :type="row.status === 'ENABLED' ? 'warning' : 'success'" @click="toggleStatus(row)">
                {{ row.status === 'ENABLED' ? '禁用' : '启用' }}
              </el-button>
              <el-button size="small" @click="resetPassword(row)">重置密码</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination">
        <el-pagination
          v-model:current-page="pager.page"
          v-model:page-size="pager.size"
          :total="pager.total"
          layout="total, sizes, prev, pager, next"
          :page-sizes="[10, 20, 50]"
          @current-change="loadList(pager.page)"
          @size-change="loadList(1)"
        />
      </div>
    </div>

    <!-- 关系绑定 -->
    <div v-if="mode === 'relations'" class="card">
      <el-tabs v-model="relationTab" @tab-change="loadRelationOptions">
        <el-tab-pane label="医患关系（医生—老人）" name="doctor" />
        <el-tab-pane label="家属关系（家属—老人）" name="family" />
      </el-tabs>
      <div class="toolbar">
        <el-button type="primary" @click="openBindDialog">
          {{ relationTab === 'doctor' ? '绑定医生与老人' : '绑定家属与老人' }}
        </el-button>
        <div class="spacer"></div>
        <el-button @click="loadRelations">刷新</el-button>
      </div>
      <el-table :data="relations" v-loading="relationLoading" stripe>
        <template v-if="relationTab === 'doctor'">
          <el-table-column prop="doctorId" label="医生ID" width="90" />
          <el-table-column prop="doctorName" label="医生姓名" min-width="110" />
          <el-table-column prop="elderlyId" label="老人ID" width="90" />
          <el-table-column prop="elderName" label="老人姓名" min-width="110" />
        </template>
        <template v-else>
          <el-table-column prop="familyId" label="家属ID" width="90" />
          <el-table-column prop="familyName" label="家属姓名" min-width="110" />
          <el-table-column prop="elderlyId" label="老人ID" width="90" />
          <el-table-column prop="elderName" label="老人姓名" min-width="110" />
        </template>
        <el-table-column label="绑定时间" min-width="150">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button size="small" type="danger" @click="unbind(row)">解绑</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pagination">
        <el-pagination
          v-model:current-page="relationPager.page"
          v-model:page-size="relationPager.size"
          :total="relationPager.total"
          layout="total, prev, pager, next"
          @current-change="loadRelations"
        />
      </div>
    </div>

    <!-- 新增/编辑账号弹窗 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="460px">
      <el-form :model="accountForm" label-width="90px">
        <el-form-item v-if="!editingId" label="用户名">
          <el-input v-model="accountForm.username" />
        </el-form-item>
        <el-form-item v-if="!editingId" label="初始密码">
          <el-input v-model="accountForm.password" type="password" show-password placeholder="6～32位" />
        </el-form-item>
        <el-form-item v-if="!editingId && mode === 'users'" label="角色">
          <el-radio-group v-model="accountForm.role">
            <el-radio-button value="ELDER">老人</el-radio-button>
            <el-radio-button value="FAMILY">家属</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="真实姓名">
          <el-input v-model="accountForm.realName" maxlength="32" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="accountForm.phone" maxlength="11" :placeholder="editingId ? '不换号请留空' : '请输入11位手机号'" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveAccount">保存</el-button>
      </template>
    </el-dialog>

    <!-- 解绑确认（二次确认） -->
    <el-dialog v-model="unbindVisible" title="确认解绑" width="420px">
      <p>解绑后将立即撤销该账号对老人的访问权限，历史业务数据保留，是否继续？</p>
      <template #footer>
        <el-button @click="unbindVisible = false">取消</el-button>
        <el-button type="danger" :loading="unbinding" @click="confirmUnbind">确认解绑</el-button>
      </template>
    </el-dialog>

    <!-- 绑定关系弹窗 -->
    <el-dialog v-model="bindVisible" :title="relationTab === 'doctor' ? '绑定医患关系' : '绑定家属关系'" width="460px">
      <el-form label-width="90px">
        <el-form-item :label="relationTab === 'doctor' ? '医生' : '家属'">
          <el-select v-model="bindForm.accountId" filterable placeholder="请选择" style="width: 100%">
            <el-option
              v-for="item in accountOptions"
              :key="item.id"
              :label="`${item.realName}（${item.username}，ID:${item.id}）`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="老人">
          <el-select v-model="bindForm.elderlyId" filterable placeholder="请选择老人" style="width: 100%">
            <el-option
              v-for="item in elderOptions"
              :key="item.id"
              :label="`${item.realName}（${item.username}，ID:${item.id}）`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="binding" @click="saveBind">确认绑定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchOptions } from '../../utils/elders'
import { buildQuery, request } from '../../api/request'
import { fmtTime, roleLabel } from '../../utils/format'

const props = defineProps({ mode: { type: String, default: 'users' } })

const loading = ref(false)
const rows = ref([])
const pager = reactive({ page: 1, size: 10, total: 0 })
const filters = reactive({ role: '', status: '', keyword: '' })
const dialogVisible = ref(false)
const editingId = ref(null)
const saving = ref(false)
const accountForm = reactive({ username: '', password: '', role: 'ELDER', realName: '', phone: '' })

const relationTab = ref('doctor')
const relationLoading = ref(false)
const relations = ref([])
const relationPager = reactive({ page: 1, size: 10, total: 0 })
const bindVisible = ref(false)
const binding = ref(false)
const bindForm = reactive({ accountId: null, elderlyId: null })
const accountOptions = ref([])
const elderOptions = ref([])
const unbindVisible = ref(false)
const unbinding = ref(false)
const pendingUnbind = ref(null)

const title = computed(() => {
  if (props.mode === 'users') return '用户账号管理'
  if (props.mode === 'doctors') return '医生账号管理'
  return '医患与家属关系绑定'
})
const subtitle = computed(() => {
  if (props.mode === 'users') return '管理老人与家属账号，支持启用/禁用、资料维护与初始密码重置'
  if (props.mode === 'doctors') return '医生账号仅可由管理员创建，不开放自助注册'
  return '解绑立即撤销访问权限；历史记录与报告保留但不删除'
})
const dialogTitle = computed(() => {
  if (editingId.value) return '编辑账号'
  return props.mode === 'users' ? '新增老人 / 家属账号' : '新增医生账号'
})

function basePath() {
  return props.mode === 'doctors' ? '/user/admin/doctors' : '/user/admin/users'
}

async function loadList(page = 1) {
  if (props.mode === 'relations') {
    loadRelations()
    return
  }
  loading.value = true
  pager.page = page
  try {
    const params = { page: pager.page, size: pager.size, status: filters.status, keyword: filters.keyword }
    if (props.mode === 'users') params.role = filters.role
    const data = await request(`${basePath()}${buildQuery(params)}`)
    rows.value = data.items || data.records || []
    pager.total = data.total || 0
  } catch (err) {
    ElMessage.error(err.message || '加载失败')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(accountForm, {
    username: '',
    password: '',
    role: props.mode === 'users' ? 'ELDER' : 'DOCTOR',
    realName: '',
    phone: '',
  })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(accountForm, {
    username: row.username,
    password: '',
    role: row.role,
    realName: row.realName,
    phone: '',
  })
  dialogVisible.value = true
}

async function saveAccount() {
  if (!accountForm.realName.trim()) {
    ElMessage.warning('请填写真实姓名')
    return
  }
  if ((!editingId.value || accountForm.phone.trim()) && !/^1\d{10}$/.test(accountForm.phone.trim())) {
    ElMessage.warning('请输入11位手机号')
    return
  }
  if (!editingId.value) {
    if (!accountForm.username.trim()) {
      ElMessage.warning('请填写用户名')
      return
    }
    if (!accountForm.password || accountForm.password.length < 6) {
      ElMessage.warning('初始密码至少6位')
      return
    }
  }
  saving.value = true
  try {
    if (editingId.value) {
      await request(`${basePath()}/${editingId.value}`, {
        method: 'PUT',
        body: { realName: accountForm.realName.trim(), phone: accountForm.phone.trim() || undefined },
      })
      ElMessage.success('资料已更新')
    } else {
      const body = {
        username: accountForm.username.trim(),
        password: accountForm.password,
        realName: accountForm.realName.trim(),
        phone: accountForm.phone.trim(),
      }
      if (props.mode === 'users') body.role = accountForm.role
      await request(basePath(), { method: 'POST', body })
      ElMessage.success('账号已创建')
    }
    dialogVisible.value = false
    loadList(editingId.value ? pager.page : 1)
  } catch (err) {
    ElMessage.error(err.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const target = row.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  try {
    await ElMessageBox.confirm(
      target === 'DISABLED'
        ? `禁用后，账号 ${row.username} 的现有登录令牌将立即失效，确认禁用？`
        : `确认启用账号 ${row.username}？`,
      target === 'DISABLED' ? '禁用账号' : '启用账号',
      { type: 'warning', confirmButtonText: '确认', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await request(`${basePath()}/${row.id}/status`, { method: 'PUT', body: { status: target } })
    ElMessage.success(target === 'DISABLED' ? '账号已禁用' : '账号已启用')
    loadList(pager.page)
  } catch (err) {
    ElMessage.error(err.message || '操作失败')
  }
}

async function resetPassword(row) {
  try {
    await ElMessageBox.confirm(
      `确认将账号 ${row.username} 的密码重置为默认密码 123456？重置后该账号现有登录将失效，且首次登录须改密。`,
      '重置密码',
      { type: 'warning', confirmButtonText: '确认重置', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await request(`${basePath()}/${row.id}/password`, { method: 'PUT' })
    ElMessage.success('密码已重置为 123456，并标记首次登录须改密')
    loadList(pager.page)
  } catch (err) {
    ElMessage.error(err.message || '重置失败')
  }
}

function relationsPath() {
  return relationTab.value === 'doctor' ? '/user/admin/relations' : '/user/admin/family-relations'
}

async function loadRelations() {
  relationLoading.value = true
  try {
    const data = await request(`${relationsPath()}${buildQuery({
      page: relationPager.page, size: relationPager.size,
    })}`)
    relations.value = data.items || data.records || []
    relationPager.total = data.total || 0
  } catch (err) {
    ElMessage.error(err.message || '加载关系失败')
  } finally {
    relationLoading.value = false
  }
}

async function loadRelationOptions() {
  relationPager.page = 1
  loadRelations()
  try {
    const tab = relationTab.value
    const [elders, accounts] = await Promise.all([
      fetchOptions('/user/admin/users?role=ELDER'),
      fetchOptions(tab === 'doctor' ? '/user/admin/doctors' : '/user/admin/users?role=FAMILY'),
    ])
    if (tab !== relationTab.value) return
    elderOptions.value = elders
    accountOptions.value = accounts
  } catch (err) {
    ElMessage.error(err.message || '加载选项失败')
  }
}

function openBindDialog() {
  bindForm.accountId = null
  bindForm.elderlyId = null
  bindVisible.value = true
}

async function saveBind() {
  if (!bindForm.accountId || !bindForm.elderlyId) {
    ElMessage.warning('请选择账号和老人')
    return
  }
  binding.value = true
  try {
    if (relationTab.value === 'doctor') {
      await request('/user/admin/relations', {
        method: 'POST',
        body: { doctorId: bindForm.accountId, elderlyId: bindForm.elderlyId },
      })
    } else {
      await request('/user/admin/family-relations', {
        method: 'POST',
        body: { familyId: bindForm.accountId, elderlyId: bindForm.elderlyId },
      })
    }
    ElMessage.success('绑定成功')
    bindVisible.value = false
    loadRelations()
  } catch (err) {
    ElMessage.error(err.message || '绑定失败')
  } finally {
    binding.value = false
  }
}

function unbind(row) {
  pendingUnbind.value = row
  unbindVisible.value = true
}

async function confirmUnbind() {
  const row = pendingUnbind.value
  if (!row) return
  unbinding.value = true
  try {
    if (relationTab.value === 'doctor') {
      await request(`/user/admin/relations${buildQuery({ doctorId: row.doctorId, elderlyId: row.elderlyId })}`, {
        method: 'DELETE',
      })
    } else {
      await request(`/user/admin/family-relations${buildQuery({ familyId: row.familyId, elderlyId: row.elderlyId })}`, {
        method: 'DELETE',
      })
    }
    ElMessage.success('已解绑，相关访问权限已立即撤销')
    unbindVisible.value = false
    loadRelations()
  } catch (err) {
    ElMessage.error(err.message || '解绑失败')
  } finally {
    unbinding.value = false
  }
}

watch(() => props.mode, () => {
  filters.role = ''
  filters.status = ''
  filters.keyword = ''
  if (props.mode === 'relations') {
    loadRelationOptions()
  } else {
    loadList(1)
  }
})

onMounted(() => {
  if (props.mode === 'relations') loadRelationOptions()
  else loadList(1)
})
</script>
