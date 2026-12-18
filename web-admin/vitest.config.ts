import { defineConfig } from 'vitest/config'
import { resolve } from 'path'

// 单元测试专用配置：只保留最小必需项（别名 + happy-dom 环境）。
// 刻意复用主工程的 `@/` 别名，但不加载主 vite 配置里那套 unocss / element-plus 重型插件，
// 让前端单测能在秒级跑完、并被 `pnpm run test:unit` 稳定复跑。
export default defineConfig({
  resolve: {
    alias: [
      {
        find: /@\//,
        replacement: `${resolve(process.cwd(), 'src')}/`
      }
    ]
  },
  test: {
    environment: 'happy-dom',
    include: ['src/**/*.{test,spec}.{ts,tsx}'],
    globals: false
  }
})
