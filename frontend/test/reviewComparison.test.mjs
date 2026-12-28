import assert from 'node:assert/strict'
import { test } from 'node:test'
import { compareFindings } from '../src/services/reviewComparison.ts'

const warning = (lineNumber, overrides = {}) => ({
  severity: 'WARNING',
  issue: 'MutableDefaultArgument',
  analyzer: 'Python AST',
  fileName: 'items.py',
  explanation: 'Mutable defaults are shared.',
  suggestion: 'Use None as the default.',
  lineNumber,
  ...overrides,
})

test('findings still match when earlier edits shift their line numbers', () => {
  const moved = warning(12)
  const fixed = warning(2, { issue: 'WildcardImport' })
  const added = warning(3, { issue: 'BareExcept' })
  assert.deepEqual(compareFindings([warning(9), fixed], [added, moved]), {
    resolved: [fixed],
    added: [added],
    unchanged: [moved],
  })
})

test('repeated rules are matched one-to-one, preferring identical line numbers', () => {
  const kept = warning(22)
  const removed = warning(4)
  assert.deepEqual(compareFindings([removed, kept], [kept]), {
    resolved: [removed],
    added: [],
    unchanged: [kept],
  })
})

test('findings from different files, analyzers, or severities stay distinct', () => {
  const before = [warning(null)]
  const after = [
    warning(null, { fileName: 'other.py' }),
    warning(null, { analyzer: 'AI' }),
    warning(null, { severity: 'ERROR' }),
  ]
  assert.deepEqual(compareFindings(before, after), { resolved: before, added: after, unchanged: [] })
})

test('handles a clean review and matching file-wide findings', () => {
  const finding = warning(null)
  assert.deepEqual(compareFindings([finding], []), { resolved: [finding], added: [], unchanged: [] })
  assert.deepEqual(compareFindings([finding], [finding]), { resolved: [], added: [], unchanged: [finding] })
})
