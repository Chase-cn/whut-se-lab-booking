<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">审计日志</h2>
        <div class="page-sub">记录审批、策略变更、角色调整等关键操作，用于追溯与合规检查</div>
      </div>
    </div>

    <div class="card" style="padding:16px">
      <el-table :data="list" stripe size="small">
        <el-table-column prop="createdAt" label="时间" width="170">
          <template #default="{row}">{{ fmt(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="actorName" label="操作者" width="110"/>
        <el-table-column prop="action" label="操作" width="190"/>
        <el-table-column prop="targetType" label="对象" width="110"/>
        <el-table-column prop="targetId" label="对象ID" width="90"/>
        <el-table-column prop="detail" label="详情" min-width="220" show-overflow-tooltip/>
      </el-table>

      <el-pagination v-model:current-page="page" :page-size="12" :total="total"
                     layout="prev, pager, next" background style="margin-top:14px;justify-content:flex-end"
                     @current-change="load"/>
    </div>
  </div>
</template>

<script setup>
import {onMounted, ref} from 'vue'
import http from '../../api'

const list = ref([])
const page = ref(1)
const total = ref(0)

function fmt(t) {
  if (!t) return '-'
  return String(t).replace('T', ' ').slice(0, 19)
}

async function load(p) {
  if (p) page.value = p
  const res = await http.get('/admin/audit', {params: {page: page.value, size: 12}})
  list.value = res.data?.records || []
  total.value = res.data?.total || 0
}

onMounted(() => load())
</script>
