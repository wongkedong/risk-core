<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import { createAdminUser, updateAdminUser } from './api';
import { canChangeUserRole, canToggleUserEnabled } from './userAuthGuard';
import type { AdminUserDto } from './types';

const props = defineProps<{
  visible: boolean;
  editing: AdminUserDto | null;
  currentUserId: number | null;
}>();
const emit = defineEmits<{ 'update:visible': [value: boolean]; saved: [] }>();

const saving = ref(false);
const isEdit = computed(() => props.editing !== null);
const isSelf = computed(() => !canToggleUserEnabled(
  { id: props.editing?.id ?? -1 }, props.currentUserId));

const form = reactive({
  username: '',
  password: '',
  realName: '',
  roleCode: 'USER',
  dataScope: 'ASSIGNED',
  enabled: 1,
});

watch(() => props.visible, (visible) => {
  if (!visible) return;
  const editing = props.editing;
  form.username = editing?.username ?? '';
  form.password = '';
  form.realName = editing?.realName ?? '';
  form.roleCode = editing?.roleCode ?? 'USER';
  form.dataScope = editing?.dataScope ?? 'ASSIGNED';
  form.enabled = editing?.enabled ?? 1;
});

watch(() => form.roleCode, (role) => {
  if (!isEdit.value) {
    form.dataScope = role === 'ADMIN' ? 'ALL' : 'ASSIGNED';
  }
});

function handleSubmit(): void {
  const username = form.username.trim();
  const realName = form.realName.trim();
  if (!isEdit.value && !/^[A-Za-z0-9_]{1,64}$/.test(username)) {
    ElMessage.warning('用户名需为 1~64 位字母或数字或下划线');
    return;
  }
  if (!isEdit.value && (form.password.length < 6 || form.password.length > 64)) {
    ElMessage.warning('密码长度需在 6 到 64 之间');
    return;
  }
  if (!['ADMIN', 'USER'].includes(form.roleCode)) {
    ElMessage.warning('角色仅允许 ADMIN 或 USER');
    return;
  }
  if (!['ALL', 'ASSIGNED'].includes(form.dataScope)) {
    ElMessage.warning('数据范围仅允许 ALL 或 ASSIGNED');
    return;
  }
  if (isSelf.value && (form.roleCode !== 'ADMIN' || form.enabled === 0)) {
    ElMessage.warning('不可禁用或降级当前登录账号');
    return;
  }
  void submit(username, realName);
}

async function submit(username: string, realName: string): Promise<void> {
  saving.value = true;
  try {
    if (isEdit.value && props.editing) {
      await updateAdminUser(props.editing.id, {
        realName: realName || null,
        roleCode: form.roleCode,
        dataScope: form.dataScope,
        enabled: form.enabled,
      });
      ElMessage.success('用户信息已更新');
    } else {
      await createAdminUser({
        username,
        password: form.password,
        realName: realName || null,
        roleCode: form.roleCode,
        dataScope: form.dataScope,
        enabled: form.enabled,
      });
      ElMessage.success('用户已新增');
    }
    emit('saved');
    emit('update:visible', false);
  } catch {
    // core/http.ts 已统一提示错误（含防自锁与末位管理员 400 提示）
  } finally {
    saving.value = false;
  }
}

const visibleProxy = computed({
  get: () => props.visible,
  set: (value: boolean) => emit('update:visible', value),
});
</script>

<template>
  <el-dialog
    v-model="visibleProxy"
    :title="isEdit ? '编辑账号' : '新增账号'"
    width="520px"
    :close-on-click-modal="false"
  >
    <el-form label-width="96px" size="small">
      <el-form-item label="登录账号">
        <el-input v-model="form.username" :disabled="isEdit" maxlength="64" placeholder="字母数字下划线" />
      </el-form-item>
      <el-form-item v-if="!isEdit" label="初始密码">
        <el-input v-model="form.password" type="password" show-password maxlength="64" placeholder="6~64 位密码" />
      </el-form-item>
      <el-form-item label="姓名">
        <el-input v-model="form.realName" maxlength="64" />
      </el-form-item>
      <el-form-item label="角色">
        <el-select
          v-model="form.roleCode"
          class="full-width"
          :disabled="!canChangeUserRole({ id: props.editing?.id ?? -1 }, currentUserId)"
        >
          <el-option value="ADMIN" label="管理员（ADMIN）" />
          <el-option value="USER" label="普通用户（USER）" />
        </el-select>
        <span v-if="isSelf" class="form-hint">不可降级当前登录账号</span>
      </el-form-item>
      <el-form-item label="数据范围">
        <el-select v-model="form.dataScope" class="full-width">
          <el-option value="ALL" label="全部组合（ALL）" />
          <el-option value="ASSIGNED" label="指定组合（ASSIGNED）" />
        </el-select>
      </el-form-item>
      <el-form-item label="启用状态">
        <el-switch
          v-model="form.enabled"
          :active-value="1"
          :inactive-value="0"
          :disabled="isSelf"
        />
        <span v-if="isSelf" class="form-hint">不可禁用当前登录账号</span>
      </el-form-item>
      <p v-if="!isEdit" class="form-tip">
        默认策略：ADMIN 默认全部组合，USER 默认指定组合；创建后可在「组合授权」中继续调整。
      </p>
    </el-form>
    <template #footer>
      <el-button size="small" @click="visibleProxy = false">取消</el-button>
      <el-button size="small" type="primary" :loading="saving" @click="handleSubmit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.full-width { width: 100%; }
.form-hint { display: block; font-size: 12px; color: var(--color-muted); }
.form-tip { margin: 0; font-size: 12px; color: var(--color-muted); line-height: 1.6; }
</style>
