import { globalIgnores } from 'eslint/config'
import { defineConfigWithVueTs, vueTsConfigs } from '@vue/eslint-config-typescript'
import pluginVue from 'eslint-plugin-vue'
import pluginVitest from '@vitest/eslint-plugin'
import pluginOxlint from 'eslint-plugin-oxlint'
import skipFormatting from 'eslint-config-prettier/flat'
import storybook from 'eslint-plugin-storybook'
import { importX } from 'eslint-plugin-import-x'
import { createTypeScriptImportResolver } from 'eslint-import-resolver-typescript'

// To allow more languages other than `ts` in `.vue` files, uncomment the following lines:
// import { configureVueProject } from '@vue/eslint-config-typescript'
// configureVueProject({ scriptLangs: ['ts', 'tsx'] })
// More info at https://github.com/vuejs/eslint-config-typescript/#advanced-setup

export default defineConfigWithVueTs(
  {
    name: 'app/files-to-lint',
    files: ['**/*.{vue,ts,mts,tsx}'],
  },

  globalIgnores([
    '**/dist/**',
    '**/dist-ssr/**',
    '**/coverage/**',
    'storybook-static/**',
    // openapi-typescript가 만든 파일은 손으로 고치지 않는다 (FE 컨벤션 6절)
    'src/shared/api/schema.d.ts',
  ]),

  ...storybook.configs['flat/recommended'],

  ...pluginVue.configs['flat/essential'],
  vueTsConfigs.recommended,

  {
    ...pluginVitest.configs.recommended,
    files: ['src/**/*.spec.ts'],
  },

  ...pluginOxlint.buildFromOxlintConfigFile('.oxlintrc.json'),

  // FE 컨벤션 2절 추가 규칙
  {
    name: 'app/convention',
    plugins: { 'import-x': importX },
    settings: {
      'import-x/resolver-next': [createTypeScriptImportResolver({ alwaysTryTypes: true })],
    },
    rules: {
      'no-console': ['error', { allow: ['error'] }],
      '@typescript-eslint/no-explicit-any': 'error',
      'no-restricted-imports': [
        'error',
        {
          paths: [
            {
              name: 'axios',
              message: 'API 호출은 shared/api의 http 인스턴스로만 한다 (FE 컨벤션 6절).',
            },
          ],
          patterns: [
            {
              group: ['@/features/*/*', '**/features/*/*'],
              message:
                "다른 도메인은 '@/features/<도메인>'(그 도메인의 index.ts)으로만 import한다 (FE 컨벤션 3절).",
            },
          ],
        },
      ],
      'import-x/no-extraneous-dependencies': [
        'error',
        {
          devDependencies: [
            '**/*.spec.ts',
            '**/*.stories.ts',
            '**/*.mdx',
            '.storybook/**',
            '*.config.ts',
          ],
        },
      ],
    },
  },

  // axios는 shared/api 안에서만 쓴다
  {
    name: 'app/shared-api',
    files: ['src/shared/api/**'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              group: ['@/features/*/*', '**/features/*/*'],
              message:
                "다른 도메인은 '@/features/<도메인>'(그 도메인의 index.ts)으로만 import한다 (FE 컨벤션 3절).",
            },
          ],
        },
      ],
    },
  },

  skipFormatting,
)
