<template>
  <div class="ad-app ad-login-wrap">
    <div class="ad-login-card">
      <div class="ad-login-head">
        <div class="ad-logo-badge">互</div>
        <div>
          <h1>校园互助平台</h1>
          <div class="sub">AI 赋能 · 运营管理端 v1.0</div>
        </div>
      </div>
      <div v-if="needAdmin" class="ad-err">
        请使用管理员账号登录（本端与学生会话相互独立）。
      </div>
      <div class="field">
        <input v-model.trim="username" class="input" placeholder="用户名" autocomplete="username" @keyup.enter="submit" />
      </div>
      <div class="field">
        <input v-model="password" class="input" type="password" placeholder="密码" autocomplete="current-password" @keyup.enter="submit" />
      </div>
      <div class="ad-err">{{ error }}</div>
      <button class="btn block" type="button" :disabled="loading" @click="submit">
        {{ loading ? '登录中…' : '登 录' }}
      </button>
      <div class="ad-login-foot">演示账号 admin / admin123</div>
      <div class="ad-login-foot">
        <router-link to="/">← 三端入口</router-link>
        <span style="margin: 0 8px">·</span>
        <router-link to="/app/login">学生端</router-link>
        <span style="margin: 0 8px">·</span>
        <router-link to="/elder/login">适老端</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../../api'
import { clearSession, setSession } from '../../store/auth'

const router = useRouter()
const route = useRoute()
const username = ref('admin')
const password = ref('admin123')
const loading = ref(false)
const error = ref('')
const needAdmin = computed(() => route.query.needAdmin === '1' || route.query.wrongEnd === '1')

async function submit() {
  error.value = ''
  if (!username.value || !password.value) {
    error.value = '请输入账号和密码'
    return
  }
  loading.value = true
  try {
    const d = await api.login(username.value, password.value)
    if (!d.user || d.user.role !== 'admin') {
      clearSession('admin')
      error.value = '该账号不是管理员，请使用 admin 账号登录'
      return
    }
    setSession(d.token, d.user, 'admin')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/admin/dashboard'
    router.replace(redirect)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
</script>
