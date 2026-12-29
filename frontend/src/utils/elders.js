import { request } from '../api/request'
import { session } from '../store'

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
    const data = await request('/user/doctor/elders?size=100')
    const items = data?.items || data?.records || []
    return items.map((item) => ({ id: item.elderlyId ?? item.elderId, name: item.elderName }))
  }
  return []
}
