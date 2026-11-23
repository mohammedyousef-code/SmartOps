import { useQuery } from '@tanstack/react-query'
import { skillsApi, departmentsApi } from './users'
import { categoriesApi } from './tickets'

const FIVE_MINUTES = 5 * 60_000

export function useDepartments() {
  return useQuery({ queryKey: ['departments'], queryFn: departmentsApi.list, staleTime: FIVE_MINUTES })
}

export function useCategories() {
  return useQuery({ queryKey: ['categories'], queryFn: categoriesApi.list, staleTime: FIVE_MINUTES })
}

export function useSkills() {
  return useQuery({ queryKey: ['skills'], queryFn: skillsApi.list, staleTime: FIVE_MINUTES })
}

/** Dictionnaire id -> nom de département. */
export function useDepartmentNames(): Record<string, string> {
  const { data } = useDepartments()
  return Object.fromEntries((data ?? []).map((d) => [String(d.id), d.name]))
}
