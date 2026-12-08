<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">违约申诉</h2>
        <div class="page-sub">审核学生对违约记录的申诉，采纳后系统自动恢复信用分并通知学生</div>
      </div>
    </div>

    <div class="card" style="padding:16px">
      <div style="display:flex;gap:12px;margin-bottom:14px">
        <el-select v-model="status" style="width:150px" @change="load(1)">
          <el-option label="待处理" value="pending"/>
          <el-option label="已采纳" value="accepted"/>
          <el-option label="已驳回" value="rejected"/>
          <el-option label="全部" value=""/>
        </el-select>
        <el-button @click="load(1)">刷新</el-button>
      </div>

      <el-table :data="list" stripe>
        <el-table-column prop="reservationCode" label="预约编号" width="160"/>
        <el-table-column prop="deviceName" label="设备" min-width="130"/>
        <el-table-column prop="userName" label="申诉人" width="96"/>
        <el-table-column prop="reason" label="申诉理由" min-width="240" show-overflow-tooltip/>
        <el-table-column label="状态" width="96">
          <template #default="{row}">
            <el-tag size="small" :type="statusType(row.status)" effect="light">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="提交时间" width="170">
          <template #default="{row}">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{row}">
            <el-button v-if="row.status === 'pending'" link type="primary" @click="openHandle(row)">审核</el-button>
            <span v-else style="color:#b6c2d4;font-size:12px">已处理</span>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination v-model:current-page="page" :page-size="10" :total="total"
                     layout="prev, pager, next" background style="margin-top:14px;justify-content:flex-end"
                     @current-change="load"/>
    </div>

    <el-dialog v-model="visible" title="审核申诉" width="480px">
      <el-form label-width="90px">
        <el-form-item label="预约">{{ current.reservationCode }}</el-form-item>
        <el-form-item label="申诉人">{{ current.userName }}</el-form-item>
        <el-form-item label="逾期原因">{{ current.reason }}</el-form-item>
        <el-form-item label="审核结论">
          <el-radio-group v-model="form.accepted">
            <el-radio :value="true">采纳（撤销违约、恢复信用分）</el-radio>
            <el-radio :value="false">驳回</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="审核意见">
          <el-input v-model="form.comment" type="textarea" :rows="3" maxlength="200" show-word-limit
                    placeholder="将写入通知与审计日志"/>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" @click="submit">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import {onMounted, reactive, ref} from 'vue'
import {ElMessage} from 'element-plus'
import http from '../../api'
import {fmtTime} from '../../utils/format'

const list = ref([])
const total = ref(0)
const page = ref(1)
const status = ref('pending')
const visible = ref(false)
const current = ref({})
const form = reactive({accepted: true, comment: ''})

const statusText = s => ({pending: '待处理', accepted: '已采纳', rejected: '已驳回'}[s] || s)
const statusType = s => ({pending: 'warning', accepted: 'success', rejected: 'info'}[s] || 'info')

async function load(p) {
  if (p) page.value = p
  const res = await http.get('/admin/appeals', {params: {page: page.value, size: 10, status: status.value || undefined}})
  list.value = res.data?.records || []
  total.value = res.data?.total || 0
}

function openHandle(row) {
  current.value = row
  form.accepted = true
  form.comment = ''
  visible.value = true
}

async function submit() {
  await http.post(`/admin/appeals/${current.value.id}/handle`, {accepted: form.accepted, comment: form.comment})
  visible.value = false
  ElMessage.success(form.accepted ? '已采纳申诉，信用分已恢复' : '已驳回申诉')
  load()
}

onMounted(() => load())
</script>
