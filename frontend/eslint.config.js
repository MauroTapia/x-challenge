import js from '@eslint/js'
import globals from 'globals'
import reactHooks from 'eslint-plugin-react-hooks'
import tseslint from 'typescript-eslint'

export default tseslint.config(
  { ignores: ['dist', 'coverage', 'playwright-report', 'test-results', 'src/api/schema.d.ts'] },
  {
    files: ['**/*.{ts,tsx}'],
    extends: [js.configs.recommended, ...tseslint.configs.recommended],
    languageOptions: { globals: globals.browser },
    plugins: { 'react-hooks': reactHooks },
    rules: {
      ...reactHooks.configs.recommended.rules,
      // Golden rule I: API types come from the generated schema, never hand-written.
      'no-restricted-syntax': [
        'error',
        {
          selector: "TSInterfaceDeclaration[id.name=/^(Tweet|User|UserProfile|UserSummary|AuthResponse)$/]",
          message: 'Use the generated types from src/api/types.ts (npm run gen:api).',
        },
      ],
    },
  },
  {
    // Golden rule X.7: components never call the network directly; data access lives in src/api.
    files: ['src/**/*.{ts,tsx}'],
    ignores: ['src/api/**', 'src/test/**', 'src/**/*.test.{ts,tsx}'],
    rules: {
      'no-restricted-imports': [
        'error',
        { paths: [{ name: 'openapi-fetch', message: 'Use the API hooks in src/api (constitution X.7).' }] },
      ],
      'no-restricted-globals': [
        'error',
        { name: 'fetch', message: 'Use the API hooks in src/api (constitution X.7).' },
      ],
      'no-restricted-properties': [
        'error',
        { object: 'window', property: 'fetch', message: 'Use the API hooks in src/api (constitution X.7).' },
        { object: 'globalThis', property: 'fetch', message: 'Use the API hooks in src/api (constitution X.7).' },
      ],
    },
  },
)
