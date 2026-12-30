export async function request(path, options = {}) {
  const res = await fetch('/api' + path, options)
  const body = await res.json().catch(() => null)
  if (!res.ok || body?.code !== 0) {
    throw new Error(body?.message || '后端暂未连接')
  }
  return body.data
}
