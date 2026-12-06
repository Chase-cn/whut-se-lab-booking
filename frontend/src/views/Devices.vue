<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">设备发现</h2>
        <div class="page-sub">按分类浏览实验室共享设备，进入详情预约时段</div>
      </div>
    </div>

    <el-card shadow="never" class="card" style="margin-bottom:16px">
      <div style="display:flex;gap:12px;flex-wrap:wrap;align-items:center">
        <el-input v-model="query.keyword" placeholder="搜索设备名称 / 编号 / 位置" clearable style="width:280px" @keyup.enter="load(1)"/>
        <el-select v-model="query.category" placeholder="全部分类" clearable style="width:160px" @change="load(1)">
          <el-option v-for="c in categories" :key="c" :label="c" :value="c"/>
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width:140px" @change="load(1)">
          <el-option label="可预约" value="available"/>
          <el-option label="维护中" value="maintenance"/>
          <el-option label="已停用" value="disabled"/>
        </el-select>
        <el-button type="primary" @click="load(1)">查询</el-button>
        <el-button :type="onlyFav ? 'warning' : 'default'" @click="toggleOnlyFav">
          <el-icon style="margin-right:4px"><StarFilled v-if="onlyFav"/><Star v-else/></el-icon>只看收藏
        </el-button>
        <span style="margin-left:auto;color:#8595aa;font-size:12px">共 {{ total }} 台设备</span>
      </div>
    </el-card>

    <div v-loading="loading" class="device-grid">
      <div v-for="d in showList" :key="d.id" class="card device-card" @click="$router.push(`/devices/${d.id}`)">
        <div class="device-top">
          <div>
            <div class="device-name">{{ d.name }}</div>
            <div class="device-code">{{ d.code }} · {{ d.category }}</div>
          </div>
          <div style="display:flex;align-items:center;gap:8px">
            <el-icon class="fav-btn" :class="{on: favIds.includes(d.id)}" @click.stop="toggleFav(d)">
              <StarFilled v-if="favIds.includes(d.id)"/><Star v-else/>
            </el-icon>
            <el-tag :type="statusType(d.status)" effect="light" size="small">{{ statusText(d.status) }}</el-tag>
          </div>
        </div>
        <div class="device-desc">{{ d.description || '暂无描述' }}</div>
        <div class="device-meta">
          <el-tag size="small" effect="plain"><el-icon><Location/></el-icon> {{ d.location }}</el-tag>
          <el-tag size="small" effect="plain">单次 ≤ {{ d.maxDurationMin }} 分钟</el-tag>
          <el-tag size="small" effect="plain" :type="d.needApproval ? 'warning' : 'success'">
            {{ d.needApproval ? '需审批' : '免审批' }}
          </el-tag>
          <el-tag size="small" effect="plain">提前 ≤ {{ d.advanceDays }} 天</el-tag>
        </div>
      </div>
    </div>
    <div v-if="!loading && showList.length === 0" class="card empty">{{ onlyFav ? '还没有收藏的设备，点击卡片右上角星标收藏' : '没有匹配的设备' }}</div>

    <div style="display:flex;justify-content:center;margin-top:18px">
      <el-pagination
        v-model:current-page="query.page"
        :page-size="query.size"
        :total="total"
        layout="prev, pager, next"
        background
        @current-change="load()"/>
    </div>
  </div>
</template>

<script setup>
import {computed, onMounted, reactive, ref} from 'vue'
import {Location, Star, StarFilled} from '@element-plus/icons-vue'
import {ElMessage} from 'element-plus'
import http from '../api'

const list = ref([])
const total = ref(0)
const loading = ref(false)
const categories = ref([])
const favIds = ref([])
const onlyFav = ref(false)
const query = reactive({page: 1, size: 12, keyword: '', category: '', status: ''})

const showList = computed(() => onlyFav.value ? list.value.filter(d => favIds.value.includes(d.id)) : list.value)

const statusText = s => ({available: '可预约', maintenance: '维护中', disabled: '已停用'}[s] || s)
const statusType = s => ({available: 'success', maintenance: 'warning', disabled: 'info'}[s] || 'info')

function toggleOnlyFav() {
  onlyFav.value = !onlyFav.value
}

async function loadFavorites() {
  const res = await http.get('/favorites/ids')
  favIds.value = res.data || []
}

async function toggleFav(d) {
  try {
    if (favIds.value.includes(d.id)) {
      await http.delete(`/favorites/${d.id}`)
      favIds.value = favIds.value.filter(id => id !== d.id)
      ElMessage.success('已取消收藏')
    } else {
      await http.post(`/favorites/${d.id}`)
      favIds.value = [...favIds.value, d.id]
      ElMessage.success('已收藏，可在“只看收藏”中快速找到')
    }
  } catch (e) {
    /* 消息已由拦截器提示 */
  }
}

async function load(page) {
  if (page) query.page = page
  loading.value = true
  try {
    const res = await http.get('/devices', {params: query})
    list.value = res.data?.records || []
    total.value = res.data?.total || 0
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  load()
  loadFavorites()
  const res = await http.get('/devices/categories')
  categories.value = res.data || []
})
</script>

<style scoped>
.fav-btn { font-size: 18px; color: #c5cede; cursor: pointer; transition: transform .15s, color .15s; }
.fav-btn:hover { transform: scale(1.15); color: #f0a020; }
.fav-btn.on { color: #f0a020; }
</style>
