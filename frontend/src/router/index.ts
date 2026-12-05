import { createRouter, createWebHistory } from "vue-router"
import HomeView from "../views/HomeView.vue"

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: "/", name: "home", component: HomeView },
    { path: "/dev/kit", name: "dev-kit", component: () => import("@/features/dev/DevKitView.vue") },
  ],
})

export default router
