<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">维护计划</h2>
        <div class="page-sub">为设备安排维护窗口；窗口覆盖的日期内该设备自动不可预约，无需手工锁定</div>
      </div>
    </div>

    <div class="card" style="padding:16px">
      <div style="margin-bottom:14px;display:flex;gap:12px">
        <el-button type="primary" @click="openDialog()">+ 新建维护计划</el-button>
        <el-button @click="load">刷新</el-button>
      </div>

      <el-table :data="list" stripe>
        <el-table-column prop="deviceName" label="设备" min-width="150"/>
        <el-table-column prop="startDate" label="开始日期" width="130"/>
        <el-table-column prop="endDate" label="结束日期" width="130"/>
        <el-table-column prop="reason" label="原因" min-width="220" show-overflow-tooltip/>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{row}">
            <el-button link type="danger" @click="cancel(row)">取消计划</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!list.length" class="empty" style="padding:20px 0">暂无维护计划</div>
    </div>

    <el-dialog v-model="dialog" title="新建维护计划" width="500px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="设备">
          <el-select v-model="form.deviceId" style="width:100%" placeholder="选择需要维护的设备">
            <el-option v-for="d in devices" :key="d.id" :label="`${d.code} ${d.name}`" :value="d.id"/>
          </el-select>
        </el-form-item>
        <el-form-item label="日期范围">
          <el-date-picker v-model="form.range" type="daterange" value-format="YYYY-MM-DD"
                          start-placeholder="开始" end-placeholder="结束" style="width:100%"/>
        </el-form-item>
        <el-form-item label="原因"><el-input v-model="form.reason" type="textarea" :rows="2"/></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="save">创建计划</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import {onMounted, reactive, ref} from 'vue'
import {useRoute} from 'vue-router'
import {ElMessage, ElMessageBox} from 'element-plus'
import http from '../../api'

const list = ref([])
const devices = ref([])
const dialog = ref(false)
const route = useRoute()
const form = reactive({})

async function load() {
  const res = await http.get('/admin/maintenance')
  list.value = res.data || []
}

async function openDialog() {
  const d = await http.get('/devices', {params: {page: 1, size: 100}})
  devices.value = d.data?.records || []
  Object.keys(form).forEach(k => delete form[k])
  if (route.query.deviceId) form.deviceId = Number(route.query.deviceId)
  if (route.query.reason) form.reason = String(route.query.reason)
  if (!form.range) {
    const today = new Date()
    const fmt = x => `${x.getFullYear()}-${String(x.getMonth() + 1).padStart(2, '0')}-${String(x.getDate()).padStart(2, '0')}`
    form.range = [fmt(today), fmt(today)]
  }
  dialog.value = true
}

async function save() {
  if (!form.deviceId || !form.range?.length) {
    ElMessage.warning('请选择设备与日期范围')
    return
  }
  await http.post(`/admin/devices/${form.deviceId}/maintenance`, {
    startDate: form.range[0],
    endDate: form.range[1],
    reason: form.reason
  })
  ElMessage.success('已创建维护计划，窗口内时段已锁定')
  dialog.value = false
  load()
}

async function cancel(row) {
  await ElMessageBox.confirm('取消后该维护窗口释放为可预约，确认？', '取消计划', {type: 'warning'})
  await http.delete(`/admin/maintenance/${row.id}`)
  ElMessage.success('已取消')
  load()
}

onMounted(async () => {
  await load()
  if (route.query.deviceId) openDialog()
})
</script>
