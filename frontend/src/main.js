import { createApp } from 'vue'
import { createRouter, createWebHashHistory } from 'vue-router'
import App from './App.vue'
import Home from './views/Home.vue'
import './style.css'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', component: Home },
    { path: '/user', component: () => import('./views/user/index.vue') },
    { path: '/health', component: () => import('./views/health/index.vue') },
    { path: '/message', component: () => import('./views/message/index.vue') },
    { path: '/analysis', component: () => import('./views/analysis/index.vue') },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ]
})

createApp(App).use(router).mount('#app')
