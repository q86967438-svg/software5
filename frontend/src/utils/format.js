export const INDICATORS = {
  BLOOD_PRESSURE: {
    name: '血压',
    unit: 'mmHg',
    components: [
      { key: 'SYSTOLIC', name: '收缩压' },
      { key: 'DIASTOLIC', name: '舒张压' },
    ],
  },
  BLOOD_GLUCOSE: { name: '血糖', unit: 'mmol/L', components: [{ key: 'SINGLE', name: '血糖' }] },
  HEART_RATE: { name: '心率', unit: '次/分', components: [{ key: 'SINGLE', name: '心率' }] },
  WEIGHT: { name: '体重', unit: 'kg', components: [{ key: 'SINGLE', name: '体重' }] },
  SPO2: { name: '血氧', unit: '%', components: [{ key: 'SINGLE', name: '血氧' }] },
}

export const INDICATOR_OPTIONS = Object.entries(INDICATORS).map(([value, meta]) => ({
  value,
  label: meta.name,
}))

export function fmtTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

export function fmtDate(value) {
  if (!value) return '—'
  return String(value).slice(0, 10)
}

export function fmtNumber(value, suffix = '') {
  if (value === null || value === undefined || value === '') return '无数据'
  return `${value}${suffix}`
}

export function componentLabel(component) {
  return {
    SYSTOLIC: '收缩压',
    DIASTOLIC: '舒张压',
    SINGLE: '单值',
  }[component] || component
}

export function componentsText(value) {
  if (Array.isArray(value)) {
    return value.length ? value.map(componentLabel).join('、') : '—'
  }
  if (typeof value === 'string' && value.trim()) {
    return value.split(',').map(componentLabel).join('、')
  }
  return '—'
}

export function indicatorName(type) {
  return INDICATORS[type]?.name || type
}

export function recordValueText(record) {
  if (!record) return '—'
  if (record.indicatorType === 'BLOOD_PRESSURE') {
    return `${record.systolic ?? '—'} / ${record.diastolic ?? '—'} ${record.unit || 'mmHg'}`
  }
  return `${record.valueNum ?? '—'} ${record.unit || INDICATORS[record.indicatorType]?.unit || ''}`
}

export function percentText(value) {
  if (value === null || value === undefined) return '—'
  const num = Number(value)
  if (Number.isNaN(num)) return '—'
  return `${(num * 100).toFixed(1)}%`
}

export function changeText(value) {
  if (value === null || value === undefined) return '—'
  const num = Number(value)
  if (Number.isNaN(num)) return '—'
  return `${num > 0 ? '+' : ''}${num.toFixed(1)}%`
}

export function roleLabel(role) {
  return { ELDER: '老人', FAMILY: '家属', DOCTOR: '医生', ADMIN: '管理员' }[role] || role
}

export function sourceLabel(source) {
  return { SELF: '老人自报', FAMILY: '家属代报', DOCTOR: '医生录入', DEVICE: '设备上报' }[source] || source
}

export function alertStatusLabel(status) {
  return { PENDING: '待查看', VIEWED: '已查看', HANDLED: '已处理', IGNORED: '已忽略' }[status] || status
}

export function noticeStatusLabel(status) {
  return { DRAFT: '草稿', PUBLISHED: '已发布', SENT: '已发送', FAILED: '发送失败', PENDING: '推送中' }[status] || status
}

export function msgTypeLabel(type) {
  return { TEXT: '文字', IMAGE: '图片', VOICE: '语音' }[type] || type
}

export function nowInputValue() {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}
