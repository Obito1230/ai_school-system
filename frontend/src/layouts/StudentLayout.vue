<template>
  <div class="stu-app">
    <div class="stu-shell">
      <router-view />
      <nav class="stu-tabbar">
        <router-link to="/app/square" class="stu-tab">
          <svg class="ico" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M4 10.5 12 4l8 6.5V19a1 1 0 0 1-1 1h-4v-5H9v5H5a1 1 0 0 1-1-1z" />
          </svg>
          <span>广场</span>
        </router-link>
        <router-link to="/app/publish" class="stu-tab">
          <svg class="ico" viewBox="0 0 24 24" aria-hidden="true">
            <circle cx="12" cy="12" r="8.2" />
            <path d="M12 8.4v7.2M8.4 12h7.2" />
          </svg>
          <span>发布</span>
        </router-link>
        <router-link to="/app/ai" class="stu-tab">
          <svg class="ico" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M20 12.4c0 3.7-3.6 6.7-8 6.7-1 0-2-.15-2.9-.42L5 20l1.2-3.1C4.8 15.7 4 14.1 4 12.4 4 8.7 7.6 5.7 12 5.7s8 3 8 6.7Z" />
            <path d="M9.2 12.2h.01M12 12.2h.01M14.8 12.2h.01" stroke-linecap="round" stroke-width="2.2" />
          </svg>
          <span>AI助手</span>
        </router-link>
        <router-link to="/app/me" class="stu-tab">
          <svg class="ico" viewBox="0 0 24 24" aria-hidden="true">
            <circle cx="12" cy="8.6" r="3.4" />
            <path d="M5.2 19.2c.9-3 3.6-4.6 6.8-4.6s5.9 1.6 6.8 4.6" stroke-linecap="round" />
          </svg>
          <span>我的</span>
        </router-link>
      </nav>
    </div>
  </div>
</template>
