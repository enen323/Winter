<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { ApiError } from '@/api/http'
import {
  getMyNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from '@/api/notification'
import type { NotificationVO } from '@/types/api'
import { formatDateTime } from '@/utils/activity'

const loading = ref(false)
const notifications = ref<NotificationVO[]>([])
const page = ref({ current: 1, size: 10, total: 0 })

async function loadNotifications(target = page.value.current): Promise<void> {
  loading.value = true
  try {
    const result = await getMyNotifications(target)
    notifications.value = result.data?.pageResult ?? []
    page.value.current = result.data?.current ?? target
    page.value.size = result.data?.size ?? 10
    page.value.total = result.data?.total ?? 0
  } catch (error) {
    ElMessage.error(error instanceof ApiError ? error.message : '通知加载失败')
  } finally {
    loading.value = false
  }
}

async function handleRead(notification: NotificationVO): Promise<void> {
  if (notification.isRead === 1) return
  try {
    await markNotificationRead(notification.notificationId)
    notification.isRead = 1
  } catch (error) {
    ElMessage.error(error instanceof ApiError ? error.message : '标记已读失败')
  }
}

async function handleReadAll(): Promise<void> {
  try {
    await markAllNotificationsRead()
    ElMessage.success('已全部标记为已读')
    await loadNotifications()
  } catch (error) {
    ElMessage.error(error instanceof ApiError ? error.message : '操作失败')
  }
}

function notificationTag(type: string): 'success' | 'warning' | 'info' | 'danger' {
  if (type === 'REGISTRATION_SUCCESS' || type === 'WAITLIST_PROMOTED') return 'success'
  if (type === 'WAITLIST_JOINED') return 'warning'
  if (type.startsWith('CANCELLED') || type === 'ACTIVITY_CANCELLED') return 'danger'
  return 'info'
}

onMounted(() => {
  void loadNotifications(1)
})
</script>

<template>
  <main class="notifications-page">
    <header class="page-heading">
      <div>
        <h1>站内通知</h1>
        <p>报名、候补与活动变更的提醒都会显示在这里</p>
      </div>
      <el-button :disabled="loading" @click="handleReadAll">全部标为已读</el-button>
    </header>

    <el-card v-loading="loading" shadow="never">
      <el-empty v-if="!loading && notifications.length === 0" description="暂无通知" />
      <ul v-else class="notification-list">
        <li
          v-for="item in notifications"
          :key="item.notificationId"
          :class="['notification-item', { unread: item.isRead === 0 }]"
          @click="handleRead(item)"
        >
          <div class="notification-main">
            <div class="notification-title">
              <el-tag :type="notificationTag(item.type)" size="small">{{ item.title }}</el-tag>
              <span v-if="item.isRead === 0" class="unread-dot" />
            </div>
            <p>{{ item.content }}</p>
          </div>
          <time>{{ formatDateTime(item.createTime) }}</time>
        </li>
      </ul>

      <div class="pagination">
        <el-pagination
          background
          layout="prev, pager, next"
          :total="page.total"
          :page-size="page.size"
          :current-page="page.current"
          @current-change="loadNotifications"
        />
      </div>
    </el-card>
  </main>
</template>

<style scoped>
.notifications-page {
  max-width: 900px;
  margin: 0 auto;
  padding: 32px 5vw 60px;
}

.page-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
}

.page-heading h1 {
  margin: 0 0 6px;
  color: #17213a;
  font-size: 24px;
}

.page-heading p {
  margin: 0;
  color: #667085;
  font-size: 13px;
}

.notification-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.notification-item {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 16px 12px;
  border-bottom: 1px solid #eef0f4;
  cursor: pointer;
}

.notification-item.unread {
  background: #f5f8ff;
}

.notification-item:hover {
  background: #f8faff;
}

.notification-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.unread-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #315bd9;
}

.notification-main p {
  margin: 0;
  color: #475467;
  font-size: 13px;
  line-height: 1.6;
}

.notification-item time {
  flex-shrink: 0;
  color: #98a2b3;
  font-size: 12px;
}

.pagination {
  display: flex;
  justify-content: center;
  margin-top: 20px;
}
</style>
