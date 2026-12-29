import { session } from '../store'

let refreshPromise = null

async function refreshSession() {
  if (!session.refreshToken) {
    throw new Error('登录已失效')
  }
  if (!refreshPromise) {
    refreshPromise = fetch('/api/user/auth/refresh', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken: session.refreshToken }),
    })
      .then(async (res) => {
        const body = await res.json().catch(() => null)
        if (!res.ok || body?.code !== 0) {
          throw new Error(body?.message || '登录已失效')
        }
        session.setAuth(body.data)
        return body.data
      })
      .finally(() => {
        refreshPromise = null
      })
  }
  return refreshPromise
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

export async function request(path, options = {}, allowRetry = true) {
  const url = '/api' + path
  const res = await fetch(url, prepareOptions(options))
  const body = await res.json().catch(() => null)
  if (res.status === 401 && allowRetry
      && !['/user/auth/login', '/user/auth/register', '/user/auth/refresh'].includes(path)) {
    try {
      await refreshSession()
      return await request(path, options, false)
    } catch (err) {
      expireSession()
      throw new Error(err.message || '登录已失效，请重新登录')
    }
  }
  if (!res.ok || body?.code !== 0) {
    const error = new Error(body?.message || (res.status === 502 ? '后端服务暂不可用' : '请求失败'))
    error.status = res.status
    error.code = body?.code
    throw error
  }
  return body.data
}

export async function requestBlob(path, allowRetry = true) {
  const res = await fetch('/api' + path, prepareOptions({ method: 'GET' }))
  if (res.status === 401 && allowRetry) {
    try {
      await refreshSession()
      return await requestBlob(path, false)
    } catch (err) {
      expireSession()
      throw new Error(err.message || '登录已失效，请重新登录')
    }
  }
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
