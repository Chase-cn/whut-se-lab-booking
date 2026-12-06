<template>
  <div class="shell">
    <aside class="side">
      <div class="brand">
        <div class="logo">WHUT</div>
        <div>
          <div class="brand-title">共享设备预约</div>
          <div class="brand-sub">Lab Booking System</div>
        </div>
      </div>
      <nav class="menu">
        <template v-for="group in visibleGroups" :key="group.title">
          <div class="menu-group">{{ group.title }}</div>
          <router-link v-for="item in group.items" :key="item.path" :to="item.path"
                       class="menu-item" active-class="active">
            <el-icon><component :is="item.icon"/></el-icon><span>{{ item.title }}</span>
            <el-badge v-if="item.name === 'notifications' && unread > 0" :value="unread" class="dot"/>
          </router-link>
        </template>
      </nav>
      <div class="side-foot">
        <div class="tip">信用体系已启用</div>
        <div class="foot-text">违约将扣信用分，低于阈值暂停预约</div>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <div class="crumbs">{{ crumb }}</div>
        <div class="user">
          <el-tag v-if="auth.isStudent" type="success" effect="plain" size="small">
            信用分 {{ auth.user.creditScore }}
          </el-tag>
          <span class="name">{{ auth.user?.realName }}</span>
          <el-tag v-for="r in roleTags" :key="r.code" size="small" :type="r.type" effect="light">{{ r.name }}</el-tag>
          <el-button link type="danger" @click="logout">退出</el-button>
        </div>
      </header>
      <main class="content">
        <router-view/>
      </main>
    </div>
  </div>
</template>

<script setup>
import {computed, onMounted, ref} from 'vue'
import {useRoute, useRouter} from 'vue-router'
import http from '../api'
import {useAuthStore} from '../store'
import {menuGroups} from '../router'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const unread = ref(0)

const crumb = computed(() => {
  const {group, title} = route.meta
  if (!title) return '实验室共享设备预约'
  return group ? `${group} / ${title}` : title
})

const visibleGroups = computed(() =>
  menuGroups
    .filter(g => g.roles.some(r => auth.hasRole(r)))
    .map(g => ({...g, items: g.items.filter(it => it.roles.some(r => auth.hasRole(r)))}))
    .filter(g => g.items.length)
)

const ROLE_META = {
  STUDENT: {name: '学生', type: 'success'},
  DEVICE_ADMIN: {name: '设备管理员', type: 'warning'},
  SYS_ADMIN: {name: '系统管理员', type: 'danger'}
}
const roleTags = computed(() => (auth.user?.roles || [])
  .filter(code => ROLE_META[code])
  .map(code => ({code, ...ROLE_META[code]})))

function logout() {
  auth.logout()
  router.push('/login')
}

onMounted(async () => {
  try {
    const res = await http.get('/notifications/unread-count')
    unread.value = res.data.count
  } catch (e) {
    /* 非学生角色没有通知接口权限时忽略 */
  }
})
</script>

<style scoped>
.menu-group {
  font-size: 11px;
  letter-spacing: 1px;
  color: #7f8fa8;
  padding: 14px 18px 6px;
}
.menu-group:first-child { padding-top: 4px; }
</style>
