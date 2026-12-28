<template>
  <header>
    <div class="wrap">
      <RouterLink class="brand" to="/">
        <svg width="36" height="36" viewBox="0 0 36 36" aria-hidden="true">
          <rect width="36" height="36" rx="11" fill="#11665b"/>
          <path d="M6 18h7l3-8 4 16 3-8h7" stroke="white" stroke-width="2.4" fill="none" stroke-linejoin="round"/>
        </svg>
        邻安
      </RouterLink>
      <span>社区智慧养老健康监测平台</span>
    </div>
  </header>
  <main class="wrap">
    <RouterLink v-if="$route.path !== '/'" to="/">← 返回工作台</RouterLink>
    <RouterView />
  </main>
</template>
