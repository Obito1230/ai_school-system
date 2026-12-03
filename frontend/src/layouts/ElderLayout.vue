<template>
  <div class="elder-app">
    <header class="el-top">
      <button v-if="showBack" class="el-back" type="button" @click="goBack">← 返回</button>
      <div class="el-title">校园互助</div>
      <div class="el-actions">
        <button
          v-if="speech.supported"
          class="el-voice"
          type="button"
          :aria-pressed="speech.enabled"
          :aria-label="speech.enabled ? '关闭语音播报' : '打开语音播报'"
          :title="speech.enabled ? '关闭语音播报' : '打开语音播报'"
          @click="toggleSpeech"
        >
          <AppIcon :name="speech.enabled ? 'volume' : 'volume-off'" :size="26" :stroke="1.8" />
        </button>
        <button class="el-quit" type="button" @click="logout">退出</button>
      </div>
    </header>
    <main class="el-main">
      <router-view />
    </main>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { clearSession } from '../store/auth'
import { speech, toggleSpeech } from '../utils/speech'
import AppIcon from '../components/AppIcon.vue'

const route = useRoute()
const router = useRouter()
const showBack = computed(() => route.name !== 'elder-home')

function goBack() {
  if (window.history.length > 1) router.back()
  else router.push('/elder/home')
}
function logout() {
  if (window.speechSynthesis) window.speechSynthesis.cancel()
  clearSession('elder')
  router.replace('/elder/login')
}
</script>
