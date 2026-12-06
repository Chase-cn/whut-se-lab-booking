<template>
  <div v-loading="loading">
    <div class="page-head">
      <div>
        <el-button link @click="$router.back()">← 返回设备列表</el-button>
        <h2 class="page-title" style="margin-top:6px">{{ device.name || '设备详情' }}</h2>
        <div class="page-sub">{{ device.code }} · {{ device.category }} · {{ device.location }}</div>
      </div>
      <div style="display:flex;align-items:center;gap:10px">
        <el-button :type="fav ? 'warning' : 'default'" @click="toggleFav">
          <el-icon style="margin-right:4px"><StarFilled v-if="fav"/><Star v-else/></el-icon>
          {{ fav ? '已收藏' : '收藏' }}
        </el-button>
        <el-tag :type="device.status === 'available' ? 'success' : 'info'" size="large" effect="light">
          {{ statusText(device.status) }}
        </el-tag>
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :span="7">
        <el-card shadow="never" class="card" style="margin-bottom:16px">
          <div style="font-size:13px;color:#5a6b82;line-height:1.8">{{ device.description || '暂无描述' }}</div>
          <el-divider style="margin:14px 0"/>
          <div class="rule-row"><span>审批方式</span><b>{{ device.needApproval ? '需管理员审批' : '自动通过' }}</b></div>
          <div class="rule-row"><span>单次最长</span><b>{{ device.maxDurationMin }} 分钟</b></div>
          <div class="rule-row"><span>每日上限</span><b>{{ device.maxPerDay }} 个时段</b></div>
          <div class="rule-row"><span>可提前</span><b>{{ device.advanceDays }} 天预约</b></div>
          <div class="rule-row"><span>容纳人数</span><b>{{ device.capacity }} 人</b></div>
        </el-card>

        <el-card shadow="never" class="card">
          <template #header><span style="font-size:13px;font-weight:600">时段图例</span></template>
          <div class="legend"><i class="lg free"/>可预约</div>
          <div class="legend"><i class="lg selected"/>已选择</div>
          <div class="legend"><i class="lg taken"/>已被预约</div>
          <div class="legend"><i class="lg mine"/>我的预约</div>
          <div style="margin-top:10px;font-size:12px;color:#93a3b8;line-height:1.7">
            每个格子 {{ blockMinutes }} 分钟，只能选择连续时段；
            预约开始前需签到，超时未签到将记为违约并扣除信用分。
          </div>
        </el-card>
      </el-col>

      <el-col :span="17">
        <el-card shadow="never" class="card">
          <template #header>
            <div style="display:flex;justify-content:space-between;align-items:center">
              <span style="font-weight:600;font-size:14px">选择日期与时段</span>
              <el-radio-group v-model="date" size="small" @change="loadSlots">
                <el-radio-button v-for="d in dates" :key="d.value" :value="d.value">{{ d.label }}</el-radio-button>
              </el-radio-group>
            </div>
          </template>

          <div v-if="slots.length" class="slot-grid">
            <div
              v-for="s in slots"
              :key="s.index"
              class="slot"
              :class="{selected: selected.includes(s.index), taken: !s.mine && !s.available, mine: s.mine}"
              @click="toggle(s)">
              <div>{{ s.start }}</div>
              <div style="font-size:11px;opacity:.72">{{ s.end }}</div>
            </div>
          </div>
          <div v-else class="empty">该日期暂无可展示时段</div>

          <el-divider style="margin:18px 0"/>

          <el-form label-width="86px" style="max-width:560px">
            <el-form-item label="已选时段">
              <span style="font-size:13px;color:#2f6bff;font-weight:600">{{ selectionText }}</span>
              <span v-if="selected.length" style="margin-left:8px;font-size:12px;color:#8595aa">
                共 {{ selected.length }} 段 · {{ selected.length * blockMinutes }} 分钟
              </span>
            </el-form-item>
            <el-form-item label="用途说明">
              <el-input v-model="form.purpose" type="textarea" :rows="2" maxlength="120" show-word-limit
                        placeholder="如：毕业设计模型训练，需 GPU 8 小时"/>
            </el-form-item>
            <el-form-item label="使用人数">
              <el-input-number v-model="form.attendees" :min="1" :max="device.capacity || 1"/>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :disabled="!canSubmit" :loading="submitting" @click="submit">提交预约</el-button>
              <el-button :disabled="selected.length === 0 || submitting" @click="joinWaitlist">加入候补队列</el-button>
            </el-form-item>
          </el-form>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import {computed, onMounted, reactive, ref} from 'vue'
import {useRoute, useRouter} from 'vue-router'
import {ElMessage, ElMessageBox} from 'element-plus'
import {Star, StarFilled} from '@element-plus/icons-vue'
import http from '../api'

const route = useRoute()
const router = useRouter()
const device = ref({})
const slots = ref([])
const selected = ref([])
const date = ref('')
const blockMinutes = ref(30)
const loading = ref(false)
const submitting = ref(false)
const fav = ref(false)
const form = reactive({purpose: '', attendees: 1})

const statusText = s => ({available: '可预约', maintenance: '维护中', disabled: '已停用'}[s] || s)

const dates = computed(() => {
  const arr = []
  const names = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']
  for (let i = 0; i < 7; i++) {
    const d = new Date()
    d.setDate(d.getDate() + i)
    const value = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
    arr.push({value, label: i === 0 ? '今天' : i === 1 ? '明天' : names[d.getDay()]})
  }
  return arr
})

const selectionText = computed(() => {
  if (!selected.value.length) return '尚未选择'
  const sorted = [...selected.value].sort((a, b) => a - b)
  const first = slots.value.find(s => s.index === sorted[0])
  const last = slots.value.find(s => s.index === sorted[sorted.length - 1])
  return first && last ? `${first.start} - ${last.end}` : ''
})

const canSubmit = computed(() => selected.value.length > 0 && form.purpose.trim().length >= 2 && !submitting.value)

function toggle(s) {
  if (!s.available || s.mine) return
  const i = selected.value.indexOf(s.index)
  if (i >= 0) {
    selected.value.splice(i, 1)
    return
  }
  const maxBlocks = Math.max(1, Math.floor((device.value.maxDurationMin || 120) / blockMinutes.value))
  const sorted = [...selected.value].sort((a, b) => a - b)
  if (!sorted.length) {
    selected.value = [s.index]
    return
  }
  const contiguous = s.index === sorted[sorted.length - 1] + 1 || s.index === sorted[0] - 1
  if (!contiguous) {
    selected.value = [s.index]
    ElMessage.info('已重新选择：时段需连续')
    return
  }
  if (selected.value.length >= maxBlocks) {
    ElMessage.warning(`单次最长 ${device.value.maxDurationMin} 分钟，最多 ${maxBlocks} 段`)
    return
  }
  selected.value.push(s.index)
}

async function loadDevice() {
  const res = await http.get(`/devices/${route.params.id}`)
  device.value = res.data || {}
}

async function loadFavorite() {
  const res = await http.get('/favorites/ids')
  fav.value = (res.data || []).includes(Number(route.params.id))
}

async function toggleFav() {
  if (fav.value) {
    await http.delete(`/favorites/${route.params.id}`)
    fav.value = false
    ElMessage.success('已取消收藏')
  } else {
    await http.post(`/favorites/${route.params.id}`)
    fav.value = true
    ElMessage.success('已收藏，可在设备列表“只看收藏”中快速找到')
  }
}

async function loadSlots() {
  selected.value = []
  loading.value = true
  try {
    const res = await http.get(`/devices/${route.params.id}/slots`, {params: {date: date.value}})
    slots.value = res.data?.slots || []
    blockMinutes.value = res.data?.blockMinutes || 30
  } finally {
    loading.value = false
  }
}

async function submit() {
  submitting.value = true
  try {
    const res = await http.post('/reservations', {
      deviceId: device.value.id,
      bookDate: date.value,
      blocks: [...selected.value].sort((a, b) => a - b),
      purpose: form.purpose,
      attendees: form.attendees
    })
    const r = res.data
    if (r.status === 'pending') {
      await ElMessageBox.alert(`预约已提交，等待管理员审批。预约编号：${r.code}`, '提交成功')
    } else {
      await ElMessageBox.alert(`预约成功，请按时到设备前签到。预约编号：${r.code}`, '预约成功')
    }
    router.push('/my')
  } finally {
    submitting.value = false
  }
}

async function joinWaitlist() {
  await http.post('/waitlists', {
    deviceId: device.value.id,
    bookDate: date.value,
    blocks: [...selected.value].sort((a, b) => a - b),
    purpose: form.purpose,
    attendees: form.attendees
  })
  ElMessage.success('已加入候补队列，有人取消时将按顺序自动为你补位')
  selected.value = []
  loadSlots()
}

onMounted(async () => {
  date.value = dates.value[0].value
  await loadDevice()
  await loadFavorite()
  await loadSlots()
})
</script>

<style scoped>
.rule-row { display: flex; justify-content: space-between; font-size: 13px; color: #5a6b82; padding: 5px 0; }
.rule-row b { color: #23344d; font-weight: 600; }
.legend { display: flex; align-items: center; gap: 8px; font-size: 12px; color: #5a6b82; margin-bottom: 8px; }
.lg { width: 16px; height: 16px; border-radius: 5px; display: inline-block; border: 1px solid #dfe7f3; }
.lg.free { background: #fbfcff; }
.lg.selected { background: #2f6bff; border-color: #2f6bff; }
.lg.taken { background: #f1f3f7; border-style: dashed; }
.lg.mine { background: #eaf7ee; border-color: #9ed7b2; }
</style>
