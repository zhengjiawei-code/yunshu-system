import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'element-plus/dist/index.css'

import App from './App.vue'
import router from './router'
import { setupRouterGuard } from './router/guard'
import './styles/index.scss'

const app = createApp(App)

app.use(createPinia())

setupRouterGuard(router)
app.use(router)

app.mount('#app')
