<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">预约审批</h2>
        <div class="page-sub">审核待批预约、驳回并说明原因、对未签到预约记违约</div>
      </div>
    </div>

    <div class="card" style="padding:16px">
      <div style="display:flex;gap:12px;margin-bottom:14px">
        <el-select v-model="status" style="width:160px" @change="load(1)">
          <el-option label="待审批" value="pending"/>
          <el-option label="已通过" value="approved"/>
          <el-option label="使用中" value="checked_in"/>
          <el-option label="已完成" value="completed"/>
          <el-option label="全部" value=""/>
        </el-select>
        <el-button @click="load(1)">刷新</el-button>
      </div>

      <el-table :data="list" stripe>
        <el-table-column prop="code" label="编号" width="150"/>
        <el-table-column prop="deviceName" label="设备" min-width="130"/>
        <el-table-column prop="userName" label="申请人" width="100"/>
        <el-table-column label="时段" min-width="190">
          <template #default="{row}">{{ row.bookDate }} {{ row.startTime }}–{{ row.endTime }}</template>
        </el-table-column>
        <el-table-column prop="purpose" label="用途" min-width="160" show-overflow-tooltip/>
        <el-table-column label="状态" width="96">
          <template #default="{row}">
            <el-tag size="small" :type="tagType(row.status)" effect="light">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{row}">
            <el-button v-if="row.status === 'pending'" type="primary" link @click="review(row, true)">通过</el-button>
            <el-button v-if="row.status === 'pending'" type="danger" link @click="review(row, false)">驳回</el-button>
            <el-button v-if="row.status === 'approved'" type="warning" link @click="markNoShow(row)">记违约</el-button>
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
import {ElMessage, ElMessageBox} from 'element-plus'
import http from '../../api'

const list = ref([])
const status = ref('pending')
const page = ref(1)
const total = ref(0)

const statusText = s => ({pending: '待审批', approved: '已通过', rejected: '已驳回', checked_in: '使用中',
  completed: '已完成', cancelled: '已取消', no_show: '违约'}[s] || s)
const tagType = s => ({pending: 'warning', approved: 'primary', rejected: 'danger', checked_in: 'success',
  completed: 'success', cancelled: 'info', no_show: 'danger'}[s] || 'info')

async function load(p) {
  if (p) page.value = p
  const res = await http.get('/admin/reservations', {params: {page: page.value, size: 8, status: status.value || undefined}})
  list.value = res.data?.records || []
  total.value = res.data?.total || 0
}

async function review(row, approved) {
  let comment = ''
  if (!approved) {
    const {value} = await ElMessageBox.prompt('请填写驳回原因（将通知申请人）', '驳回预约', {inputPlaceholder: '如：与实验室安全培训冲突'})
    comment = value || ''
  }
  await http.post(`/admin/reservations/${row.id}/review`, {approved, comment})
  ElMessage.success(approved ? '已通过' : '已驳回并通知申请人')
  load()
}

async function markNoShow(row) {
  await ElMessageBox.confirm('确认将该预约标记为违约？将扣除用户信用分并通知本人。', '记违约', {type: 'warning'})
  await http.post(`/admin/reservations/${row.id}/noshow`)
  ElMessage.success('已记录违约')
  load()
}

onMounted(() => load())
</script>
