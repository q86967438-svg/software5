import { reactive } from 'vue'

function readUser() {
  try {
    return JSON.parse(sessionStorage.getItem('user') || 'null')
  } catch {
    return null
  }
}

export const session = reactive({
  accessToken: sessionStorage.getItem('accessToken') || '',
  refreshToken: sessionStorage.getItem('refreshToken') || '',
  user: readUser(),
  generation: 0,
  setAuth(data, { refresh = false } = {}) {
    if (!refresh) this.generation++
    this.accessToken = data.accessToken
    this.refreshToken = data.refreshToken
    const nextUser = {
      ...(data.user || {}),
      mustChangePassword: !!data.mustChangePassword,
    }
    this.user = nextUser
    sessionStorage.setItem('accessToken', this.accessToken)
    sessionStorage.setItem('refreshToken', this.refreshToken)
    sessionStorage.setItem('user', JSON.stringify(nextUser))
  },
  setMe(me) {
    this.user = { ...(this.user || {}), ...me, mustChangePassword: !!me.mustChangePassword }
    sessionStorage.setItem('user', JSON.stringify(this.user))
  },
  clear() {
    this.generation++
    this.accessToken = ''
    this.refreshToken = ''
    this.user = null
    sessionStorage.removeItem('accessToken')
    sessionStorage.removeItem('refreshToken')
    sessionStorage.removeItem('user')
  },
})

export const ROLE_LABEL = {
  ELDER: '老人',
  FAMILY: '家属',
  DOCTOR: '医生',
  ADMIN: '管理员',
}
