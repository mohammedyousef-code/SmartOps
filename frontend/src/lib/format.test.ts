import { describe, expect, it } from 'vitest'
import { PRIORITY_LABELS, STATUS_LABELS, formatBytes, formatDuration, formatPercent, fullName, slaRemaining } from './format'

describe('formatDuration', () => {
  it('formats minutes, hours and days in French units', () => {
    expect(formatDuration(45)).toBe('45 min')
    expect(formatDuration(60)).toBe('1 h')
    expect(formatDuration(135)).toBe('2 h 15 min')
    expect(formatDuration(1440)).toBe('1 j')
    expect(formatDuration(1560)).toBe('1 j 2 h')
  })
  it('returns a dash when the value is missing', () => {
    expect(formatDuration(null)).toBe('—')
    expect(formatDuration(undefined)).toBe('—')
  })
})

describe('slaRemaining', () => {
  const now = new Date('2026-11-21T10:00:00Z')
  it('shows remaining time and flags urgency under one hour', () => {
    expect(slaRemaining('2026-11-21T10:30:00Z', now)).toEqual({ label: '30 min restantes', overdue: false, urgent: true })
    expect(slaRemaining('2026-11-21T14:00:00Z', now)).toEqual({ label: '4 h restantes', overdue: false, urgent: false })
  })
  it('flags overdue deadlines', () => {
    expect(slaRemaining('2026-11-21T09:25:00Z', now)).toEqual({ label: 'dépassé de 35 min', overdue: true, urgent: true })
  })
})

describe('misc formatters', () => {
  it('formats bytes and percentages', () => {
    expect(formatBytes(512)).toBe('512 o')
    expect(formatBytes(2048)).toBe('2.0 Ko')
    expect(formatBytes(5 * 1024 * 1024)).toBe('5.0 Mo')
    expect(formatPercent(87.456)).toBe('87.5 %')
    expect(formatPercent(null)).toBe('—')
  })
  it('exposes labels for every status and priority', () => {
    expect(Object.keys(STATUS_LABELS)).toHaveLength(7)
    expect(Object.keys(PRIORITY_LABELS)).toHaveLength(4)
    expect(STATUS_LABELS.IN_PROGRESS).toBe('En cours')
  })
  it('builds a full name', () => {
    expect(fullName({ firstName: 'Sara', lastName: 'Idrissi' })).toBe('Sara Idrissi')
  })
})
