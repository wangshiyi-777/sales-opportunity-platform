<script lang="ts" setup>
import { ElMessageBox } from 'element-plus'
import { useFullscreen } from '@vueuse/core'

import avatarImg from '@/assets/imgs/avatar.gif'
import { useDesign } from '@/hooks/web/useDesign'
import { useTagsViewStore } from '@/store/modules/tagsView'
import { useUserStore } from '@/store/modules/user'
import { clearChannelNameCache } from '@/views/channel/components/useChannelNames'
import { useAppStore } from '@/store/modules/app'
import { useSetting } from '@/layout/components/Setting'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import LockDialog from './components/LockDialog.vue'
import LockPage from './components/LockPage.vue'
import { useLockStore } from '@/store/modules/lock'

defineOptions({ name: 'UserInfo' })

const { t } = useI18n()

const { push } = useRouter()

const userStore = useUserStore()

const tagsViewStore = useTagsViewStore()

const appStore = useAppStore()

// 顶栏精简后，布局设置 / 全屏 / 深色模式都收进这里
const { openSetting } = useSetting()
const { toggle: toggleFullscreen } = useFullscreen()
const isDark = computed(() => appStore.getIsDark)
const toggleDark = () => {
  appStore.setIsDark(!isDark.value)
}

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('user-info')

const avatar = computed(() => userStore.user.avatar || avatarImg)
const userName = computed(() => userStore.user.nickname ?? 'Admin')

/**
 * 八期 B-02：Apple 模式下不再用卡通青绿兔子头像。
 * 取昵称首字，做成与左栏底卡一致的 28px 柔和钴蓝圆徽章；经典老版仍保留原头像。
 */
const { isApple } = useUiEdition()
const initial = computed(() => (userName.value || '用').trim().slice(0, 1).toUpperCase())
const isDefaultAvatar = computed(() => !userStore.user.avatar || userStore.user.avatar === avatarImg)

// 锁定屏幕
const lockStore = useLockStore()
const getIsLock = computed(() => lockStore.getLockInfo?.isLock ?? false)
const dialogVisible = ref<boolean>(false)
const lockScreen = () => {
  dialogVisible.value = true
}

const loginOut = async () => {
  try {
    await ElMessageBox.confirm(t('common.loginOutMessage'), t('common.reminder'), {
      confirmButtonText: t('common.ok'),
      cancelButtonText: t('common.cancel'),
      type: 'warning'
    })
    await userStore.loginOut()
    tagsViewStore.delAllViews()
    // 四期（W-12）：模块级缓存与动态路由要一起清，否则下一个人登录会看到上一个人的数据/菜单。
    // 动态路由（router.addRoute）没有公开的「整份撤销」接口，所以改成整页跳转：
    // 重新加载后路由表、模块级缓存、顶栏角标全部重建。
    clearChannelNameCache()
    window.location.href = '/login' 
  } catch {}
}
const toProfile = async () => {
  push('/user/profile')
}
const toDocument = () => {
  window.open('https://doc.channel-sales.cn/')
}
</script>

<template>
  <ElDropdown class="custom-hover" :class="prefixCls" trigger="click">
    <div class="flex items-center">
      <span
        v-if="isApple && isDefaultAvatar"
        class="ap-user-badge"
        :aria-label="userName"
        role="img"
      >
        {{ initial }}
      </span>
      <ElAvatar
        v-else
        :src="avatar"
        alt=""
        class="w-[calc(var(--logo-height)-25px)] rounded-[50%]"
      />
      <span
        class="user-name pl-[5px] text-14px <lg:hidden"
        :style="isApple ? undefined : { color: 'var(--top-header-text-color)' }"
      >
        {{ userName }}
      </span>
    </div>
    <template #dropdown>
      <ElDropdownMenu>
        <ElDropdownItem @click="toProfile">
          <Icon icon="ep:tools" />
          <div>{{ t('common.profile') }}</div>
        </ElDropdownItem>
        <ElDropdownItem @click="openSetting">
          <Icon icon="ep:setting" />
          <div>{{ t('setting.projectSetting') }}</div>
        </ElDropdownItem>
        <ElDropdownItem @click="toggleDark">
          <Icon :icon="isDark ? 'ep:sunny' : 'ep:moon'" />
          <div>{{ isDark ? '浅色模式' : '深色模式' }}</div>
        </ElDropdownItem>
        <ElDropdownItem @click="toggleFullscreen">
          <Icon icon="ep:full-screen" />
          <div>全屏</div>
        </ElDropdownItem>
        <ElDropdownItem @click="toDocument">
          <Icon icon="ep:menu" />
          <div>{{ t('common.document') }}</div>
        </ElDropdownItem>
        <ElDropdownItem divided @click="lockScreen">
          <Icon icon="ep:lock" />
          <div>{{ t('lock.lockScreen') }}</div>
        </ElDropdownItem>
        <ElDropdownItem divided @click="loginOut">
          <Icon icon="ep:switch-button" />
          <div>{{ t('common.loginOut') }}</div>
        </ElDropdownItem>
      </ElDropdownMenu>
    </template>
  </ElDropdown>

  <LockDialog v-if="dialogVisible" v-model="dialogVisible" />

  <teleport to="body">
    <transition name="fade-bottom" mode="out-in">
      <LockPage v-if="getIsLock" />
    </transition>
  </teleport>
</template>

<style scoped lang="scss">
.fade-bottom-enter-active,
.fade-bottom-leave-active {
  transition:
    opacity 0.25s,
    transform 0.3s;
}

.fade-bottom-enter-from {
  opacity: 0;
  transform: translateY(-10%);
}

.fade-bottom-leave-to {
  opacity: 0;
  transform: translateY(10%);
}

/* 八期 B-02：新版首字母圆徽章（日：浅钴蓝底钴蓝字；夜：半透钴蓝底浅钴蓝字） */
.ap-user-badge {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  font-size: 12px;
  font-weight: 600;
  color: var(--ap-cobalt);
  background: var(--ap-cobalt-bg);
  border: 0.5px solid var(--ap-cobalt-bd);
  border-radius: 50%;
  box-shadow: var(--ap-shadow-card);
}

:global(html:is([data-ui-edition='apple'], [data-ui-edition='liquid'])) .user-name {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--ap-ink-1);
}
</style>
