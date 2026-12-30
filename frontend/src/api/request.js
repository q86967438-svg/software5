import { session } from '../store.js'

let pendingRefresh

function refreshSession(generation) {
  if (pendingRefresh?.generation === generation) return pendingRefresh.promise
  const promise = fetch('/api/user/auth/refresh', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ refreshToken: session.refreshToken }),
  }).then(async (res) => {
    const body = await res.json().catch(() => null)
    if (generation !== session.generation) throw new Error('登录状态已变更')
    if (!res.ok || body?.code !== 0 || !body.data?.accessToken) {
      if ([400, 401, 403].includes(res.status)) expireSession()
      throw new Error(body?.message || '登录刷新失败')
    }
    session.setAuth(body.data, { refresh: true })
  }).finally(() => {
    if (pendingRefresh?.promise === promise) pendingRefresh = undefined
  })
  pendingRefresh = { generation, promise }
  return promise
}

function expireSession() {
  session.clear()
  window.dispatchEvent(new CustomEvent('auth-expired'))
}

function prepareOptions(options = {}) {
  const headers = { ...(options.headers || {}) }
  const prepared = { ...options, headers }
  if (session.accessToken) {
    headers.Authorization = `Bearer ${session.accessToken}`
  }
  if (prepared.body !== undefined && prepared.body !== null
      && !(prepared.body instanceof FormData) && typeof prepared.body !== 'string') {
    headers['Content-Type'] = 'application/json'
    prepared.body = JSON.stringify(prepared.body)
  }
  return prepared
}

async function fetchWithAuth(path, options) {
  const { generation, accessToken } = session
  const send = () => fetch('/api' + path, prepareOptions(options))
  const response = await send()
  if (['/user/auth/login', '/user/auth/register', '/user/auth/refresh'].includes(path)) return response
  if (generation !== session.generation) throw new Error('登录状态已变更')
  if (response.status !== 401) return response
  if (accessToken === session.accessToken) {
    if (!session.refreshToken) {
      expireSession()
      return response
    }
    await refreshSession(generation)
  }
  if (generation !== session.generation) throw new Error('登录状态已变更')
  const retry = await send()
  if (generation !== session.generation) throw new Error('登录状态已变更')
  if (retry.status === 401) expireSession()
  return retry
}

export async function request(path, options = {}) {
  const res = await fetchWithAuth(path, options)
  const body = await res.json().catch(() => null)
  if (!res.ok || body?.code !== 0) {
    const error = new Error(body?.message || (res.status === 502 ? '后端服务暂不可用' : '请求失败'))
    error.status = res.status
    error.code = body?.code
    throw error
  }
  return body.data
}

export async function requestBlob(path) {
  const res = await fetchWithAuth(path, { method: 'GET' })
  if (!res.ok) {
    let message = '附件加载失败'
    try {
      const body = await res.json()
      message = body?.message || message
    } catch {
      // ignore
    }
    const error = new Error(message)
    error.status = res.status
    throw error
  }
  return res.blob()
}

export function uploadFile(path, file) {
  const form = new FormData()
  form.append('file', file)
  return request(path, { method: 'POST', body: form })
}

export function buildQuery(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '') return
    if (Array.isArray(value)) {
      if (value.length) search.append(key, value.join(','))
    } else {
      search.append(key, String(value))
    }
  })
  const text = search.toString()
  return text ? `?${text}` : ''
}
