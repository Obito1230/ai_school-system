import { createRouter, createWebHistory } from 'vue-router'
import { activateEnd, auth, clearSession, endFromPath, isLoggedIn } from '../store/auth'

const StudentLayout = () => import('../layouts/StudentLayout.vue')
const ElderLayout = () => import('../layouts/ElderLayout.vue')
const AdminLayout = () => import('../layouts/AdminLayout.vue')

/** 每端允许的角色，与登录页校验保持一致。 */
const END_ROLE = { app: 'student', elder: 'senior', admin: 'admin' }

const routes = [
  // 三端总入口：先选端，再进各自登录页（避免 "/" 直接落到学生端）
  { path: '/', name: 'portal', component: () => import('../views/PortalView.vue'), meta: { public: true } },

  // 三个端的根入口（带结尾斜杠）：必须显式声明。
  // Vue Router 的父路由（含空子路由 redirect）不会自动把 "/elder/" 归一化为 "/elder"，
  // 缺少这三条会被兜底路由接住并跳到学生端——历史 bug 的根因。
  { path: '/app/', redirect: '/app/square' },
  { path: '/elder/', redirect: '/elder/home' },
  { path: '/admin/', redirect: '/admin/dashboard' },

  // ---------------- 学生端 ----------------
  { path: '/app/login', name: 'student-login', component: () => import('../views/student/LoginView.vue'), meta: { public: true } },
  {
    path: '/app',
    component: StudentLayout,
    children: [
      { path: '', redirect: 'square' },
      { path: 'square', name: 'student-square', component: () => import('../views/student/SquareView.vue') },
      { path: 'publish', name: 'student-publish', component: () => import('../views/student/PublishView.vue') },
      { path: 'order/:id', name: 'student-order', component: () => import('../views/student/OrderView.vue') },
      { path: 'me', name: 'student-me', component: () => import('../views/student/MeView.vue') },
      { path: 'ai', name: 'student-ai', component: () => import('../views/student/AiView.vue') }
    ]
  },

  // ---------------- 适老化端 ----------------
  { path: '/elder/login', name: 'elder-login', component: () => import('../views/elder/ElderLogin.vue'), meta: { public: true } },
  {
    path: '/elder',
    component: ElderLayout,
    children: [
      { path: '', redirect: 'home' },
      { path: 'home', name: 'elder-home', component: () => import('../views/elder/ElderHome.vue') },
      { path: 'ask', name: 'elder-ask', component: () => import('../views/elder/ElderAsk.vue') },
      { path: 'mine', name: 'elder-mine', component: () => import('../views/elder/ElderMine.vue') },
      { path: 'credit', name: 'elder-credit', component: () => import('../views/elder/ElderCredit.vue') },
      { path: 'order/:id', name: 'elder-order', component: () => import('../views/elder/ElderOrder.vue') }
    ]
  },

  // ---------------- 管理端 ----------------
  { path: '/admin/login', name: 'admin-login', component: () => import('../views/admin/AdminLogin.vue'), meta: { public: true } },
  {
    path: '/admin',
    component: AdminLayout,
    meta: { admin: true },
    children: [
      { path: '', redirect: 'dashboard' },
      { path: 'dashboard', name: 'admin-dashboard', component: () => import('../views/admin/DashboardView.vue') },
      { path: 'review', name: 'admin-review', component: () => import('../views/admin/ReviewView.vue') },
      { path: 'orders', name: 'admin-orders', component: () => import('../views/admin/OrdersView.vue') },
      { path: 'official', name: 'admin-official', component: () => import('../views/admin/OfficialView.vue') },
      { path: 'appeals', name: 'admin-appeals', component: () => import('../views/admin/AppealsView.vue') },
      { path: 'risk-rules', name: 'admin-risk', component: () => import('../views/admin/RiskRulesView.vue') },
      { path: 'credit-rules', name: 'admin-credit', component: () => import('../views/admin/CreditRulesView.vue') },
      { path: 'users', name: 'admin-users', component: () => import('../views/admin/UsersView.vue') },
      { path: 'audit', name: 'admin-audit', component: () => import('../views/admin/AuditView.vue') },
      { path: 'ai-config', name: 'admin-ai-config', component: () => import('../views/admin/AiConfigView.vue') }
    ]
  },

  { path: '/:pathMatch(.*)*', redirect: (to) => loginPathFor(to.path) }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

export function loginPathFor(path) {
  if (String(path).startsWith('/admin')) return '/admin/login'
  if (String(path).startsWith('/elder')) return '/elder/login'
  return '/app/login'
}

router.beforeEach((to) => {
  // 关键：先切到目标端的独立登录态，后续请求才会带对 token
  const end = endFromPath(to.path)
  activateEnd(end)

  if (to.meta.public) {
    return true
  }
  if (!isLoggedIn(end)) {
    return { path: loginPathFor(to.path), query: { redirect: to.fullPath } }
  }

  // 每端只接受自己的角色，防止串端后看到不相干的界面
  const role = (auth.user && auth.user.role) || ''
  if (role !== END_ROLE[end]) {
    clearSession(end)
    return {
      path: loginPathFor(to.path),
      query: { redirect: to.fullPath, wrongEnd: '1' }
    }
  }
  return true
})

export default router
