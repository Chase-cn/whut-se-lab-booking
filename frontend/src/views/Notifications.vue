<template>
  <div v-loading="loading">
    <div class="page-head">
      <div>
        <h2 class="page-title">通知中心</h2>
        <div class="page-sub">审批结果、候补补位、签到提醒与违约处理通知</div>
      </div>
      <el-button :disabled="unread === 0" @click="markAll">全部标为已读</el-button>
    </div>

    <div v-if="list.length" class="note-list">
      <div v-for="n in list" :key="n.id" class="card note" :class="{unread: !n.isRead}" @click="read(n)">
        <div class="note-badge"><el-icon><BellFilled v-if="!n.isRead"/><Bell v-else/></el-icon></div>
        <div style="flex:1;min-width:0">
          <div class="note-title">
            {{ n.title }}
            <el-tag size="small" effect="plain" :type="typeTag(n.type)">{{ n.type }}</el-tag>
          </div>
          <div class="note-content">{{ n.content }}</div>
          <div class="note-time">{{ fmtTime(n.createdAt) }}</div>
        </div>
        <div v-if="!n.isRead" class="dot-blue"/>
      </div>
    </div>
    <div v-else class="card empty">暂无通知</div>

    <div style="display:flex;justify-content:center;margin-top:18px">
      <el-pagination v-model:current-page="page" :page-size="size" :total="total"
                     layout="prev, pager, next" background @current-change="load()"/>
    </div>
  </div>
</template>

<script setup>
import {onMounted, ref} from 'vue'
import {Bell, BellFilled} from '@element-plus/icons-vue'
import http from '../api'
import {fmtTime} from '../utils/format'

const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 8
const unread = ref(0)
const loading = ref(false)

const typeTag = t => ({review: 'warning', waitlist: 'success', reminder: 'primary', noshow: 'danger'}[t] || 'info')

async function load() {
  loading.value = true
  try {
    const res = await http.get('/notifications', {params: {page: page.value, size}})
    list.value = res.data?.records || []
    total.value = res.data?.total || 0
    unread.value = list.value.filter(n => !n.isRead).length
  } finally {
    loading.value = false
  }
}

async function read(n) {
  if (n.isRead) return
  await http.post(`/notifications/${n.id}/read`)
  n.isRead = true
  unread.value = Math.max(0, unread.value - 1)
}

async function markAll() {
  await http.post('/notifications/read-all')
  list.value.forEach(n => (n.isRead = true))
  unread.value = 0
}

onMounted(load)
</script>

<style scoped>
.note-list { display: flex; flex-direction: column; gap: 10px; }
.note { display: flex; gap: 14px; padding: 16px; align-items: flex-start; cursor: pointer; }
.note.unread { border-color: #c9dbff; background: #fbfdff; }
.note-badge { width: 34px; height: 34px; border-radius: 10px; background: #eef3ff; color: #2f6bff;
  display: flex; align-items: center; justify-content: center; flex: none; }
.note-title { font-size: 14px; font-weight: 600; color: #17263d; display: flex; gap: 8px; align-items: center; }
.note-content { font-size: 13px; color: #5a6b82; margin-top: 6px; line-height: 1.6; }
.note-time { font-size: 12px; color: #a3b0c2; margin-top: 8px; }
.dot-blue { width: 8px; height: 8px; border-radius: 50%; background: #2f6bff; margin-top: 8px; flex: none; }
</style>
