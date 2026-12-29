<template>
  <div class="elder-picker">
    <span class="elder-picker-label">当前老人</span>
    <el-select
      v-if="session.user?.role !== 'ELDER'"
      :model-value="modelValue"
      placeholder="请选择老人"
      style="min-width: 190px"
      :loading="loading"
      @update:model-value="handleChange"
    >
      <el-option v-for="item in elders" :key="item.id" :label="item.name" :value="item.id" />
    </el-select>
    <span v-else class="elder-picker-name">{{ elders[0]?.name || session.user?.realName }}</span>
    <span v-if="!loading && !elders.length && session.user?.role !== 'ELDER'" class="muted">
      暂无绑定老人
    </span>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { session } from '../store'
import { fetchElders } from '../utils/elders'

const props = defineProps({
  modelValue: { type: [Number, String, null], default: null },
})
const emit = defineEmits(['update:modelValue'])
const elders = ref([])
const loading = ref(false)

function handleChange(value) {
  emit('update:modelValue', value)
}

async function load() {
  loading.value = true
  try {
    elders.value = await fetchElders()
    const exists = elders.value.some((item) => item.id === props.modelValue)
    if (!exists && elders.value.length) {
      emit('update:modelValue', elders.value[0].id)
    }
  } catch {
    elders.value = []
  } finally {
    loading.value = false
  }
}

onMounted(load)
watch(() => session.user?.id, load)
</script>
