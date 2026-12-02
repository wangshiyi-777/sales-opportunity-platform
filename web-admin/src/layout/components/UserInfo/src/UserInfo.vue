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
      <ElAvatar :src="avatar" alt="" class="w-[calc(var(--logo-height)-25px)] rounded-[50%]" />
      <span class="pl-[5px] text-14px text-[var(--top-header-text-color)] <lg:hidden">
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
</style>
