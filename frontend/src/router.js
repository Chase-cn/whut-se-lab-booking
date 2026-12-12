import {createRouter, createWebHashHistory} from 'vue-router'
import {
  Bell, ChatDotSquare, DataAnalysis, Document, Grid, List, Monitor, Postcard, Tickets, Tools, User, Warning
} from '@element-plus/icons-vue'
import {useAuthStore} from './store'

const DEVICE_ADMIN = 'DEVICE_ADMIN'
const SYS_ADMIN = 'SYS_ADMIN'
const STUDENT = 'STUDENT'
const ANY_ADMIN = [DEVICE_ADMIN, SYS_ADMIN]

/**
 * 侧边栏菜单：按角色分两组。
 * 学生区只有 STUDENT 可见；管理台需要 DEVICE_ADMIN 或 SYS_ADMIN，
 * 其中用户与角色、策略、审计仅 SYS_ADMIN 可见。
 */
export const menuGroups = [
  {
    title: '实验室',
    roles: [STUDENT],
    items: [
      {path: '/devices', name: 'devices', title: '设备发现', icon: Grid, roles: [STUDENT]},
      {path: '/my', name: 'my', title: '我的预约', icon: Tickets, roles: [STUDENT]},
      {path: '/notifications', name: 'notifications', title: '通知中心', icon: Bell, roles: [STUDENT]}
    ]
  },
  {
    title: '管理台',
    roles: ANY_ADMIN,
    items: [
      {path: '/admin/dashboard', name: 'admin-dashboard', title: '统计概览', icon: DataAnalysis, roles: ANY_ADMIN},
      {path: '/admin/approvals', name: 'admin-approvals', title: '预约审批', icon: Postcard, roles: ANY_ADMIN},
      {path: '/admin/devices', name: 'admin-devices', title: '设备台账', icon: Monitor, roles: ANY_ADMIN},
      {path: '/admin/repairs', name: 'admin-repairs', title: '报修管理', icon: Tools, roles: ANY_ADMIN},
      {path: '/admin/maintenance', name: 'admin-maintenance', title: '维护计划', icon: Warning, roles: ANY_ADMIN},
      {path: '/admin/appeals', name: 'admin-appeals', title: '违约申诉', icon: ChatDotSquare, roles: ANY_ADMIN},
      {path: '/admin/users', name: 'admin-users', title: '用户与角色', icon: User, roles: [SYS_ADMIN]},
      {path: '/admin/policies', name: 'admin-policies', title: '策略配置', icon: Document, roles: [SYS_ADMIN]},
      {path: '/admin/audit', name: 'admin-audit', title: '审计日志', icon: List, roles: [SYS_ADMIN]}
    ]
  }
]

const routes = [
  {path: '/login', name: 'login', component: () => import('./views/Login.vue'), meta: {public: true}},
  {
    path: '/',
    component: () => import('./layout/AppLayout.vue'),
    children: [
      {path: '', name: 'home', redirect: () => '/devices'},
      {
        path: 'devices', name: 'devices', component: () => import('./views/Devices.vue'),
        meta: {title: '设备发现', group: '实验室', roles: [STUDENT]}
      },
      {
        path: 'devices/:id', name: 'device-detail', component: () => import('./views/DeviceDetail.vue'),
        meta: {title: '设备详情与预约', group: '实验室', roles: [STUDENT]}
      },
      {
        path: 'my', name: 'my', component: () => import('./views/MyReservations.vue'),
        meta: {title: '我的预约', group: '实验室', roles: [STUDENT]}
      },
      {
        path: 'notifications', name: 'notifications', component: () => import('./views/Notifications.vue'),
        meta: {title: '通知中心', group: '实验室', roles: [STUDENT]}
      },
      {
        path: 'admin/dashboard', name: 'admin-dashboard', component: () => import('./views/admin/Dashboard.vue'),
        meta: {title: '统计概览', group: '管理台', roles: ANY_ADMIN}
      },
      {
        path: 'admin/approvals', name: 'admin-approvals', component: () => import('./views/admin/Approvals.vue'),
        meta: {title: '预约审批', group: '管理台', roles: ANY_ADMIN}
      },
      {
        path: 'admin/devices', name: 'admin-devices', component: () => import('./views/admin/Devices.vue'),
        meta: {title: '设备台账', group: '管理台', roles: ANY_ADMIN}
      },
      {
        path: 'admin/repairs', name: 'admin-repairs', component: () => import('./views/admin/Repairs.vue'),
        meta: {title: '报修管理', group: '管理台', roles: ANY_ADMIN}
      },
      {
        path: 'admin/maintenance', name: 'admin-maintenance', component: () => import('./views/admin/Maintenance.vue'),
        meta: {title: '维护计划', group: '管理台', roles: ANY_ADMIN}
      },
      {
        path: 'admin/appeals', name: 'admin-appeals', component: () => import('./views/admin/Appeals.vue'),
        meta: {title: '违约申诉', group: '管理台', roles: ANY_ADMIN}
      },
      {
        path: 'admin/users', name: 'admin-users', component: () => import('./views/admin/Users.vue'),
        meta: {title: '用户与角色', group: '管理台', roles: [SYS_ADMIN]}
      },
      {
        path: 'admin/policies', name: 'admin-policies', component: () => import('./views/admin/Policies.vue'),
        meta: {title: '策略配置', group: '管理台', roles: [SYS_ADMIN]}
      },
      {
        path: 'admin/audit', name: 'admin-audit', component: () => import('./views/admin/Audit.vue'),
        meta: {title: '审计日志', group: '管理台', roles: [SYS_ADMIN]}
      }
    ]
  },
  {path: '/:pathMatch(.*)*', redirect: '/'}
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

router.beforeEach(to => {
  const auth = useAuthStore()
  if (!to.meta.public && !auth.token) {
    return {name: 'login', query: {redirect: to.fullPath}}
  }
  if (to.path === '/') {
    return auth.homePath
  }
  const roles = to.meta.roles
  if (roles && !roles.some(r => auth.hasRole(r))) {
    return auth.homePath
  }
  return true
})

export default router
