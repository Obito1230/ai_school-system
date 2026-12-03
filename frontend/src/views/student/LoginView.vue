<template>
  <div class="stu-app stu-login-app">
    <div class="stu-login-bg" aria-hidden="true"></div>
    <div class="stu-shell stu-login">
      <div class="stu-logo">
        <div class="em">互</div>
        <h1>校园互助平台</h1>
        <p>AI 赋能 · 语音求助 · 信用保障</p>
      </div>
      <form class="card" @submit.prevent="submit">
        <p v-if="notice" class="small" style="color: #ffb4b4; margin-bottom: 10px">{{ notice }}</p>
        <div class="field">
          <input v-model.trim="username" class="input" placeholder="学号 / 用户名" aria-label="学号或用户名" autocomplete="username" />
        </div>
        <div class="field">
          <input v-model="password" class="input" type="password" placeholder="密码" aria-label="密码" autocomplete="current-password" />
        </div>
        <button class="btn block" type="submit" :disabled="loading">{{ loading ? '登录中…' : '登 录' }}</button>
        <p class="small muted stu-login-demo">Demo 账号：stu01 / stu02 · 密码 123456</p>
      </form>
      <p class="small muted stu-login-links">
        <router-link to="/">← 三端入口</router-link>
        <span style="margin: 0 8px">·</span>
        <router-link to="/elder/login">适老端</router-link>
        <span style="margin: 0 8px">·</span>
        <router-link to="/admin/login">管理端</router-link>
      </p>
    </div>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../../api'
import { clearSession, setSession } from '../../store/auth'
import { toast, toastError } from '../../store/toast'

const router = useRouter()
const route = useRoute()
const username = ref('stu01')
const password = ref('123456')
const loading = ref(false)
const notice = computed(() => {
  if (route.query.wrongEnd === '1') return '该账号不属于学生端，请使用学生账号登录'
  return ''
})

async function submit() {
  if (!username.value || !password.value) {
    toast('请输入账号和密码', 'error')
    return
  }
  loading.value = true
  try {
    const d = await api.login(username.value, password.value)
    if (!d.user || d.user.role !== 'student') {
      clearSession('app')
      const role = d.user && d.user.role
      toast(role === 'admin' ? '这是管理员账号，请到管理端登录' : '这是退休教职工账号，请到适老端登录', 'error', 4200)
      return
    }
    setSession(d.token, d.user, 'app')
    toast('登录成功', 'success')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/app/square'
    router.replace(redirect)
  } catch (e) {
    toastError(e)
  } finally {
    loading.value = false
  }
}
</script>
