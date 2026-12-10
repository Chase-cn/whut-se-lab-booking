<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">统计概览</h2>
        <div class="page-sub">预约总量、违约率、设备利用率与时段热度，支持导出 CSV</div>
      </div>
    </div>

    <div class="card" style="padding:14px 16px;margin-bottom:16px;display:flex;gap:12px;align-items:center;flex-wrap:wrap">
      <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD"
                      start-placeholder="开始日期" end-placeholder="结束日期" style="width:270px"/>
      <el-button @click="load">刷新</el-button>
      <el-button @click="exportCsv('devices')">导出设备清单 CSV</el-button>
      <el-button @click="exportCsv('reservations')">导出预约明细 CSV</el-button>
      <span style="font-size:12px;color:#8595aa">统计窗口：{{ range?.[0] }} ~ {{ range?.[1] }}</span>
    </div>

    <div class="stat-grid" style="margin-bottom:18px">
      <div class="card stat"><div class="stat-label">预约总量</div><div class="stat-value">{{ stats.total || 0 }}<small> 条</small></div></div>
      <div class="card stat"><div class="stat-label">违约率</div><div class="stat-value" style="color:#d9534f">{{ stats.noShowRate || 0 }}<small> %</small></div></div>
      <div class="card stat"><div class="stat-label">学生人数</div><div class="stat-value">{{ stats.studentCount || 0 }}<small> 人</small></div></div>
      <div class="card stat"><div class="stat-label">低信用人数</div><div class="stat-value" style="color:#e6a23c">{{ stats.lowCredit || 0 }}<small> 人</small></div></div>
      <div class="card stat"><div class="stat-label">活跃用户</div><div class="stat-value">{{ stats.activeUsers || 0 }}<small> 人</small></div></div>
      <div class="card stat"><div class="stat-label">封禁账号</div><div class="stat-value">{{ stats.bannedCount || 0 }}<small> 人</small></div></div>
    </div>

    <el-row :gutter="16">
      <el-col :span="12">
        <el-card shadow="never" class="card">
          <template #header><span style="font-weight:600;font-size:13px">设备利用率</span></template>
          <div v-if="(stats.utilization || []).length">
            <div v-for="u in stats.utilization" :key="u.deviceId" class="bar-row">
              <span class="bar-label">{{ u.name }}</span>
              <div class="bar-track"><div class="bar-fill" :style="{width: Math.min(100, u.rate) + '%'}"/></div>
              <span class="bar-num">{{ u.rate }}%</span>
            </div>
          </div>
          <div v-else class="empty">暂无数据</div>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never" class="card">
          <template #header><span style="font-weight:600;font-size:13px">时段热度（Top 10）</span></template>
          <div v-if="(stats.peakSlots || []).length">
            <div v-for="p in topPeaks" :key="p.index" class="bar-row">
              <span class="bar-label">{{ p.label }}</span>
              <div class="bar-track"><div class="bar-fill" :style="{width: peakWidth(p.count) + '%'}"/></div>
              <span class="bar-num">{{ p.count }}</span>
            </div>
          </div>
          <div v-else class="empty">暂无数据</div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="card" style="margin-top:16px">
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-weight:600;font-size:13px">设备 × 时段 预约热力图</span>
          <span style="font-size:12px;color:#8595aa">颜色越深表示该时段被预约次数越多，用于发现“热门设备/冷门时段”</span>
        </div>
      </template>
      <div v-if="heatmap.devices && heatmap.devices.length" style="overflow-x:auto">
        <table class="heat-table">
          <thead>
          <tr>
            <th class="heat-name">设备</th>
            <th v-for="(l, i) in heatmap.labels" :key="i" class="heat-slot">{{ l }}</th>
          </tr>
          </thead>
          <tbody>
          <tr v-for="d in heatmap.devices" :key="d.deviceId">
            <td class="heat-name">{{ d.name }}</td>
            <td v-for="(v, i) in d.values" :key="i" class="heat-cell"
                :style="{background: heatColor(v)}" :title="`${heatmap.labels[i]}：${v} 次`">{{ v || '' }}</td>
          </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty">暂无数据</div>
    </el-card>
  </div>
</template>

<script setup>
import {computed, onMounted, ref} from 'vue'
import {ElMessage} from 'element-plus'
import http from '../../api'

const stats = ref({})
const heatmap = ref({})
const range = ref(null)
const topPeaks = computed(() => [...(stats.value.peakSlots || [])].sort((a, b) => b.count - a.count).slice(0, 10))
const peakWidth = c => {
  const max = Math.max(1, ...(stats.value.peakSlots || []).map(p => p.count))
  return Math.round((c * 100) / max)
}

function heatColor(v) {
  const max = Math.max(1, heatmap.value.max || 1)
  const alpha = Math.min(0.92, 0.08 + (v / max) * 0.84)
  return v ? `rgba(47, 107, 255, ${alpha})` : '#fafcff'
}

async function load() {
  const params = {}
  if (range.value?.length === 2) {
    params.from = range.value[0]
    params.to = range.value[1]
  }
  const res = await http.get('/admin/stats', {params})
  stats.value = res.data || {}
  const hm = await http.get('/admin/stats/heatmap', {params})
  heatmap.value = hm.data || {}
}

async function exportCsv(type) {
  const params = {type}
  if (range.value?.length === 2) {
    params.from = range.value[0]
    params.to = range.value[1]
  }
  const blob = await http.get('/admin/stats/export', {params, responseType: 'blob'})
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `${type === 'devices' ? '设备清单' : '预约明细'}-${new Date().toISOString().slice(0, 10)}.csv`
  a.click()
  URL.revokeObjectURL(url)
  ElMessage.success('导出完成')
}

onMounted(() => {
  const today = new Date()
  const start = new Date()
  start.setDate(today.getDate() - 6)
  const fmt = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
  range.value = [fmt(start), fmt(today)]
  load()
})
</script>

<style scoped>
.heat-table { border-collapse: collapse; font-size: 11px; }
.heat-table th, .heat-table td { border: 1px solid #eef2f8; padding: 3px 4px; text-align: center; }
.heat-table .heat-name { text-align: left; white-space: nowrap; font-size: 12px; color: #34465e; padding-right: 10px; }
.heat-table .heat-slot { writing-mode: vertical-rl; font-size: 10px; color: #7a8ba3; height: 96px; }
.heat-cell { min-width: 22px; color: #1a2b45; }
</style>
