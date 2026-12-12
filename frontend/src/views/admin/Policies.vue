<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">策略配置</h2>
        <div class="page-sub">调整预约、违约与信用规则；修改后立即生效并写入审计日志</div>
      </div>
    </div>

    <div class="card" style="padding:16px">
      <div style="font-size:12px;color:#8595aa;margin-bottom:12px">
        修改后立即生效（服务端缓存 60 秒刷新）；策略变化会记录审计日志。
      </div>
      <el-table :data="rows" stripe>
        <el-table-column prop="label" label="策略" min-width="230"/>
        <el-table-column prop="key" label="键" min-width="190"/>
        <el-table-column label="当前值" width="180">
          <template #default="{row}">
            <el-input v-model="row.value" size="small"/>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{row}">
            <el-button link type="primary" :disabled="row.value === row.origin" @click="save(row)">保存</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup>
import {onMounted, ref} from 'vue'
import {ElMessage} from 'element-plus'
import http from '../../api'

const rows = ref([])
const LABELS = {
  min_lead_minutes: '最少提前预约分钟数',
  max_blocks_per_day: '每人每天最多块数（30 分钟）',
  max_active_reservations: '同时进行中预约上限',
  noshow_grace_minutes: '未签到违约判定分钟数',
  noshow_deduct: '违约扣除信用分',
  credit_ban_threshold: '禁止预约的信用分阈值',
  cancel_notice_minutes: '不可自行取消的时间界限（分钟）',
  max_overlap_buffer: '相邻预约最小间隔（分钟）'
}

async function load() {
  const res = await http.get('/admin/policies')
  const data = res.data || {}
  rows.value = Object.keys(data).map(k => ({
    key: k,
    label: LABELS[k] || k,
    value: String(data[k]),
    origin: String(data[k])
  }))
}

async function save(row) {
  await http.put(`/admin/policies/${row.key}`, {value: row.value})
  row.origin = row.value
  ElMessage.success('策略已更新')
}

onMounted(load)
</script>
