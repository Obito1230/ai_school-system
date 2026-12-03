<template>
  <div class="ad-app">
    <aside class="ad-side">
      <div class="ad-logo">
        <div class="ad-logo-badge">互</div>
        <div>
          互助平台管理端
          <span class="ad-logo-sub">AI Campus Mutual-Aid</span>
        </div>
      </div>
      <nav class="ad-nav">
        <div class="ad-group">总览</div>
        <router-link class="ad-nav-item" to="/admin/dashboard"><NavIcon name="dashboard" />运营看板</router-link>
        <div class="ad-group">工单运营</div>
        <router-link class="ad-nav-item" to="/admin/review">
          <NavIcon name="review" />人工复核
          <em v-if="adminState.pending" class="ad-badge">{{ adminState.pending }}</em>
        </router-link>
        <router-link class="ad-nav-item" to="/admin/orders"><NavIcon name="orders" />订单管理</router-link>
        <router-link class="ad-nav-item" to="/admin/official"><NavIcon name="official" />官方任务</router-link>
        <router-link class="ad-nav-item" to="/admin/appeals"><NavIcon name="appeals" />信用申诉</router-link>
        <div class="ad-group">平台配置</div>
        <router-link class="ad-nav-item" to="/admin/risk-rules"><NavIcon name="risk" />风险规则</router-link>
        <router-link class="ad-nav-item" to="/admin/credit-rules"><NavIcon name="credit" />积分规则</router-link>
        <router-link class="ad-nav-item" to="/admin/ai-config"><NavIcon name="config" />系统配置</router-link>
        <div class="ad-group">账号与安全</div>
        <router-link class="ad-nav-item" to="/admin/users"><NavIcon name="users" />用户管理</router-link>
        <router-link class="ad-nav-item" to="/admin/audit"><NavIcon name="audit" />审计日志</router-link>
      </nav>
      <div class="ad-side-foot">v1.0 · Java + Vue</div>
    </aside>

    <div class="ad-main">
      <header class="ad-top">
        <div>
          <h2>{{ pageTitle }}</h2>
          <div class="ad-crumb">{{ pageCrumb }}</div>
        </div>
        <div class="ad-user">
          <div class="ad-who">
            {{ displayName }}
            <span v-if="showRoleChip">管理员</span>
          </div>
          <div class="ad-avatar">{{ (auth.user?.username || '?').slice(0, 1).toUpperCase() }}</div>
          <button class="ad-logout" type="button" @click="logout">退出</button>
        </div>
      </header>
      <section class="ad-content">
        <router-view />
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { auth, clearSession } from '../store/auth'
import { adminState, refreshPending } from '../store/admin'
import NavIcon from '../components/NavIcon.vue'

const route = useRoute()
const router = useRouter()

const TITLES = {
  'admin-dashboard': ['运营看板', '平台运营总览 · 近 7 日趋势 · AI 调用健康度'],
  'admin-review': ['人工复核队列', 'L2 预警工单 · 通过 / 驳回 / 改判'],
  'admin-orders': ['订单管理', '全部工单 · 筛选 / 详情 / 取消'],
  'admin-official': ['官方志愿任务', '发布与管理官方任务（R18）'],
  'admin-appeals': ['信用申诉', '学生对扣分的申诉 · 采纳 / 驳回 · 全程留痕'],
  'admin-risk': ['风险分级规则', '规则即配置 · 修改即时生效（R11）'],
  'admin-credit': ['积分规则', '事件积分配置（6.4）'],
  'admin-ai-config': ['系统配置', 'AI 与语音 · 匹配权重 · 品牌信息'],
  'admin-users': ['用户管理', '账号 / 角色 / 信用分'],
  'admin-audit': ['审计日志', '拦截 / 复核 / 规则变更全留痕（R10）']
}

const pageTitle = computed(() => (TITLES[route.name] || ['管理端', ''])[0])
const pageCrumb = computed(() => (TITLES[route.name] || ['', ''])[1])
const displayName = computed(() => auth.user?.real_name || auth.user?.username || '')
const showRoleChip = computed(() => !displayName.value.includes('管理员'))

function logout() {
  clearSession('admin')
  router.replace('/admin/login')
}

onMounted(refreshPending)
watch(() => route.name, refreshPending)
</script>
