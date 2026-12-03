<template>
  <div class="portal">
    <div class="portal-inner">
      <header class="brand">
        <div class="brand-mark">互</div>
        <div class="brand-meta">
          <span class="eyebrow">{{ appConfig.brand_name }} · 校园互助平台</span>
          <span class="version">v1.0 · 原型验证</span>
        </div>
      </header>

      <div class="portal-body">
        <section class="intro">
          <h1>把身边的小事<br />交给愿意搭把手的人</h1>
          <p class="lede">
            面向在校学生与退休教职工的校园互助服务。说一句话、拍一张照片，
            系统会理解需求、判断风险，再交给合适的同学。
          </p>

          <ul class="facts">
            <li>
              <b>AI 初审</b>
              <span>口语转工单，自动分级，敏感事项转人工</span>
            </li>
            <li>
              <b>三端独立</b>
              <span>学生、适老、管理各自登录，互不串端</span>
            </li>
            <li>
              <b>全程留痕</b>
              <span>接单、完成、评价与信用变动都可追溯</span>
            </li>
          </ul>

          <div class="flow">
            <span class="flow-label">演示路径</span>
            <span>学生发布</span>
            <i><AppIcon name="arrow-right" :size="13" /></i>
            <span>AI 初审</span>
            <i><AppIcon name="arrow-right" :size="13" /></i>
            <span>志愿者接单</span>
            <i><AppIcon name="arrow-right" :size="13" /></i>
            <span>完成评价</span>
          </div>

          <div class="intro-foot">
            <button v-if="hasAnySession" class="link-btn" type="button" @click="logoutAll">
              清除全部登录态
            </button>
            <span v-else class="hint">同一浏览器可同时登录三个角色</span>
          </div>
        </section>

        <section class="entries">
          <div class="entries-head">
            <span>选择入口</span>
            <span class="line"></span>
          </div>

          <button
            v-for="(c, i) in cards"
            :key="c.end"
            class="entry"
            :class="c.end"
            type="button"
            @click="enter(c)"
          >
            <span class="idx">0{{ i + 1 }}</span>
            <span class="ico"><AppIcon :name="c.icon" :size="22" /></span>
            <span class="body">
              <span class="title-row">
                <b>{{ c.title }}</b>
                <span class="role">{{ c.roleLabel }}</span>
              </span>
              <span class="desc">{{ c.sub }}</span>
              <span class="state">
                <i class="dot" :class="{ on: sessions[c.end].user }"></i>
                <template v-if="sessions[c.end].user">
                  {{ sessions[c.end].user.real_name || sessions[c.end].user.username }}
                </template>
                <template v-else>{{ c.demo }}</template>
              </span>
            </span>
            <span class="go"><AppIcon name="arrow-right" :size="18" /></span>
          </button>

          <p class="entries-note">
            演示账号已写在每个入口下方；登录后可在页面顶部退出或切换角色。
          </p>
        </section>
      </div>

      <footer class="portal-foot">
        <span>Spring Boot + Vue 3</span>
        <span class="sep"></span>
        <span>只做校园内互助，不涉及现金交易</span>
      </footer>
    </div>
  </div>
</template>

<script setup>
import { computed, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { clearAllSessions, sessionOf } from '../store/auth'
import { appConfig } from '../store/appConfig'
import AppIcon from '../components/AppIcon.vue'

const router = useRouter()

const cards = [
  {
    end: 'app',
    icon: 'cap',
    title: '学生端',
    sub: '移动端 · 找任务 / 接单 / 发布',
    roleLabel: '在校学生',
    demo: '演示账号 stu01 / 123456'
  },
  {
    end: 'elder',
    icon: 'cane',
    title: '适老端',
    sub: '大字高对比 · 按住说话即可求助',
    roleLabel: '退休教职工',
    demo: '演示账号 elder01 / 123456'
  },
  {
    end: 'admin',
    icon: 'sliders',
    title: '管理端',
    sub: '桌面端 · AI 配置 / 复核 / 治理',
    roleLabel: '平台管理员',
    demo: '演示账号 admin / admin123'
  }
]

const sessions = reactive({ app: sessionOf('app'), elder: sessionOf('elder'), admin: sessionOf('admin') })
const hasAnySession = computed(() => Object.values(sessions).some((s) => s.user))

function enter(card) {
  const home = { app: '/app/square', elder: '/elder/home', admin: '/admin/dashboard' }
  const login = { app: '/app/login', elder: '/elder/login', admin: '/admin/login' }
  router.push(sessions[card.end].user ? home[card.end] : login[card.end])
}

function logoutAll() {
  clearAllSessions()
  Object.keys(sessions).forEach((k) => {
    sessions[k] = { token: '', user: null }
  })
}
</script>

<style scoped>
.portal {
  min-height: 100vh;
  background: #0c1517;
  color: #e6efec;
  padding: 40px 32px 28px;
  position: relative;
  overflow: hidden;
}
.portal::before {
  content: '';
  position: absolute;
  inset: 0;
  background:
    radial-gradient(680px 340px at 12% -10%, rgba(47, 163, 154, 0.16), transparent 70%),
    radial-gradient(520px 300px at 96% 100%, rgba(212, 170, 94, 0.08), transparent 70%);
  pointer-events: none;
}
.portal-inner {
  position: relative;
  max-width: 1120px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  min-height: calc(100vh - 68px);
}

.brand { display: flex; align-items: center; gap: 14px; }
.brand-mark {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  font-size: 19px;
  font-weight: 700;
  color: #0c1517;
  background: #d9c08a;
  letter-spacing: 0;
}
.brand-meta { display: flex; flex-direction: column; gap: 2px; }
.eyebrow { font-size: 13px; font-weight: 600; letter-spacing: .4px; color: #dfeae7; }
.version { font-size: 11.5px; color: #7d9693; letter-spacing: .3px; }

.portal-body {
  flex: 1;
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(420px, .95fr);
  gap: 72px;
  align-items: center;
  padding: 40px 0 30px;
}

.intro h1 {
  font-size: clamp(30px, 3.4vw, 44px);
  line-height: 1.3;
  font-weight: 700;
  letter-spacing: -.5px;
}
.lede {
  margin-top: 18px;
  max-width: 460px;
  font-size: 14.5px;
  line-height: 1.85;
  color: #a9c0bc;
}
.facts {
  margin-top: 34px;
  border-top: 1px solid rgba(255, 255, 255, .09);
  max-width: 470px;
}
.facts li {
  display: flex;
  gap: 18px;
  padding: 13px 0;
  border-bottom: 1px solid rgba(255, 255, 255, .07);
  font-size: 13px;
}
.facts b { flex: none; width: 86px; font-weight: 600; color: #dfeae7; }
.facts span { color: #8fa8a4; line-height: 1.6; }

.flow {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  margin-top: 22px;
  font-size: 12px;
  color: #9db3af;
}
.flow-label {
  font-size: 10.5px;
  letter-spacing: 1.2px;
  color: #6f8a87;
  margin-right: 4px;
}
.flow i { display: inline-flex; color: #4f6a67; }

.intro-foot { margin-top: 18px; min-height: 20px; }
.hint { font-size: 12px; color: #6f8a87; }
.link-btn {
  font-size: 12.5px;
  color: #d9c08a;
  border-bottom: 1px solid rgba(217, 192, 138, .4);
  padding-bottom: 1px;
}
.link-btn:hover { color: #f0dcb4; }

.entries { display: flex; flex-direction: column; }
.entries-head {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 11.5px;
  letter-spacing: 1.6px;
  color: #6f8a87;
  margin-bottom: 14px;
}
.entries-head .line { flex: 1; height: 1px; background: rgba(255, 255, 255, .1); }

.entry {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  width: 100%;
  text-align: left;
  padding: 18px 16px;
  border: 1px solid rgba(255, 255, 255, .1);
  border-radius: 12px;
  background: rgba(22, 36, 39, .55);
  margin-bottom: 10px;
  transition: border-color .16s, background .16s, transform .16s;
}
.entry:hover {
  background: rgba(28, 46, 49, .8);
  border-color: rgba(255, 255, 255, .2);
  transform: translateY(-1px);
}
.entry.app:hover { border-color: rgba(47, 163, 154, .55); }
.entry.elder:hover { border-color: rgba(200, 150, 60, .5); }
.entry.admin:hover { border-color: rgba(120, 170, 180, .5); }

.idx {
  font-size: 11px;
  color: #5d7572;
  font-variant-numeric: tabular-nums;
  padding-top: 4px;
  width: 18px;
  flex: none;
}
.ico {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  flex: none;
  border-radius: 9px;
  background: rgba(47, 163, 154, .14);
  color: #5fc7bc;
}
.entry.elder .ico { background: rgba(200, 150, 60, .14); color: #d8b271; }
.entry.admin .ico { background: rgba(140, 190, 200, .12); color: #a7c6cc; }

.body { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
.title-row { display: flex; align-items: center; gap: 9px; }
.title-row b { font-size: 16px; font-weight: 600; letter-spacing: .2px; }
.role {
  font-size: 10.5px;
  color: #8fa8a4;
  border: 1px solid rgba(255, 255, 255, .14);
  border-radius: 4px;
  padding: 1px 6px;
}
.desc { font-size: 12.5px; color: #8fa8a4; }
.state {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 4px;
  font-size: 11.5px;
  color: #6f8a87;
  font-variant-numeric: tabular-nums;
}
.dot { width: 6px; height: 6px; border-radius: 50%; background: #3f5654; }
.dot.on { background: #4cd996; }

.go {
  flex: none;
  align-self: center;
  color: #6f8a87;
  transition: transform .16s, color .16s;
}
.entry:hover .go { transform: translateX(3px); color: #dfeae7; }

.entries-note { margin-top: 6px; font-size: 11.5px; color: #5d7572; line-height: 1.7; }

.portal-foot {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-top: 18px;
  border-top: 1px solid rgba(255, 255, 255, .07);
  font-size: 11.5px;
  color: #5d7572;
}
.portal-foot .sep { width: 3px; height: 3px; border-radius: 50%; background: #3f5654; }

@media (max-width: 960px) {
  .portal { padding: 28px 20px 22px; }
  .portal-body { grid-template-columns: 1fr; gap: 34px; padding: 26px 0 20px; }
  .intro h1 { font-size: 30px; }
  .facts { margin-top: 24px; }
}
</style>
