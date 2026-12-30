import { request } from '../api/request.js'
import { session } from '../store.js'

export async function fetchOptions(path) {
  const rows = []
  const separator = path.includes('?') ? '&' : '?'
  for (let page = 1; ; page++) {
    const data = await request(`${path}${separator}size=100&page=${page}`)
    const items = data.items || data.records || []
    rows.push(...items)
    if (!items.length || rows.length >= data.total || items.length < 100) return rows
  }
}

export async function fetchElders() {
  const user = session.user
  if (!user) return []
  if (user.role === 'ELDER') {
    return [{ id: user.id, name: user.realName }]
  }
  if (user.role === 'FAMILY') {
    const list = await request('/health/family/elders')
    return (list || []).map((item) => ({ id: item.id, name: item.realName }))
  }
  if (user.role === 'DOCTOR') {
    const items = await fetchOptions('/user/doctor/elders')
    return items.map((item) => ({ id: item.elderlyId ?? item.elderId, name: item.elderName }))
  }
  return []
}
