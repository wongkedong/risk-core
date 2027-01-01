<script setup lang="ts">
import { reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { getDefaultHomePath } from '@/core/navigation';
import { ApiError } from '@/core/types';
import { useAuthStore } from '@/stores/auth';
import { loginApi } from './api';
import type { LoginRequest } from './types';

const router = useRouter();
const authStore = useAuthStore();
const formRef = ref<FormInstance>();
const submitting = ref(false);
const errorMessage = ref('');

const form = reactive<LoginRequest>({
  username: '',
  password: '',
});

const rules: FormRules<LoginRequest> = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
};

async function handleSubmit(): Promise<void> {
  errorMessage.value = '';
  const valid = await formRef.value?.validate().catch(() => false);
  if (!valid) {
    return;
  }
  submitting.value = true;
  try {
    const response = await loginApi({
      username: form.username.trim(),
      password: form.password,
    });
    authStore.setSession(response);
    await router.replace(getDefaultHomePath());
  } catch (error: unknown) {
    errorMessage.value = error instanceof ApiError ? error.message : '登录失败，请稍后重试';
    ElMessage.error(errorMessage.value);
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-header">
        <div class="brand-mark">
          RA
        </div>
        <h1>风险绩效分析系统</h1>
        <p>组合风险与绩效分析工作台</p>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="login-form"
        @keyup.enter="handleSubmit"
      >
        <el-form-item
          label="用户名"
          prop="username"
        >
          <el-input
            v-model="form.username"
            placeholder="请输入用户名"
            autocomplete="username"
            size="large"
          />
        </el-form-item>
        <el-form-item
          label="密码"
          prop="password"
        >
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            autocomplete="current-password"
            show-password
            size="large"
          />
        </el-form-item>

        <div
          v-if="errorMessage"
          class="login-error"
          role="alert"
        >
          {{ errorMessage }}
        </div>

        <el-button
          type="primary"
          size="large"
          class="login-submit"
          :loading="submitting"
          @click="handleSubmit"
        >
          登录
        </el-button>
      </el-form>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: var(--color-canvas);
}

.login-card {
  width: 100%;
  max-width: 400px;
  padding: 36px 32px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 8px;
  box-shadow: 0 4px 20px rgba(30, 41, 59, 0.06);
}

.login-header {
  text-align: center;
  margin-bottom: 28px;
}

.brand-mark {
  width: 44px;
  height: 44px;
  margin: 0 auto 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 6px;
  background: var(--color-primary);
  color: #ffffff;
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 1px;
}

.login-header h1 {
  margin: 0 0 6px;
  font-size: 20px;
  font-weight: 600;
  color: var(--color-ink);
}

.login-header p {
  margin: 0;
  font-size: 13px;
  color: var(--color-muted);
}

.login-form :deep(.el-form-item__label) {
  color: var(--color-ink);
  font-weight: 500;
}

.login-error {
  margin-bottom: 12px;
  padding: 8px 12px;
  border: 1px solid #fecaca;
  border-radius: 4px;
  background: #fef2f2;
  color: #b91c1c;
  font-size: 13px;
}

.login-submit {
  width: 100%;
  margin-top: 4px;
}
</style>
