<template>
  <div>
    <div class="el-head">我的工单（{{ items.length }}）</div>
    <div class="el-hint" style="margin-bottom: 16px">这里只显示您自己发布的求助，按时间从新到旧排列。</div>

    <div v-if="loading" class="el-card" style="text-align: center">加载中…</div>
    <div v-else-if="!items.length" class="el-card" style="text-align: center">
      <p style="font-size: 26px">还没有求助记录</p>
      <button class="el-bigbtn ok" type="button" @click="$router.push('/elder/ask')">去求助</button>
    </div>
    <template v-else>
      <button v-for="o in items" :key="o.id" class="el-order" type="button" @click="$router.push('/elder/order/' + o.id)">
        <div class="el-order-top">
          <span class="el-state-pill" :class="stateClass(o.status)">{{ elderStatus(o.status) }}</span>
          <span v-if="o.is_official" class="el-official-pill">学校任务</span>
          <span class="grow"></span>
          <span class="el-order-arrow">查看 ›</span>
        </div>
        <div class="ttl">{{ o.title || (o.description || '').slice(0, 18) }}</div>
        <div class="meta">
          <span><AppIcon name="clock" :size="15" :stroke="1.8" />{{ o.time_slot || '时间待定' }}</span>
          <span class="sep"></span>
          <span><AppIcon name="pin" :size="15" :stroke="1.8" />{{ o.location || '地点待定' }}</span>
        </div>
      </button>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../../api'
import { auth } from '../../store/auth'
import { toastError } from '../../store/toast'
import { elderStatus } from '../../utils/format'
import AppIcon from '../../components/AppIcon.vue'

const all = ref([])
const loading = ref(true)
const items = computed(() => all.value.filter((o) => String(o.requester_id) === String(auth.user?.id)))

/** 等审核用暖色、进行中用品牌色、已完成用深绿，老人扫一眼就能分。 */
function stateClass(status) {
  if (status === 'blocked') return 'is-blocked'
  if (['created', 'ai_reviewing', 'pending_manual_review'].includes(status)) return 'is-waiting'
  if (['completed', 'evaluated'].includes(status)) return 'is-done'
  return 'is-active'
}

onMounted(async () => {
  try {
    const d = await api.myOrders({ size: 200 })
    all.value = d.items || []
  } catch (e) {
    toastError(e)
  } finally {
    loading.value = false
  }
})
</script>
