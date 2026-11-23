import { clean } from './clean'
import { http } from './http'
import type { Availability, Department, Page, Role, Skill, Technician, UserResponse } from './types'

export interface UserQuery { role?: Role; departmentId?: number; active?: boolean; q?: string; page?: number; size?: number }
export interface CreateUserBody { email: string; firstName: string; lastName: string; role: Role; departmentId?: number | null; password: string }
export interface UpdateUserBody { firstName: string; lastName: string; role: Role; departmentId?: number | null }
export interface TechnicianProfileBody { availability: Availability; maxConcurrentTickets: number; skillCodes: string[] }

export const usersApi = {
  list: (params: UserQuery) => http.get<Page<UserResponse>>('/users', { params: clean(params) }).then((r) => r.data),
  create: (body: CreateUserBody) => http.post<UserResponse>('/users', body).then((r) => r.data),
  update: (id: number, body: UpdateUserBody) => http.put<UserResponse>(`/users/${id}`, body).then((r) => r.data),
  setActive: (id: number, active: boolean) => http.patch<UserResponse>(`/users/${id}/active`, { active }).then((r) => r.data),
  resyncEvents: () => http.post<{ published: number }>('/users/resync-events').then((r) => r.data),
  updateMe: (firstName: string, lastName: string) => http.put<UserResponse>('/users/me', { firstName, lastName }).then((r) => r.data),
  changePassword: (currentPassword: string, newPassword: string) =>
    http.put('/users/me/password', { currentPassword, newPassword }).then(() => undefined),
}

export const departmentsApi = {
  list: () => http.get<Department[]>('/departments').then((r) => r.data),
  create: (name: string, description: string) => http.post<Department>('/departments', { name, description }).then((r) => r.data),
  update: (id: number, name: string, description: string) =>
    http.put<Department>(`/departments/${id}`, { name, description }).then((r) => r.data),
  remove: (id: number) => http.delete(`/departments/${id}`).then(() => undefined),
}

export const skillsApi = {
  list: () => http.get<Skill[]>('/skills').then((r) => r.data),
  create: (code: string, label: string) => http.post<Skill>('/skills', { code, label }).then((r) => r.data),
}

export const techniciansApi = {
  list: (params: { departmentId?: number; availability?: Availability; skill?: string } = {}) =>
    http.get<Technician[]>('/technicians', { params: clean(params) }).then((r) => r.data),
  updateProfile: (userId: number, body: TechnicianProfileBody) =>
    http.put<Technician>(`/technicians/${userId}/profile`, body).then((r) => r.data),
}
