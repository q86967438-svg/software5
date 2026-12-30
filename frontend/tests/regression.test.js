import test from 'node:test'
import assert from 'node:assert/strict'
import { publishBlocker } from '../src/utils/report.js'

test('建议必须非空、与已保存版本完全一致才允许发布', () => {
  const report = { advice: '建议甲', version: 0 }
  assert.match(publishBlocker(report, '建议乙'), /尚未保存/)
  assert.match(publishBlocker(report, ' '), /填写/)
  assert.match(publishBlocker({ advice: '建议甲' }, '建议甲'), /版本/)
  assert.equal(publishBlocker(report, '建议甲'), '')
})
import { abnormalRate, trendAxis } from '../src/utils/trends.js'

globalThis.sessionStorage = { getItem: () => null, setItem() {}, removeItem() {} }
globalThis.window = new EventTarget()
const { session } = await import('../src/store.js')
const { request, requestBlob } = await import('../src/api/request.js')
const { fetchOptions } = await import('../src/utils/elders.js')
const auth = (token) => ({ accessToken: token, refreshToken: token + '-refresh' })
const response = (status, data) => Response.json({ code: status === 200 ? 0 : status, data }, { status })

test('选择器可取得第二页的第 101 人', async (t) => {
  t.mock.method(globalThis, 'fetch', async (path) => {
    const page = Number(new URL(path, 'https://localhost').searchParams.get('page'))
    const items = page === 1 ? Array.from({ length: 100 }, (_, i) => ({ id: i + 1 })) : [{ id: 101 }]
    return response(200, { items, total: 101 })
  })
  assert.equal((await fetchOptions('/user/admin/users?role=ELDER'))[100].id, 101)
})

test('并发接口和附件请求共用一次刷新，重试业务错误保留登录', async (t) => {
  session.setAuth(auth('old'))
  let refreshes = 0
  t.mock.method(globalThis, 'fetch', async (path, options) => {
    if (path.endsWith('/refresh')) {
      refreshes++
      return response(200, auth('new'))
    }
    if (options.headers.Authorization === 'Bearer old') return response(401)
    return response(path.endsWith('/file') ? 403 : 409)
  })
  await Promise.all([
    assert.rejects(request('/profile'), { status: 409 }),
    assert.rejects(requestBlob('/file'), { status: 403 }),
  ])
  assert.equal(refreshes, 1)
  assert.equal(session.accessToken, 'new')
})

test('刷新期间切换账号，旧响应不能覆盖新登录或重放请求', async (t) => {
  session.setAuth(auth('old'))
  const mock = t.mock.method(globalThis, 'fetch', async (path) => {
    if (!path.endsWith('/refresh')) return response(401)
    session.clear()
    session.setAuth(auth('other'))
    return response(200, auth('stale'))
  })
  await assert.rejects(request('/records'), /登录状态已变更/)
  assert.equal(mock.mock.callCount(), 2)
  assert.equal(session.accessToken, 'other')
})

test('刷新服务暂时不可用时保留会话', async (t) => {
  session.setAuth(auth('old'))
  t.mock.method(globalThis, 'fetch', async (path) => response(path.endsWith('/refresh') ? 503 : 401))
  await assert.rejects(request('/profile'), /刷新失败/)
  assert.equal(session.accessToken, 'old')
})

test('刷新凭据失效时并发请求只通知一次退出', async (t) => {
  session.setAuth(auth('old'))
  let count = 0
  window.addEventListener('auth-expired', () => count++)
  t.mock.method(globalThis, 'fetch', async () => response(401))
  await Promise.allSettled([request('/records'), requestBlob('/file')])
  assert.equal(session.accessToken, '')
  assert.equal(count, 1)
})

test('血压双分量只按一条记录计数，分母取所有页', () => {
  assert.equal(abnormalRate({ detail: { total: 0 } }), null)
  assert.equal(abnormalRate({
    detail: { total: 20, items: [{}] },
    statistics: [{ validCount: 20 }, { validCount: 20 }],
    abnormalRecords: [{ id: 1 }],
  }), 0.05)
})

test('跨年、缺测和同名日期按完整日期排序去重', () => {
  const first = { bucketStart: '2025-01-01', label: '01-01' }
  const last = { bucketStart: '2026-01-01', label: '01-01' }
  const axis = trendAxis([{ points: [last] }, { points: [first, last] }])
  assert.deepEqual(axis.dates, ['2025-01-01', '2026-01-01'])
  assert.deepEqual(axis.labels, ['01-01', '01-01'])
})
