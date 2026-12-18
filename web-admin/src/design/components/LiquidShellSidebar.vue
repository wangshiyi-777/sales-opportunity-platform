<template>
  <aside class="lg-side" data-glass="sidebar">
    <div class="lg-side__brand" @click="emit('go', coreNav[0])">
      <span class="lg-side__logo">
        <ChannelSvgIcon name="doc" :size="17" />
      </span>
      <span class="lg-side__brand-text">
        <b>渠道商机账本</b>
        <i>商机 · 合同 · 回款</i>
      </span>
    </div>

    <div :ref="(el) => emit('update:nav-box', el as HTMLElement | null)" class="lg-side__menus">
      <i
        v-show="Boolean(anyActiveKey)"
        class="pill lg-pill"
        :data-glass="anyActiveKey ? 'nav-pill' : undefined"
      ></i>

      <div class="lg-side__section">经营主线</div>

      <nav class="lg-side__nav">
        <button
          v-for="item in coreNav"
          :key="item.key"
          type="button"
          class="lg-side__item"
          :class="{ on: activeKey === item.key }"
          :title="collapsed ? item.label : undefined"
          @click="emit('go', item)"
        >
          <ChannelSvgIcon :name="item.icon" :size="18" />
          <span class="lg-side__label">{{ item.label }}</span>
          <span v-if="countOf(item.key) > 0" class="lg-side__count">
            {{ countOf(item.key) > 99 ? '99+' : countOf(item.key) }}
          </span>
        </button>
      </nav>

      <!-- 研发空间：与经营主线共用同一枚弹簧玻璃胶囊，切换丝滑滑落、绝不出现双胶囊 -->
      <template v-if="devSpaceItems.length > 0">
        <div class="lg-side__section lg-side__section--sub">研发空间</div>
        <nav class="lg-side__dev-nav">
          <button
            v-for="item in devSpaceItems"
            :key="item.key"
            type="button"
            class="lg-side__dev-item"
            :class="{ on: activeDevKey === item.key }"
            :title="collapsed ? item.label : undefined"
            @click="emit('goPath', item.path)"
          >
            <ChannelSvgIcon :name="item.icon" :size="17" />
            <span class="lg-side__label">{{ item.label }}</span>
          </button>
        </nav>
      </template>
    </div>

    <div class="lg-side__grow"></div>

    <!-- 老版入口兜底：只保留新版左栏没有的旧入口（台账明细 / 系统管理等），零菜单丢失 -->
    <div v-if="legacyRouters.length" class="lg-side__overview">
      <button type="button" class="lg-side__sm" @click="emit('update:overviewOpen', !overviewOpen)">
        <ChannelSvgIcon name="archive" :size="17" />
        <span class="lg-side__label">台账明细与系统菜单</span>
        <ChannelSvgIcon
          name="chevD"
          :size="14"
          class="lg-side__arrow"
          :class="{ 'is-open': overviewOpen }"
        />
      </button>
      <div v-if="overviewOpen" class="lg-side__panel">
        <div class="lg-side__caption">
          左栏没有的旧入口都在这里（台账明细、系统管理等）；工作台、项目、渠道、财务、复盘与研发空间已在左侧主栏
        </div>
        <Menu class="lg-legacy-menu" :menus="legacyRouters" />
      </div>
    </div>

    <div class="lg-side__foot">
      <button
        type="button"
        class="lg-side__sm"
        title="折叠 / 展开左栏"
        @click="emit('update:collapsed', !collapsed)"
      >
        <ChannelSvgIcon :name="collapsed ? 'chevR' : 'chevL'" :size="17" />
        <span class="lg-side__label">收起左栏</span>
      </button>
      <div class="lg-side__me">
        <span class="lg-side__avatar">{{ userName.slice(0, 1) }}</span>
        <span class="lg-side__me-text">
          <b>{{ userName }}</b>
          <i>新版视图 · 液态玻璃</i>
        </span>
      </div>
    </div>
  </aside>

  <!-- 主列：轻量顶栏 + 滚动容器（#main-scroll 是引擎的滚动裁剪区） -->
</template>

<script setup lang="ts">
import type { RouteLocationNormalizedLoaded } from 'vue-router'

import { Menu } from '@/layout/components/Menu'
import ChannelSvgIcon from '../icons/ChannelSvgIcon.vue'
import type { ChannelSvgIconName } from '../icons/channelSvgIcon'

/**
 * 液态玻璃主壳层的左侧栏（从 LiquidShell.vue 机械抽出，结构与类名原样搬）：
 * 品牌、经营主线 6 大主入口、研发空间分组、传统台账与系统菜单兜底、折叠与当前用户。
 * 状态与导航动作由父组件经 props 注入，弹簧胶囊动画仍作用在同名的 navBox 容器上。
 */
defineOptions({ name: 'LiquidShellSidebar' })

interface NavItem {
  key: string
  label: string
  path: string
  icon: ChannelSvgIconName
  match: (path: string) => boolean
}

defineProps<{
  coreNav: NavItem[]
  route: RouteLocationNormalizedLoaded
  navBox: HTMLElement | null
  collapsed: boolean
  anyActiveKey: string
  activeKey: string
  activeDevKey: string
  devSpaceItems: { key: string; label: string; path: string; icon: ChannelSvgIconName }[]
  legacyRouters: any[]
  overviewOpen: boolean
  userName: string
  countOf: (key: string) => number
}>()
const emit = defineEmits<{
  go: [item: NavItem]
  goPath: [path: string]
  'update:nav-box': [el: HTMLElement | null]
  'update:collapsed': [value: boolean]
  'update:overviewOpen': [value: boolean]
}>()
</script>

<style scoped>
.lg-side {
  position: relative;
  z-index: 5;
  display: flex;
  flex: none;
  flex-direction: column;
  width: 240px;
  padding: 16px 12px 12px;
  overflow: hidden;
  border-right: 1px solid var(--line);
  transition: width calc(420ms / var(--speed)) cubic-bezier(0.2, 0.8, 0.2, 1);
}

.lg-shell.is-collapsed .lg-side {
  width: 68px;
}

.lg-side .lg-side__brand {
  display: flex;
  gap: 11px;
  align-items: center;
  padding: 2px 6px;
  margin-bottom: 22px;
  white-space: nowrap;
  cursor: pointer;
}

.lg-side .lg-side__logo {
  display: grid;
  flex: none;
  place-items: center;
  width: 32px;
  height: 32px;
  /* R1-03 / R3-07：日/夜都可见。原来写死 #fff，浅色背景下白字白底几乎看不见；
     改用与胶囊同源的反差色变量，深底浅字自动随主题切换。 */
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  border-radius: 9px;
  box-shadow:
    inset 0 1px 0 rgba(255, 255, 255, 0.24),
    0 4px 12px -4px rgba(15, 23, 42, 0.28);
}

.lg-side .lg-side__brand-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.25;
}

.lg-side .lg-side__brand-text b {
  font-size: 15px;
  font-weight: 600;
  color: var(--tx);
  letter-spacing: -0.01em;
}

.lg-side .lg-side__brand-text i {
  font-size: 11.5px;
  font-style: normal;
  color: var(--tx3);
}

.lg-side .lg-side__section {
  padding: 0 10px;
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--tx3);
  white-space: nowrap;
}

.lg-side .lg-side__menus {
  position: relative;
}

.lg-side .lg-side__nav {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.lg-side .lg-side__menus > .pill {
  position: absolute;
  top: 0;
  left: 0;
  z-index: 0;
  border-radius: 9px;
  pointer-events: none;
  box-shadow:
    inset 0 1px 0 var(--pill-hi),
    inset 0 0 0 1px var(--pill-rim),
    var(--pillsh);
  transition:
    transform calc(440ms / var(--speed)) cubic-bezier(0.3, 1.1, 0.4, 1),
    width calc(440ms / var(--speed)) cubic-bezier(0.3, 1.1, 0.4, 1),
    height calc(300ms / var(--speed));
  will-change: transform;
}

.lg-side .lg-side__item {
  position: relative;
  z-index: 1;
  display: flex;
  gap: 11px;
  align-items: center;
  width: 100%;
  height: var(--nav-h);
  padding: 0 10px;
  font-family: inherit;
  font-size: var(--fs);
  font-weight: 500;
  color: var(--tx2);
  text-align: left;
  white-space: nowrap;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 9px;
  transition:
    color 0.2s,
    background-color 0.2s,
    transform 0.14s;
}

.lg-side .lg-side__item:hover {
  color: var(--tx);
}

.lg-side .lg-side__item:not(.on):hover {
  background: var(--hov);
}

.lg-side .lg-side__item:active {
  transform: scale(0.985);
}

.lg-side .lg-side__item.on {
  font-weight: 600;
  color: var(--tx);
}

.lg-side .lg-side__label {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  transition: opacity 0.22s;
}

.lg-side .lg-side__count {
  padding: 1px 8px;
  font-family: var(--mono);
  font-size: 12px;
  font-style: normal;
  font-variant-numeric: tabular-nums;
  color: var(--tx3);
  border-radius: 999px;
  transition: opacity 0.22s;
}

.lg-side .lg-side__item.on .lg-side__count {
  color: var(--tx);
  background: var(--ink-ctl-s);
}

.lg-side .lg-side__section--sub {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}

.lg-side .lg-side__dev-nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.lg-side .lg-side__dev-item {
  position: relative;
  z-index: 1;
  display: flex;
  gap: 11px;
  align-items: center;
  width: 100%;
  height: 34px;
  padding: 0 10px;
  font-family: inherit;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--tx2);
  text-align: left;
  white-space: nowrap;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 9px;
  transition:
    color 0.18s,
    background-color 0.18s;
}

.lg-side .lg-side__dev-item:hover {
  color: var(--tx);
}

.lg-side .lg-side__dev-item:not(.on):hover {
  background: var(--hov);
}

.lg-side .lg-side__dev-item.on {
  font-weight: 600;
  color: var(--tx);
}

.lg-side .lg-side__grow {
  flex: 1;
  min-width: 0;
  min-height: 12px;
}

.lg-side .lg-side__overview {
  padding-top: 8px;
  border-top: 1px solid var(--line);
}

.lg-side .lg-side__sm {
  display: flex;
  gap: 11px;
  align-items: center;
  width: 100%;
  height: 34px;
  padding: 0 10px;
  font-family: inherit;
  font-size: 13px;
  color: var(--tx2);
  text-align: left;
  white-space: nowrap;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 9px;
}

.lg-side .lg-side__sm:hover {
  color: var(--tx);
  background: var(--hov);
}

.lg-side .lg-side__arrow {
  flex: none;
  color: var(--tx3);
  transition: transform 0.18s ease;
}

.lg-side .lg-side__arrow.is-open {
  transform: rotate(180deg);
}

.lg-side .lg-side__panel {
  /* 彻底覆写老 Menu 组件的深蓝 --left-menu-* 变量，日/夜全走液态玻璃色阶 */
  --left-menu-bg-color: transparent;
  --left-menu-bg-light-color: transparent;
  --left-menu-bg-active-color: var(--pill);
  --left-menu-text-color: var(--tx2);
  --left-menu-text-active-color: var(--tx);
  --left-menu-collapse-bg-active-color: var(--pill);
  --el-menu-bg-color: transparent;
  --el-menu-text-color: var(--tx2);
  --el-menu-active-color: var(--tx);
  --el-menu-hover-bg-color: var(--hov);
  max-height: min(46vh, 460px);
  padding: 6px 4px 6px 8px;
  margin-top: 4px;
  overflow: auto;
  background: var(--pop-glass-bg);
  border: 1px solid var(--pop-rim);
  border-radius: 11px;
  -webkit-backdrop-filter: blur(18px) saturate(1.4);
  backdrop-filter: blur(18px) saturate(1.4);
}

.lg-side .lg-side__caption {
  padding: 2px 6px 6px;
  font-size: 11px;
  line-height: 1.5;
  color: var(--tx3);
}

.lg-side .lg-side__foot {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding-top: 8px;
  margin-top: 8px;
  border-top: 1px solid var(--line);
}

.lg-side .lg-side__me {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 6px 8px;
  margin-top: 2px;
  white-space: nowrap;
}

.lg-side .lg-side__avatar {
  display: grid;
  flex: none;
  place-items: center;
  width: 28px;
  height: 28px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  border-radius: 50%;
}

.lg-side .lg-side__me-text {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  line-height: 1.3;
}

.lg-side .lg-side__me-text b {
  overflow: hidden;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--tx);
  text-overflow: ellipsis;
}

.lg-side .lg-side__me-text i {
  font-size: 11px;
  font-style: normal;
  color: var(--tx3);
}

.lg-shell.is-collapsed .lg-side__brand-text,
.lg-shell.is-collapsed .lg-side__section,
.lg-shell.is-collapsed .lg-side__label,
.lg-shell.is-collapsed .lg-side__count,
.lg-shell.is-collapsed .lg-side__arrow,
.lg-shell.is-collapsed .lg-side__me-text {
  opacity: 0;
  pointer-events: none;
}

@media (prefers-reduced-motion: reduce) {
  .lg-side,
  .lg-side .lg-side__nav > .pill {
    transition: none;
  }
}
</style>
