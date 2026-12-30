import { createApp } from 'vue'
import {
  ElAlert, ElButton, ElCheckbox, ElCheckboxGroup, ElDatePicker, ElDescriptions,
  ElDescriptionsItem, ElDialog, ElDrawer, ElForm, ElFormItem, ElImage, ElInput,
  ElInputNumber, ElOption, ElPagination, ElRadioButton, ElRadioGroup, ElSelect,
  ElSkeleton, ElTabPane, ElTable, ElTableColumn, ElTabs,
  ElLoading,
} from 'element-plus'
import 'element-plus/dist/index.css'
import App from './App.vue'
import router from './router'
import './style.css'

const app = createApp(App)
const components = [
  ElAlert, ElButton, ElCheckbox, ElCheckboxGroup, ElDatePicker, ElDescriptions,
  ElDescriptionsItem, ElDialog, ElDrawer, ElForm, ElFormItem, ElImage, ElInput,
  ElInputNumber, ElOption, ElPagination, ElRadioButton, ElRadioGroup, ElSelect,
  ElSkeleton, ElTabPane, ElTable, ElTableColumn, ElTabs,
]
for (const component of components) app.component(component.name, component)
app.use(ElLoading)
app.use(router)
app.mount('#app')
