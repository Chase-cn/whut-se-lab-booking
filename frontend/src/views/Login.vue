<template>
  <div class="login-wrap">
    <div class="login-card">
      <div class="login-title">实验室共享设备预约平台</div>
      <div class="login-sub">WHUT · 软件工程课程项目 · 信用驱动的共享设备预约</div>
      <el-form :model="form" @keyup.enter="submit">
        <el-form-item>
          <el-input v-model="form.username" placeholder="学号 / 用户名（如 t01、admin）" size="large" clearable/>
        </el-form-item>
        <el-form-item>
          <el-input v-model="form.password" type="password" placeholder="密码（演示账号均为 123456）" size="large" show-password/>
        </el-form-item>
        <el-button type="primary" size="large" style="width:100%" :loading="loading" @click="submit">登 录</el-button>
      </el-form>
      <div class="login-tip">
        演示账号：<b>t01</b>…<b>t16</b>（学生）· <b>t03</b> 王磊（学生 + 设备管理员，双角色示例）<br/>
        <b>admin</b>（系统管理员）· 密码均为 123456
      </div>
    </div>
  </div>
</template>

<script setup>
import {reactive, ref} from 'vue'
import {useRoute, useRouter} from 'vue-router'
import http from '../api'
import {useAuthStore} from '../store'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const loading = ref(false)
const form = reactive({username: 't01', password: '123456'})

async function submit() {
  if (!form.username || !form.password) return
  loading.value = true
  try {
    const res = await http.post('/auth/login', {...form})
    auth.setLogin(res.data)
    router.replace(route.query.redirect || auth.homePath)
  } finally {
    loading.value = false
  }
}
</script>
