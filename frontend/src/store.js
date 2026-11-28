import {defineStore} from 'pinia'
import {computed, ref} from 'vue'

const DEVICE_ADMIN = 'DEVICE_ADMIN'
const SYS_ADMIN = 'SYS_ADMIN'
const STUDENT = 'STUDENT'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem('lab_token') || '')
  const user = ref(JSON.parse(localStorage.getItem('lab_user') || 'null'))

  // 兼容旧会话：没有 roles 字段时退化为单角色
  const roles = computed(() => {
    const u = user.value
    if (!u) return []
    if (Array.isArray(u.roles) && u.roles.length) return u.roles
    return u.role === 'admin' ? [SYS_ADMIN, DEVICE_ADMIN, STUDENT] : [STUDENT]
  })

  const hasRole = code => roles.value.includes(code)
  const isStudent = computed(() => hasRole(STUDENT))
  const isSysAdmin = computed(() => hasRole(SYS_ADMIN))
  const isAdmin = computed(() => hasRole(DEVICE_ADMIN) || hasRole(SYS_ADMIN))

  /** 登录后的落地页：有学生身份去设备发现，否则直接进管理台 */
  const homePath = computed(() => {
    if (user.value?.homePath) return user.value.homePath
    return isStudent.value ? '/devices' : '/admin/dashboard'
  })

  function setLogin(data) {
    token.value = data.token
    user.value = data.user
    localStorage.setItem('lab_token', data.token)
    localStorage.setItem('lab_user', JSON.stringify(data.user))
  }

  function logout() {
    token.value = ''
    user.value = null
    localStorage.removeItem('lab_token')
    localStorage.removeItem('lab_user')
  }

  return {token, user, roles, hasRole, isStudent, isAdmin, isSysAdmin, homePath, setLogin, logout}
})
