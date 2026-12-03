<template>
  <div class="el-home">
    <div class="el-hero">
      <div class="el-avatar">{{ initial }}</div>
      <h1>您好，{{ user.real_name || user.username || '老师' }}</h1>
      <p class="el-sub">退休教职工服务 · 信用分 {{ user.credit_score ?? '-' }} 分</p>
    </div>

    <div class="el-menu">
      <button class="b1" type="button" @click="$router.push('/elder/ask')">
        <span class="ico"><AppIcon name="mic" :size="30" :stroke="1.8" /></span>
        <span class="txtwrap">
          <span class="txt">我要求助</span>
          <span class="sub">按住说话，或者点这里打字</span>
        </span>
        <span class="arrow"><AppIcon name="arrow-right" :size="22" /></span>
      </button>
      <button class="b2" type="button" @click="$router.push('/elder/mine')">
        <span class="ico"><AppIcon name="list" :size="30" :stroke="1.8" /></span>
        <span class="txtwrap">
          <span class="txt">我的工单</span>
          <span class="sub">看看有没有人接、进展到哪了</span>
        </span>
        <span class="arrow"><AppIcon name="arrow-right" :size="22" /></span>
      </button>
      <button class="b3" type="button" @click="$router.push('/elder/credit')">
        <span class="ico"><AppIcon name="star" :size="30" :stroke="1.8" /></span>
        <span class="txtwrap">
          <span class="txt">我的信用</span>
          <span class="sub">每一次互助都有记录</span>
        </span>
        <span class="arrow"><AppIcon name="arrow-right" :size="22" /></span>
      </button>
    </div>

    <div class="el-sos">
      <div class="ico"><AppIcon name="phone" :size="30" :stroke="1.8" /></div>
      <div class="grow">
        <div class="t">遇到紧急情况</div>
        <div class="d">请直接打电话，不要等平台接单</div>
        <a v-if="appConfig.campus_phone" class="el-call" :href="'tel:' + appConfig.campus_phone">
          拨打 {{ appConfig.campus_phone }}
        </a>
        <span v-else class="el-call muted">校内服务电话</span>
      </div>
    </div>

    <p class="el-hint el-foot">平台只提供校园内互助，不涉及现金交易</p>
  </div>
</template>

<script setup>
import { computed, onMounted } from 'vue'
import { api } from '../../api'
import { appConfig } from '../../store/appConfig'
import { auth, updateUser } from '../../store/auth'
import AppIcon from '../../components/AppIcon.vue'

const user = computed(() => auth.user || {})
const initial = computed(() => {
  const name = user.value.real_name || user.value.username || '老师'
  return String(name).trim().slice(0, 1)
})

onMounted(async () => {
  try {
    const me = await api.me()
    updateUser(me, 'elder')
  } catch (e) {
    /* 首页静默失败，不打断老人操作 */
  }
})
</script>
