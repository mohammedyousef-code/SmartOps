import { http } from './http'
import type { AppNotification, DeliveryFailure, Page } from './types'

export const notificationsApi = {
  mine: (params: { unreadOnly?: boolean; page?: number; size?: number } = {}) =>
    http.get<Page<AppNotification>>('/notifications/me', { params }).then((r) => r.data),
  unreadCount: () => http.get<{ unread: number }>('/notifications/me/unread-count').then((r) => r.data.unread),
  markRead: (id: number) => http.post(`/notifications/${id}/read`).then(() => undefined),
  markAllRead: () => http.post<{ updated: number }>('/notifications/me/read-all').then((r) => r.data),
  deliveryFailures: () => http.get<DeliveryFailure[]>('/notifications/delivery-failures').then((r) => r.data),
}
