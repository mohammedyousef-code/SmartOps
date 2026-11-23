import { Bar, BarChart, CartesianGrid, Cell, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis, Legend } from 'recharts'
import type { Stats } from '../api/types'
import { PRIORITY_LABELS, STATUS_LABELS } from '../lib/format'
import { Card, EmptyState } from './ui'

const COLORS = ['#4f46e5', '#0ea5e9', '#f59e0b', '#10b981', '#ef4444', '#8b5cf6', '#64748b', '#ec4899']

export interface ChartDatum { name: string; value: number }

export function toData(record: Record<string, number>, labels?: Record<string, string>): ChartDatum[] {
  return Object.entries(record).map(([key, value]) => ({ name: labels?.[key] ?? key, value }))
}

export function DistributionPie({ title, data }: { title: string; data: ChartDatum[] }) {
  return (
    <Card title={title}>
      {data.length === 0 ? <EmptyState title="Pas encore de données" /> : (
        <div className="h-64" role="img" aria-label={title}>
          <ResponsiveContainer>
            <PieChart>
              <Pie data={data} dataKey="value" nameKey="name" innerRadius={50} outerRadius={85} paddingAngle={2}>
                {data.map((_, index) => <Cell key={index} fill={COLORS[index % COLORS.length]} />)}
              </Pie>
              <Tooltip />
              <Legend />
            </PieChart>
          </ResponsiveContainer>
        </div>
      )}
    </Card>
  )
}

export function DistributionBars({ title, data, color = '#4f46e5' }: { title: string; data: ChartDatum[]; color?: string }) {
  return (
    <Card title={title}>
      {data.length === 0 ? <EmptyState title="Pas encore de données" /> : (
        <div className="h-64" role="img" aria-label={title}>
          <ResponsiveContainer>
            <BarChart data={data} margin={{ left: -10 }}>
              <CartesianGrid strokeDasharray="3 3" vertical={false} />
              <XAxis dataKey="name" tick={{ fontSize: 12 }} />
              <YAxis allowDecimals={false} tick={{ fontSize: 12 }} />
              <Tooltip />
              <Bar dataKey="value" fill={color} radius={[4, 4, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </div>
      )}
    </Card>
  )
}

/** Ensemble standard de graphiques (admin : tableau de bord et rapports ; manager : analytique). */
export function StatsCharts({ stats, departmentNames }: { stats: Stats; departmentNames: Record<string, string> }) {
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <DistributionPie title="Tickets par statut" data={toData(stats.byStatus, STATUS_LABELS)} />
      <DistributionBars title="Tickets par priorité" data={toData(stats.byPriority, PRIORITY_LABELS)} color="#f59e0b" />
      <DistributionBars title="Tickets par catégorie" data={toData(stats.byCategory)} color="#0ea5e9" />
      <DistributionBars title="Tickets par département" data={toData(stats.byDepartment, departmentNames)} color="#10b981" />
    </div>
  )
}
