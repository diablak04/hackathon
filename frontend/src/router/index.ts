import { createRouter, createWebHistory } from "vue-router"
import HomeView from "../views/HomeView.vue"

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: "/", name: "home", component: HomeView },
    // nieznany adres (np. po zlym przekierowaniu) -> ekran glowny zamiast czarnego ekranu
    { path: "/:pathMatch(.*)*", redirect: "/" },
  ],
})

export default router
