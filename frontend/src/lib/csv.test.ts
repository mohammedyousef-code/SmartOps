import { describe, expect, it } from 'vitest'
import { toCsv } from './csv'

describe('toCsv', () => {
  it('uses semicolons, a UTF-8 BOM and CRLF line endings', () => {
    const csv = toCsv(['A', 'B'], [['1', '2']])
    expect(csv.startsWith('\uFEFF')).toBe(true)
    expect(csv.slice(1)).toBe('A;B\r\n1;2')
  })
  it('escapes quotes, separators and line breaks', () => {
    const csv = toCsv(['Titre'], [['Il a dit "bonjour"'], ['a;b'], ['ligne1\nligne2'], [null], [3]])
    expect(csv).toContain('"Il a dit ""bonjour"""')
    expect(csv).toContain('"a;b"')
    expect(csv).toContain('"ligne1\nligne2"')
    expect(csv.endsWith('\r\n\r\n3') || csv.endsWith('\r\n3')).toBe(true)
  })
})
