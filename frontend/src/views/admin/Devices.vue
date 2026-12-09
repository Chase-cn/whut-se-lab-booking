<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">设备台账</h2>
        <div class="page-sub">新增与编辑设备、调整开放规则与启停状态</div>
      </div>
    </div>

    <div class="card" style="padding:16px">
      <div style="margin-bottom:14px"><el-button type="primary" @click="openDialog()">+ 新增设备</el-button></div>
      <el-table :data="devices" stripe>
        <el-table-column prop="code" label="编号" width="110"/>
        <el-table-column prop="name" label="名称" min-width="140"/>
        <el-table-column prop="category" label="分类" width="110"/>
        <el-table-column prop="location" label="位置" min-width="130"/>
        <el-table-column label="审批" width="90">
          <template #default="{row}">{{ row.needApproval ? '需审批' : '免审批' }}</template>
        </el-table-column>
        <el-table-column prop="maxDurationMin" label="单次上限" width="100"/>
        <el-table-column label="状态" width="100">
          <template #default="{row}">
            <el-tag size="small" :type="row.status === 'available' ? 'success' : 'info'">
              {{ statusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{row}">
            <el-button link type="primary" @click="openDialog(row)">编辑</el-button>
            <el-button link :type="row.status === 'available' ? 'warning' : 'success'" @click="toggle(row)">
              {{ row.status === 'available' ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑设备' : '新增设备'" width="520px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="编号"><el-input v-model="form.code" placeholder="如 GPU-01"/></el-form-item>
        <el-form-item label="名称"><el-input v-model="form.name"/></el-form-item>
        <el-form-item label="分类"><el-input v-model="form.category" placeholder="如 GPU 服务器"/></el-form-item>
        <el-form-item label="位置"><el-input v-model="form.location"/></el-form-item>
        <el-form-item label="容量"><el-input-number v-model="form.capacity" :min="1"/></el-form-item>
        <el-form-item label="单次上限"><el-input-number v-model="form.maxDurationMin" :min="30" :step="30"/> 分钟</el-form-item>
        <el-form-item label="每日上限"><el-input-number v-model="form.maxPerDay" :min="1"/> 段</el-form-item>
        <el-form-item label="提前天数"><el-input-number v-model="form.advanceDays" :min="1" :max="30"/></el-form-item>
        <el-form-item label="需审批"><el-switch v-model="form.needApproval"/></el-form-item>
        <el-form-item label="描述"><el-input v-model="form.description" type="textarea" :rows="2"/></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import {onMounted, reactive, ref} from 'vue'
import {ElMessage} from 'element-plus'
import http from '../../api'

const devices = ref([])
const dialog = ref(false)
const form = reactive({})

const statusText = s => ({available: '可预约', maintenance: '维护中', disabled: '停用'}[s] || s)

async function load() {
  const res = await http.get('/devices', {params: {page: 1, size: 100}})
  devices.value = res.data?.records || []
}

function openDialog(row) {
  Object.keys(form).forEach(k => delete form[k])
  Object.assign(form, row ? {...row} : {needApproval: false, capacity: 1, maxDurationMin: 120, maxPerDay: 4, advanceDays: 7, status: 'available'})
  dialog.value = true
}

async function save() {
  if (form.id) {
    await http.put(`/admin/devices/${form.id}`, form)
  } else {
    await http.post('/admin/devices', form)
  }
  ElMessage.success('已保存')
  dialog.value = false
  load()
}

async function toggle(row) {
  const target = row.status === 'available' ? 'maintenance' : 'available'
  await http.put(`/admin/devices/${row.id}/status`, {status: target})
  ElMessage.success('状态已更新')
  load()
}

onMounted(load)
</script>
