<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">用户与角色</h2>
        <div class="page-sub">调整账号角色（一个账号可同时拥有多个角色）、封禁与恢复、信用分修正</div>
      </div>
    </div>

    <div class="card" style="padding:16px">
      <div style="display:flex;gap:12px;margin-bottom:14px">
        <el-input v-model="keyword" placeholder="搜索姓名 / 学号" style="width:220px" clearable @keyup.enter="load(1)"/>
        <el-button @click="load(1)">查询</el-button>
      </div>

      <el-table :data="list" stripe>
        <el-table-column prop="username" label="账号" width="110"/>
        <el-table-column prop="realName" label="姓名" width="100"/>
        <el-table-column label="角色" min-width="210">
          <template #default="{row}">
            <el-tag v-for="r in row.roles || []" :key="r" size="small" style="margin-right:5px"
                    :type="r === 'sys_admin' ? 'danger' : r === 'device_admin' ? 'warning' : 'info'"
                    effect="light">{{ roleName(r) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="creditScore" label="信用分" width="90"/>
        <el-table-column label="状态" width="90">
          <template #default="{row}">
            <el-tag size="small" :type="row.status === 'active' ? 'success' : 'danger'" effect="light">
              {{ row.status === 'active' ? '正常' : '封禁' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{row}">
            <el-button link type="primary" @click="openRoles(row)">角色</el-button>
            <el-button link type="primary" @click="openCredit(row)">信用分</el-button>
            <el-button link :type="row.status === 'active' ? 'danger' : 'success'" @click="toggle(row)">
              {{ row.status === 'active' ? '封禁' : '恢复' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination v-model:current-page="page" :page-size="8" :total="total"
                     layout="prev, pager, next" background style="margin-top:14px;justify-content:flex-end"
                     @current-change="load"/>
    </div>

    <el-dialog v-model="roleDialog" title="调整角色" width="460px">
      <div style="margin-bottom:14px;color:#5b6b82;font-size:13px">
        账号：<b>{{ current?.realName }}</b>（{{ current?.username }}）<br/>
        <span style="font-size:12px;color:#8595aa">一个账号可拥有多个角色，登录后按角色看到对应功能模块</span>
      </div>
      <el-checkbox-group v-model="selectedRoles">
        <div v-for="r in allRoles" :key="r.code" style="margin-bottom:10px">
          <el-checkbox :value="r.code" :label="r.code">{{ r.name }}</el-checkbox>
          <span style="font-size:12px;color:#9aa8bd;margin-left:8px">{{ r.description }}</span>
        </div>
      </el-checkbox-group>
      <div style="font-size:12px;color:#d9534f;margin-top:6px">
        注意：系统至少保留一名系统管理员；不能移除自己最后的系统管理员角色。
      </div>
      <template #footer>
        <el-button @click="roleDialog = false">取消</el-button>
        <el-button type="primary" @click="saveRoles">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import {onMounted, ref} from 'vue'
import {ElMessage, ElMessageBox} from 'element-plus'
import http from '../../api'

const list = ref([])
const allRoles = ref([])
const page = ref(1)
const total = ref(0)
const keyword = ref('')
const roleDialog = ref(false)
const current = ref(null)
const selectedRoles = ref([])

function roleName(code) {
  const r = allRoles.value.find(x => x.code === code)
  return r ? r.name : code
}

async function load(p) {
  if (p) page.value = p
  const res = await http.get('/admin/users', {params: {page: page.value, size: 8, keyword: keyword.value || undefined}})
  list.value = res.data?.records || []
  total.value = res.data?.total || 0
}

async function openRoles(row) {
  current.value = row
  selectedRoles.value = [...(row.roles || [])]
  const res = await http.get('/admin/roles')
  allRoles.value = res.data || []
  roleDialog.value = true
}

async function saveRoles() {
  await http.put(`/admin/users/${current.value.id}/roles`, {roles: selectedRoles.value})
  ElMessage.success('角色已更新，该账号重新登录或刷新后生效')
  roleDialog.value = false
  load()
}

async function openCredit(row) {
  const {value} = await ElMessageBox.prompt('输入本次调整值（正数加分 / 负数扣分，如 5 或 -10）', '信用分修正', {inputValue: '5'})
  const delta = Number(value)
  if (!Number.isFinite(delta) || delta === 0) {
    ElMessage.warning('请输入非零整数')
    return
  }
  await http.put(`/admin/users/${row.id}/credit`, {delta})
  ElMessage.success('信用分已更新')
  load()
}

async function toggle(row) {
  const target = row.status === 'active' ? 'banned' : 'active'
  if (target === 'banned') {
    await ElMessageBox.confirm('封禁后该账号无法登录和预约，确认？', '封禁账号', {type: 'warning'})
  }
  await http.put(`/admin/users/${row.id}/status`, {status: target})
  ElMessage.success('账号状态已更新')
  load()
}

onMounted(load)
</script>
