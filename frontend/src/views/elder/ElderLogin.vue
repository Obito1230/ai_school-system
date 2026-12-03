<template>
  <div class="elder-app elder-login-app">
    <div class="el-login-bg" aria-hidden="true"></div>
    <div class="el-main el-login-main">
      <div class="el-login-head">
        <div class="el-login-mark">互</div>
        <h1 class="el-login-title">校园互助平台</h1>
        <p class="el-hint el-login-sub">退休教职工服务端</p>
      </div>
      <div class="el-card el-login-card">
        <p v-if="notice" class="el-hint" style="color: var(--c-danger); font-weight: 700; margin-bottom: 12px">{{ notice }}</p>
        <label class="el-label" for="el-user">账号</label>
        <input id="el-user" v-model.trim="username" class="el-input" autocomplete="username" />
        <label class="el-label" for="el-pass">密码</label>
        <input id="el-pass" v-model="password" class="el-input" type="password" autocomplete="current-password" @keyup.enter="submit" />
        <button class="el-bigbtn ok" type="button" :disabled="loading" @click="submit">
          {{ loading ? '登录中…' : '登 录' }}
        </button>
        <p class="el-hint el-login-demo">演示账号：elder01 / 123456</p>
      </div>
      <p class="el-hint el-login-back">
        <router-link to="/">← 返回三端入口</router-link>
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
const username = ref('elder01')
const password = ref('123456')
const loading = ref(false)
const notice = computed(() =>
  route.query.wrongEnd === '1' ? '这个账号不是退休教职工账号，请使用 elder01 登录' : ''
)

async function submit() {
  if (!username.value || !password.value) {
    toast('请输入账号和密码', 'error')
    return
  }
  loading.value = true
  try {
    const d = await api.login(username.value, password.value)
    if (!d.user || d.user.role !== 'senior') {
      clearSession('elder')
      const role = d.user && d.user.role
      toast(role === 'admin' ? '这是管理员账号，请到管理端登录' : '这是学生账号，请到学生端登录', 'error', 4200)
      return
    }
    setSession(d.token, d.user, 'elder')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/elder/home'
    router.replace(redirect)
  } catch (e) {
    toastError(e)
  } finally {
    loading.value = false
  }
}
</script>
