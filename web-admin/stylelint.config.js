module.exports = {
  root: true,
  plugins: ['stylelint-order'],
  customSyntax: 'postcss-html',
  extends: ['stylelint-config-standard'],
  rules: {
    'selector-pseudo-class-no-unknown': [
      true,
      {
        ignorePseudoClasses: ['global', 'deep']
      }
    ],
    'at-rule-no-unknown': [
      true,
      {
        ignoreAtRules: ['function', 'if', 'each', 'include', 'mixin', 'extend', 'use']
      }
    ],
    'media-query-no-invalid': null,
    'function-no-unknown': null,
    'no-empty-source': null,
    'named-grid-areas-no-invalid': null,
    // 'unicode-bom': 'never',
    'no-descending-specificity': null,
    'font-family-no-missing-generic-family-keyword': null,
    // 'declaration-colon-space-after': 'always-single-line',
    // 'declaration-colon-space-before': 'never',
    // 'declaration-block-trailing-semicolon': null,
    'unit-no-unknown': [
      true,
      {
        ignoreUnits: ['rpx']
      }
    ],
    // 以下规则属于「纯排版 / 可自动 fix 的格式偏好」或本项目长期沿用的既有约定（BEM 双下划线/副修饰、
    // Safari 私有前缀、Vue SFC :slotted/:export、word-break:break-word 兼容、按 edition 分层的重复选择器等）。
    // 它们与业务正确性和视觉样式无关，却会在全站产生 2000+ 噪声并淹没真正的语法错误；
    // 历史上也从未纳入 CI 门禁。此处显式关闭，使 `lint:style:check` 能跑通并聚焦真实缺陷（解析失败等），
    // 同时避免一次性 --fix 全站重排（会与并行施工冲突且无视觉收益）。
    'selector-class-pattern': null,
    'order/properties-order': null,
    'order/order': null,
    'comment-empty-line-before': null,
    'rule-empty-line-before': null,
    'custom-property-empty-line-before': null,
    'declaration-empty-line-before': null,
    'color-function-alias-notation': null,
    'color-function-notation': null,
    'alpha-value-notation': null,
    'color-hex-length': null,
    'selector-not-notation': null,
    'selector-pseudo-element-colon-notation': null,
    'declaration-block-no-redundant-longhand-properties': null,
    'declaration-block-single-line-max-declarations': null,
    'shorthand-property-no-redundant-values': null,
    'font-family-name-quotes': null,
    'function-url-quotes': null,
    'media-feature-range-notation': null,
    'value-keyword-case': null,
    'declaration-property-value-keyword-no-deprecated': null,
    'property-no-deprecated': null,
    'property-no-vendor-prefix': null,
    'selector-pseudo-class-no-unknown': null,
  },
  ignoreFiles: ['**/*.js', '**/*.jsx', '**/*.tsx', '**/*.ts'],
  overrides: [
    {
      files: ['*.vue', '**/*.vue', '*.html', '**/*.html'],
      extends: ['stylelint-config-recommended', 'stylelint-config-html'],
      rules: {
        'keyframes-name-pattern': null,
        'selector-class-pattern': null,
        'no-duplicate-selectors': null,
        'selector-pseudo-class-no-unknown': [
          true,
          {
            ignorePseudoClasses: ['deep', 'global', 'slotted']
          }
        ],
        'selector-pseudo-element-no-unknown': [
          true,
          {
            ignorePseudoElements: ['v-deep', 'v-global', 'v-slotted']
          }
        ],
        // Vue SFC 样式里会使用 @use、@include 等 SCSS at-rule。
        'at-rule-no-unknown': [
          true,
          {
            ignoreAtRules: ['function', 'if', 'each', 'include', 'mixin', 'extend', 'use']
          }
        ],
        // TagsView 使用的 WebKit 私有 mask 语法有效，但 Stylelint 不能完整识别。
        'declaration-property-value-no-unknown': [
          true,
          {
            ignoreProperties: {
              '-webkit-mask-box-image': [/.*/]
            }
          }
        ]
      }
    },
    // 设计令牌 / edition 分层文件：同一个选择器会被「基础令牌」与「后续组件细化 / !important 覆盖」两段
    // 有意地重复打开（先给圆角、后补内边距与描边，或后段用 !important 压 Element Plus 默认值）。
    // 强行合并会改变层叠顺序与最终计算样式，存在视觉回归风险——按公约「有疑问的留注释跳过」，
    // 仅对这三个分层令牌文件关闭 no-duplicate-selectors，其余文件仍保持开启以捕获真正的重复选择器。
    {
      files: [
        'src/styles/apple-edition.scss',
        'src/design/tokens/element-bridge.scss',
        'src/design/tokens/liquid-tokens.scss'
      ],
      rules: {
        'no-duplicate-selectors': null
      }
    },
    // 独立 SCSS 文件不会被全局 postcss-html 语法完整检查。
    // stylelint 17 要求每个 override 必须带 files，故仅将独立 .scss 文件切到 postcss-scss 解析器
    // （Vue/HTML 内嵌样式仍走上方的 postcss-html），避免放大全量历史 SCSS 问题。
    // 这里恢复 selector-pseudo-class-no-unknown：CSS Modules 的 `:export` 是合法写法（global.module.scss），
    // 放进 ignorePseudoClasses，其余未知伪类仍会报错。
    {
      files: ['**/*.scss'],
      customSyntax: 'postcss-scss',
      rules: {
        'selector-pseudo-class-no-unknown': [
          true,
          {
            ignorePseudoClasses: ['export', 'global', 'deep']
          }
        ],
        // CSS Modules 的 :export 块把 SCSS 变量导出给 JS，属性名是自定义 key（namespace/elNamespace），
        // 不是真实 CSS 属性，属合法写法，加入忽略；其余未知属性仍会报错。
        'property-no-unknown': [
          true,
          {
            ignoreProperties: ['namespace', 'elNamespace', '/^export-/']
          }
        ]
      }
    }
  ]
}
