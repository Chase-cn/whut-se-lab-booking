<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">报修管理</h2>
        <div class="page-sub">学生报修故障后，管理员受理、暂停设备预约、安排维护并跟进到修复</div>
      </div>
    </div>

    <div class="card" style="padding:16px">
      <div style="display:flex;gap:12px;margin-bottom:14px">
        <el-select v-model="status" style="width:150px" @change="load(1)">
          <el-option label="已上报" value="reported"/>
          <el-option label="处理中" value="processing"/>
          <el-option label="已修复" value="fixed"/>
          <el-option label="已驳回" value="rejected"/>
          <el-option label="全部" value=""/>
        </el-select>
        <el-button @click="load(1)">刷新</el-button>
        <el-button @click="$router.push('/admin/devices')">前往设备台账</el-button>
      </div>

      <el-table :data="list" stripe>
        <el-table-column prop="id" label="编号" width="70"/>
        <el-table-column prop="deviceName" label="设备" min-width="130"/>
        <el-table-column prop="userName" label="报修人" width="100"/>
        <el-table-column label="紧急度" width="90">
          <template #default="{row}">
            <el-tag size="small" :type="row.severity === 'high' ? 'danger' : row.severity === 'low' ? 'info' : 'warning'" effect="light">
              {{ ({low: '较低', mid: '一般', high: '紧急'})[row.severity] || row.severity }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="description" label="问题描述" min-width="200" show-overflow-tooltip/>
        <el-table-column label="状态" width="96">
          <template #default="{row}">
            <el-tag size="small" :type="statusType(row.status)" effect="light">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="提交时间" width="170">
          <template #default="{row}">{{ fmt(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{row}">
            <el-button v-if="row.status === 'reported'" link type="primary" @click="handle(row, 'processing')">受理</el-button>
            <el-button v-if="row.status === 'processing'" link type="primary" @click="goMaintenance(row)">安排维护</el-button>
            <el-button v-if="row.status === 'processing'" link type="success" @click="handle(row, 'fixed')">标记修复</el-button>
            <el-button v-if="row.status === 'reported'" link type="danger" @click="handle(row, 'rejected')">驳回</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination v-model:current-page="page" :page-size="8" :total="total"
                     layout="prev, pager, next" background style="margin-top:14px;justify-content:flex-end"
                     @current-change="load"/>
    </div>
  </div>
</template>

<script setup>
import {onMounted, ref} from 'vue'
import {useRouter} from 'vue-router'
import {ElMessage, ElMessageBox} from 'element-plus'
import http from '../../api'

const list = ref([])
const status = ref('reported')
const page = ref(1)
const total = ref(0)
const router = useRouter()

const statusText = s => ({reported: '已上报', processing: '处理中', fixed: '已修复', rejected: '已驳回'}[s] || s)
const statusType = s => ({reported: 'warning', processing: 'primary', fixed: 'success', rejected: 'info'}[s] || 'info')
const fmt = t => (t ? String(t).replace('T', ' ').slice(0, 19) : '-')

async function load(p) {
  if (p) page.value = p
  const res = await http.get('/admin/repairs', {params: {page: page.value, size: 8, status: status.value || undefined}})
  list.value = res.data?.records || []
  total.value = res.data?.total || 0
}

async function handle(row, target) {
  let comment = ''
  if (target === 'fixed' || target === 'rejected') {
    const {value} = await ElMessageBox.prompt(
      target === 'fixed' ? '请填写处理结果（将通知报修人）' : '请填写驳回原因',
      target === 'fixed' ? '标记修复' : '驳回报修')
    comment = value || ''
  }
  await http.post(`/admin/repairs/${row.id}/handle`, {status: target, comment})
  ElMessage.success('工单状态已更新')
  load()
}

function goMaintenance(row) {
  router.push({path: '/admin/maintenance', query: {deviceId: row.deviceId, reason: `处理报修：${row.description}`}})
}

onMounted(() => load())
</script>
