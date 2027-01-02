import { createApp } from 'vue';
import { createPinia } from 'pinia';
import ElementPlus, { ElMessage } from 'element-plus';
import zhCn from 'element-plus/es/locale/lang/zh-cn';
import 'element-plus/dist/index.css';
import App from './App.vue';
import router from './router';
import { configureNotifier } from './core/notify';
import { useAuthStore } from './stores/auth';
import './styles/base.css';

const app = createApp(App);
const pinia = createPinia();
app.use(pinia);

configureNotifier({
  warning: (message) => ElMessage.warning(message),
  error: (message) => ElMessage.error(message),
});

useAuthStore(pinia).installHttpAuth(() => {
  if (router.currentRoute.value.path !== '/login') {
    void router.replace('/login');
  }
});

app.use(router);
app.use(ElementPlus, { locale: zhCn });
app.mount('#app');
