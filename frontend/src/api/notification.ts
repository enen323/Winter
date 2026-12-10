import { request } from '@/api/http'
import type { ApiResult, NotificationVO, PageResult } from '@/types/api'

export function getMyNotifications(page: number): Promise<ApiResult<PageResult<NotificationVO>>> {
  return request({
    url: '/notification/mine',
    method: 'GET',
    params: { pages: page },
  })
}

export function getUnreadCount(): Promise<ApiResult<number>> {
  return request({
    url: '/notification/unread-count',
    method: 'GET',
  })
}

export function markNotificationRead(notificationId: number): Promise<ApiResult<void>> {
  return request({
    url: `/notification/${notificationId}/read`,
    method: 'POST',
  })
}

export function markAllNotificationsRead(): Promise<ApiResult<void>> {
  return request({
    url: '/notification/read-all',
    method: 'POST',
  })
}
