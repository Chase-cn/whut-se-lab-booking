import axios from 'axios'
import {ElMessage} from 'element-plus'
import {useAuthStore} from './store'

const http = axios.create({baseURL: '/api', timeout: 10000})

http.interceptors.request.use(config => {
  const auth = useAuthStore()
  if (auth.token) {
    config.headers.Authorization = `Bearer ${auth.token}`
  }
  return config
})

http.interceptors.response.use(
  resp => {
    const body = resp.data
    if (body && typeof body.code === 'number' && body.code !== 0) {
      ElMessage.error(body.message || '操作失败')
      if (body.code === 401) {
        useAuthStore().logout()
        location.hash = '#/login'
      }
      return Promise.reject(new Error(body.message))
    }
    return body
  },
  err => {
    const status = err.response?.status
    const msg = err.response?.data?.message || err.message || '网络异常'
    ElMessage.error(msg)
    if (status === 401) {
      useAuthStore().logout()
      location.hash = '#/login'
    }
    return Promise.reject(err)
  }
)

export default http
