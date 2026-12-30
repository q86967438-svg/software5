<template>
  <div>
    <div class="page-head">
      <div>
        <h2>阈值设置</h2>
        <p>按老人个性化设置各指标正常范围；边界值视为正常，阈值变更不重算历史记录与既有预警</p>
      </div>
      <ElderPicker v-model="selectedId" />
    </div>

    <div class="card" v-loading="loading">
      <div class="toolbar">
        <span class="muted">默认阈值以“系统默认”标识；医生保存后成为该老人的个性化阈值</span>
        <div class="spacer"></div>
        <el-button @click="load">刷新</el-button>
      </div>
      <div v-if="!selectedId" class="empty">请选择一位老人</div>
      <div v-else class="threshold-grid">
        <div v-for="group in groups" :key="group.indicatorType" class="threshold-card">
          <div class="threshold-head">
            <div>
              <strong>{{ group.name }}</strong>
              <span class="muted" style="margin-left: 8px">{{ group.unit }}</span>
            </div>
            <span class="tag" :class="group.isPersonal ? 'info' : ''">
              {{ group.isPersonal ? '个性化' : '系统默认' }}
            </span>
          </div>
          <div v-for="item in group.items" :key="item.component" class="threshold-row">
            <span class="threshold-label">{{ componentLabel(item.component) }}</span>
            <el-input-number v-model="item.lowerLimit" :precision="group.scale" :step="group.step" size="small" />
            <span class="muted">至</span>
            <el-input-number v-model="item.upperLimit" :precision="group.scale" :step="group.step" size="small" />
          </div>
          <div class="threshold-actions">
            <el-button type="primary" size="small" :loading="savingType === group.indicatorType" @click="saveGroup(group)">
              保存{{ group.name }}阈值
            </el-button>
            <el-button size="small" :disabled="!group.isPersonal" @click="restoreGroup(group)">
              恢复默认
            </el-button>
          </div>
          <div v-if="group.updatedAt" class="muted" style="margin-top: 8px">
            最近更新：{{ fmtTime(group.updatedAt) }}
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import ElderPicker from '../../components/ElderPicker.vue'
import { request } from '../../api/request'
import {
  INDICATORS, componentLabel, fmtTime,
} from '../../utils/format'

const route = useRoute()
const selectedId = ref(route.query.elderlyId ? Number(route.query.elderlyId) : null)
const loading = ref(false)
const savingType = ref('')
const rawItems = ref([])

const META = {
  BLOOD_PRESSURE: { scale: 0, step: 5 },
  BLOOD_GLUCOSE: { scale: 1, step: 0.1 },
  HEART_RATE: { scale: 0, step: 1 },
  WEIGHT: { scale: 1, step: 0.5 },
  SPO2: { scale: 0, step: 1 },
}

const groups = computed(() => Object.entries(INDICATORS).map(([indicatorType, meta]) => {
  const items = meta.components.map((comp) => {
    const found = rawItems.value.find((row) => row.indicatorType === indicatorType && row.component === comp.key)
    return {
      component: comp.key,
      lowerLimit: found ? Number(found.lowerLimit) : null,
      upperLimit: found ? Number(found.upperLimit) : null,
      isDefault: found ? found.isDefault : true,
      updatedAt: found?.updatedAt,
    }
  })
  const isPersonal = rawItems.value.some((row) => row.indicatorType === indicatorType && !row.isDefault)
  return {
    indicatorType,
    name: meta.name,
    unit: meta.unit,
    scale: META[indicatorType].scale,
    step: META[indicatorType].step,
    isPersonal,
    updatedAt: items.find((item) => item.updatedAt)?.updatedAt,
    items,
  }
}))

async function load() {
  if (!selectedId.value) {
    rawItems.value = []
    return
  }
  loading.value = true
  try {
    rawItems.value = await request(`/health/elders/${selectedId.value}/thresholds`)
  } catch (err) {
    ElMessage.error(err.message || '加载阈值失败')
  } finally {
    loading.value = false
  }
}

async function saveGroup(group) {
  for (const item of group.items) {
    if (item.lowerLimit === null || item.upperLimit === null) {
      ElMessage.warning(`${group.name}阈值不能为空`)
      return
    }
    if (Number(item.lowerLimit) >= Number(item.upperLimit)) {
      ElMessage.warning(`${group.name}的下限必须小于上限`)
      return
    }
  }
  savingType.value = group.indicatorType
  try {
    rawItems.value = await request(`/health/elders/${selectedId.value}/thresholds/${group.indicatorType}`, {
      method: 'PUT',
      body: {
        items: group.items.map((item) => ({
          component: item.component,
          lowerLimit: item.lowerLimit,
          upperLimit: item.upperLimit,
        })),
      },
    })
    ElMessage.success(`${group.name}阈值已保存`)
  } catch (err) {
    ElMessage.error(err.message || '保存失败')
  } finally {
    savingType.value = ''
  }
}

async function restoreGroup(group) {
  try {
    await ElMessageBox.confirm(`确认恢复${group.name}为系统默认阈值？`, '恢复默认', {
      type: 'warning', confirmButtonText: '确认恢复', cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    rawItems.value = await request(`/health/elders/${selectedId.value}/thresholds/${group.indicatorType}`, {
      method: 'DELETE',
    })
    ElMessage.success('已恢复默认阈值')
  } catch (err) {
    ElMessage.error(err.message || '恢复失败')
  }
}

watch(selectedId, (value) => {
  if (value) load()
})
onMounted(() => {
  if (selectedId.value) load()
})
</script>

<style scoped>
.threshold-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(320px, 1fr));
  gap: 16px;
}
.threshold-card {
  border: 1px solid var(--line);
  border-radius: var(--radius);
  padding: 18px;
  background: #fff;
  box-shadow: var(--shadow-sm);
}
.threshold-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.threshold-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}
.threshold-label {
  width: 60px;
  color: var(--muted);
  font-size: var(--small);
}
.threshold-actions {
  margin-top: 12px;
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
</style>
