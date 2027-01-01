import { readdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import js from '@eslint/js';
import vuePlugin from 'eslint-plugin-vue';
import vueParser from 'vue-eslint-parser';
import tseslint from 'typescript-eslint';

// 自动发现业务切片目录，新增 features/<slice> 时无需手改 ESLint 配置
const FEATURE_DIR = join(dirname(fileURLToPath(import.meta.url)), 'src', 'features');
const FEATURE_SLICES = readdirSync(FEATURE_DIR, { withFileTypes: true })
  .filter((entry) => entry.isDirectory())
  .map((entry) => entry.name)
  .sort();

const noAxiosPatterns = [
  {
    group: ['axios', 'axios/**'],
    message: 'FE-03: 仅 src/core/http.ts 允许 import axios，请通过 @/core/http 发起请求。',
  },
];

const noComponentHttpPatterns = [
  ...noAxiosPatterns,
  {
    group: ['@/core/http', '@/core/http.ts', '**/core/http', '**/core/http.ts'],
    message: 'FE-03: 组件严禁直接发送 HTTP 请求，请通过 stores 或 features 切片调用。',
  },
  {
    group: ['@/features', '@/features/**', '../features', '../features/**', '../../features', '../../features/**'],
    message: 'FE-03: components 严禁导入 features 业务切片。',
  },
];

const coreNoFrameworkPatterns = [
  {
    group: ['vue', 'vue/**', 'vue-router', 'vue-router/**', 'pinia', 'pinia/**'],
    message: 'FE-03: core 严禁依赖 Vue/Vue Router/Pinia 等框架视图层。',
  },
  {
    group: [
      '@/stores', '@/stores/**', '@/components', '@/components/**', '@/features', '@/features/**',
      '../stores', '../stores/**', '../../stores', '../../stores/**',
      '../components', '../components/**', '../../components', '../../components/**',
      '../features', '../features/**', '../../features', '../../features/**',
    ],
    message: 'FE-03: core 严禁依赖 stores/components/features 上层。',
  },
];

const noStoreFeaturePatterns = [
  ...noAxiosPatterns,
  {
    group: [
      '@/features', '@/features/**',
      '../features', '../features/**', '../../features', '../../features/**',
    ],
    message: 'FE-03: stores 严禁反向依赖 features 业务切片。',
  },
];

function sliceNoRestrictedImports(otherSlices) {
  const patterns = [...noAxiosPatterns];
  for (const slice of otherSlices) {
    patterns.push({
      group: [
        `@/features/${slice}`,
        `@/features/${slice}/**`,
        `../${slice}`,
        `../${slice}/**`,
        `../../${slice}`,
        `../../${slice}/**`,
      ],
      message: `FE-02: 严禁 features 同级切片互相 import（目标切片：${slice}）。`,
    });
  }
  return ['error', { patterns }];
}

export default tseslint.config(
  { ignores: ['dist/**', 'node_modules/**', 'coverage/**'] },
  js.configs.recommended,
  ...vuePlugin.configs['flat/recommended'],
  {
    files: ['**/*.{ts,vue}'],
    plugins: {
      '@typescript-eslint': tseslint.plugin,
    },
    rules: {
      'no-undef': 'off',
      'no-unused-vars': 'off',
      '@typescript-eslint/no-explicit-any': 'error',
      '@typescript-eslint/no-unused-vars': 'error',
    },
  },
  {
    files: ['**/*.ts'],
    languageOptions: {
      parser: tseslint.parser,
      parserOptions: {
        ecmaVersion: 'latest',
        sourceType: 'module',
      },
    },
  },
  {
    files: ['**/*.vue'],
    languageOptions: {
      parser: vueParser,
      parserOptions: {
        parser: tseslint.parser,
        ecmaVersion: 'latest',
        sourceType: 'module',
      },
    },
    rules: {
      'vue/multi-word-component-names': 'off',
      // 纯排版类规则与 FE-04（.vue 软上限 300 行）冲突：强制属性换行会使模板行数膨胀 40%+，
      // 权衡后显式关闭以下 6 条格式规则，保留全部功能红线（no-explicit-any / no-restricted-imports 等）。
      'vue/max-attributes-per-line': 'off',
      'vue/singleline-html-element-content-newline': 'off',
      'vue/first-attribute-linebreak': 'off',
      'vue/html-indent': 'off',
      'vue/html-closing-bracket-newline': 'off',
      'vue/attributes-order': 'off',
    },
  },
  {
    files: ['src/**/*.{ts,vue}'],
    ignores: ['src/core/http.ts'],
    rules: {
      'no-restricted-imports': ['error', { patterns: noAxiosPatterns }],
    },
  },
  {
    files: ['src/components/**/*.{ts,vue}'],
    rules: {
      'no-restricted-imports': ['error', { patterns: noComponentHttpPatterns }],
    },
  },
  {
    files: ['src/stores/**/*.{ts,vue}'],
    rules: {
      'no-restricted-imports': ['error', { patterns: noStoreFeaturePatterns }],
    },
  },
  {
    files: ['src/core/**/*.{ts,vue}'],
    ignores: ['src/core/http.ts'],
    rules: {
      'no-restricted-imports': ['error', {
        patterns: [...noAxiosPatterns, ...coreNoFrameworkPatterns],
      }],
    },
  },
  ...FEATURE_SLICES.map((slice) => ({
    files: [`src/features/${slice}/**/*.{ts,vue}`],
    rules: {
      'no-restricted-imports': sliceNoRestrictedImports(
        FEATURE_SLICES.filter((other) => other !== slice),
      ),
    },
  })),
);
