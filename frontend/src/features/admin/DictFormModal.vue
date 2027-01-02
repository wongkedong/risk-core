<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import { createAdminDict, updateAdminDict } from './api';
import type { AdminDictItemDto, SaveAdminDictPayload } from './types';

const props = defineProps<{
  visible: boolean;
  editing: AdminDictItemDto | null;
  /** 已有字典类型列表：弹窗内可直接选择或输入新类型创建新分组。 */
  dictTypes: string[];
  /** 新增时预选的字典类型（来自左侧当前选中分组）。 */
  defaultDictType?: string;
}>();
const emit = defineEmits<{ 'update:visible': [value: boolean]; saved: [SaveAdminDictPayload] }>();

const saving = ref(false);
const isEdit = computed(() => props.editing !== null);

const form = reactive<SaveAdminDictPayload>({
  dictType: '',
  dictCode: '',
  dictLabel: '',
  sortOrder: 0,
  enabled: 1,
  remark: null,
});

watch(() => props.visible, (visible) => {
  if (!visible) return;
  const editing = props.editing;
  form.dictType = editing?.dictType ?? (props.defaultDictType ?? '');
  form.dictCode = editing?.dictCode ?? '';
  form.dictLabel = editing?.dictLabel ?? '';
  form.sortOrder = editing?.sortOrder ?? 0;
  form.enabled = editing?.enabled ?? 1;
  form.remark = editing?.remark ?? null;
});

function handleSubmit(): void {
  const dictType = form.dictType.trim().toUpperCase();
  const dictCode = form.dictCode.trim();
  const dictLabel = form.dictLabel.trim();
  if (!/^[A-Za-z0-9_]+$/.test(dictType)) {
    ElMessage.warning('字典类型仅允许字母数字与下划线');
    return;
  }
  if (!dictCode || !dictLabel) {
    ElMessage.warning('字典编码与中文标签不能为空');
    return;
  }
  void submit({
    dictType,
    dictCode,
    dictLabel,
    sortOrder: form.sortOrder ?? 0,
    enabled: form.enabled ?? 1,
    remark: form.remark?.trim() ? form.remark.trim() : null,
  });
}

async function submit(payload: SaveAdminDictPayload): Promise<void> {
  saving.value = true;
  try {
    if (isEdit.value && props.editing) {
      await updateAdminDict(props.editing.id, payload);
      ElMessage.success('字典项已更新');
    } else {
      await createAdminDict(payload);
      ElMessage.success('字典项已新增');
    }
    emit('saved', payload);
    emit('update:visible', false);
  } catch {
    // core/http.ts 已统一提示错误（重复码 400 / 越权 403 等）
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
  <el-dialog v-model="visibleProxy" :title="isEdit ? '编辑字典项' : '新增字典项'" width="520px" :close-on-click-modal="false">
    <el-form label-width="100px" size="small">
      <el-form-item label="字典类型">
        <el-select
          v-model="form.dictType"
          filterable
          allow-create
          default-first-option
          :disabled="isEdit"
          placeholder="选择已有类型或输入新类型"
          class="dict-type-select"
        >
          <el-option v-for="dictType in dictTypes" :key="dictType" :value="dictType" :label="dictType" />
        </el-select>
        <span class="form-hint">{{ isEdit ? '编辑时字典类型不可变更' : '输入新类型将创建新字典分组（如 IS_CANCEL）' }}</span>
      </el-form-item>
      <el-form-item label="字典编码"><el-input v-model="form.dictCode" :disabled="isEdit" maxlength="64" /></el-form-item>
      <el-form-item label="中文标签"><el-input v-model="form.dictLabel" maxlength="128" /></el-form-item>
      <el-form-item label="排序"><el-input-number v-model="form.sortOrder" :min="0" :max="9999" /></el-form-item>
      <el-form-item label="启用状态"><el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" /></el-form-item>
      <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="2" maxlength="256" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button size="small" @click="visibleProxy = false">取消</el-button>
      <el-button size="small" type="primary" :loading="saving" @click="handleSubmit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.dict-type-select { width: 100%; }
.form-hint { display: block; font-size: 12px; color: var(--color-muted); }
</style>
