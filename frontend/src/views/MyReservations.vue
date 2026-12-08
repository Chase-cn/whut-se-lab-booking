<template>
  <div v-loading="loading">
    <div class="page-head">
      <div>
        <h2 class="page-title">我的预约</h2>
        <div class="page-sub">查看预约状态，按时签到或提前取消（取消需提前 60 分钟）</div>
      </div>
      <el-button @click="$router.push('/devices')">去预约设备</el-button>
    </div>

    <el-tabs v-model="status" @tab-change="load(1)">
      <el-tab-pane label="全部" name=""/>
      <el-tab-pane label="待审批" name="pending"/>
      <el-tab-pane label="已通过" name="approved"/>
      <el-tab-pane label="使用中" name="checked_in"/>
      <el-tab-pane label="已完成" name="completed"/>
      <el-tab-pane label="已取消" name="cancelled"/>
      <el-tab-pane label="违约" name="no_show"/>
    </el-tabs>

    <div v-if="list.length" class="res-list">
      <el-card v-for="r in list" :key="r.id" shadow="never" class="card res-card">
        <div class="res-main">
          <div>
            <div class="res-title">
              {{ r.deviceName }}
              <el-tag size="small" :type="tagType(r.status)" effect="light" style="margin-left:8px">{{ statusText(r.status) }}</el-tag>
              <el-tag v-if="r.source === 'waitlist'" size="small" type="warning" effect="plain" style="margin-left:6px">候补补位</el-tag>
            </div>
            <div class="res-sub">
              编号 {{ r.code }} · {{ r.bookDate }} {{ r.startTime }}–{{ r.endTime }} · {{ r.attendees }} 人
            </div>
            <div class="res-purpose">用途：{{ r.purpose || '—' }}</div>
            <div v-if="r.reviewComment" class="res-purpose">审批意见：{{ r.reviewComment }}</div>
          </div>
          <div class="res-actions">
            <el-button size="small" @click="openTimeline(r)">进度</el-button>
            <el-button v-if="r.status === 'pending'" size="small" @click="cancel(r)">撤销</el-button>
            <el-button v-if="r.status === 'approved'" type="primary" size="small" @click="checkIn(r)">签到</el-button>
            <el-button v-if="r.status === 'approved'" size="small" @click="cancel(r)">取消</el-button>
            <el-button v-if="r.status === 'checked_in'" type="success" size="small" @click="complete(r)">结束使用</el-button>
            <el-button v-if="r.status === 'no_show'" type="danger" size="small" @click="appeal(r)">申诉</el-button>
            <el-button v-if="['completed', 'cancelled', 'no_show'].includes(r.status)" size="small" @click="rebook(r)">再来一单</el-button>
          </div>
        </div>
      </el-card>
    </div>
    <div v-else class="card empty">暂无该状态下的预约记录</div>

    <div style="display:flex;justify-content:center;margin-top:18px">
      <el-pagination v-model:current-page="page" :page-size="size" :total="total"
                     layout="prev, pager, next" background @current-change="load()"/>
    </div>

    <el-drawer v-model="timelineVisible" size="420px" :title="`预约进度 · ${timelineTitle}`">
      <div v-loading="timelineLoading">
        <el-timeline v-if="timeline.length">
          <el-timeline-item v-for="(t, i) in timeline" :key="i" :timestamp="t.time"
                            :type="eventType(t.type)" placement="top">
            <div class="tl-title">{{ t.title }}</div>
            <div class="tl-detail">
              <span v-if="t.actor">操作人：{{ t.actor }}</span>
              <span v-if="t.detail" style="margin-left:8px">{{ t.detail }}</span>
            </div>
          </el-timeline-item>
        </el-timeline>
        <el-empty v-else description="暂无过程记录"/>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import {onMounted, ref, watch} from 'vue'
import {useRouter} from 'vue-router'
import {ElMessage, ElMessageBox} from 'element-plus'
import http from '../api'

const router = useRouter()

const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 8
const status = ref('')
const loading = ref(false)

const statusText = s => ({
  pending: '待审批', approved: '已通过', checked_in: '使用中',
  completed: '已完成', cancelled: '已取消', no_show: '违约', rejected: '已驳回'
}[s] || s)
const tagType = s => ({
  pending: 'warning', approved: 'primary', checked_in: 'success',
  completed: 'success', cancelled: 'info', no_show: 'danger', rejected: 'danger'
}[s] || 'info')

async function load(p) {
  if (p) page.value = p
  loading.value = true
  try {
    const res = await http.get('/reservations/mine', {params: {page: page.value, size, status: status.value || undefined}})
    list.value = res.data?.records || []
    total.value = res.data?.total || 0
  } finally {
    loading.value = false
  }
}

async function cancel(r) {
  await ElMessageBox.confirm(`确认取消 ${r.bookDate} ${r.startTime}–${r.endTime} 的预约吗？`, '取消预约', {type: 'warning'})
  await http.post(`/reservations/${r.id}/cancel`, {reason: '用户主动取消'})
  ElMessage.success('已取消')
  load()
}

async function checkIn(r) {
  await http.post(`/reservations/${r.id}/checkin`)
  ElMessage.success('签到成功，开始使用')
  load()
}

async function complete(r) {
  await http.post(`/reservations/${r.id}/complete`)
  ElMessage.success('已结束使用')
  load()
}

async function rebook(r) {
  router.push(`/devices/${r.deviceId}`)
}

async function appeal(r) {
  const {value} = await ElMessageBox.prompt(
    '请说明未能按时签到/使用的原因（如临时课程冲突、设备故障等），管理员将据此判断是否撤销违约记录并恢复信用分。',
    '提交违约申诉',
    {inputType: 'textarea', inputPlaceholder: '例如：当天实验课临时延长，未能赶到实验室', inputValidator: v => (v && v.trim().length >= 5) || '请填写至少 5 个字的申诉理由'}
  )
  await http.post(`/appeals/reservations/${r.id}`, {reason: value.trim()})
  ElMessage.success('申诉已提交，请等待管理员处理')
  load()
}

// ---------- 时间线 ----------
const timelineVisible = ref(false)
const timelineLoading = ref(false)
const timeline = ref([])
const timelineTitle = ref('')

function eventType(t) {
  return ({created: 'primary', approved: 'success', rejected: 'danger', checkin: 'primary',
    completed: 'success', cancelled: 'info', no_show: 'danger', appeal: 'warning', remind: 'warning'}[t] || 'info')
}

async function openTimeline(r) {
  timelineVisible.value = true
  timelineTitle.value = r.code
  timelineLoading.value = true
  try {
    const res = await http.get(`/reservations/${r.id}/timeline`)
    timeline.value = res.data || []
  } finally {
    timelineLoading.value = false
  }
}

watch(status, () => load(1))
onMounted(() => load())
</script>

<style scoped>
.res-list { display: flex; flex-direction: column; gap: 12px; }
.res-card { padding: 4px 6px; }
.res-main { display: flex; justify-content: space-between; align-items: center; gap: 16px; }
.res-title { font-size: 15px; font-weight: 650; color: #17263d; }
.res-sub { font-size: 12px; color: #8595aa; margin-top: 6px; }
.res-purpose { font-size: 12px; color: #5a6b82; margin-top: 6px; }
.res-actions { display: flex; gap: 8px; flex: none; flex-wrap: wrap; justify-content: flex-end; max-width: 320px; }
.tl-title { font-size: 13px; font-weight: 600; color: #17263d; }
.tl-detail { font-size: 12px; color: #7a8ba3; margin-top: 4px; }
</style>
