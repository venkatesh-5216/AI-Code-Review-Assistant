import assert from 'node:assert/strict'
import { test } from 'node:test'
import { htmlReport, markdownReport, readmeSummary } from '../src/services/reportExport.ts'

const report = {
  review: {
    id: 42,
    projectName: 'Mixed review <script>alert(1)</script>',
    uploadType: 'ZIP',
    createdAt: '2026-12-28T00:00:00Z',
    summary: 'Analysis reported two findings.',
  },
  analysis: {
    metrics: null,
    aiStatus: 'NOT_REQUESTED',
    spotbugsStatus: null,
    documentation: 'Uses List<String>.',
  },
  findings: [
    { severity: 'WARNING', analyzer: 'Python AST', issue: 'MutableDefaultArgument', fileName: 'items.py',
      lineNumber: 1, explanation: 'A default list is shared.', suggestion: 'Use None as the default.' },
    { severity: 'WARNING', analyzer: 'JavaScript AST', issue: 'LooseEquality', fileName: 'compare.mjs',
      lineNumber: null, explanation: 'Operands can be coerced.', suggestion: 'Consider strict equality.' },
  ],
}

test('standalone HTML escapes submitted text and includes findings and documentation', () => {
  const html = htmlReport(report)
  assert.ok(html.startsWith('<!doctype html>'))
  assert.ok(html.includes('&lt;script&gt;alert(1)&lt;/script&gt;'))
  assert.ok(!html.includes('<script>'))
  assert.ok(html.includes('@media print'))
  assert.ok(html.includes('List&lt;String&gt;'))
  assert.ok(html.includes('items.py:1'))
  assert.ok(html.includes('compare.mjs</code>'))
  assert.ok(html.includes('LooseEquality'))
})

test('Markdown includes every finding and escapes report text', () => {
  const markdown = markdownReport(report)
  assert.ok(markdown.includes('## Findings (2)'))
  assert.ok(markdown.includes('\\<script\\>'))
  assert.ok(markdown.includes('MutableDefaultArgument'))
  assert.ok(markdown.includes('LooseEquality'))
})

test('both exports support reports without analysis or findings', () => {
  const empty = { ...report, analysis: null, findings: [] }
  for (const render of [htmlReport, markdownReport]) {
    const output = render(empty)
    assert.ok(output.includes('No findings'))
    assert.ok(!output.includes('Java complexity metrics'))
  }
})

test('README summary shows the score, severity totals, and prioritized findings', () => {
  const summary = readmeSummary({ ...report, review: { ...report.review, qualityScore: 90 } })
  assert.ok(summary.includes('Code quality score: 90/100'))
  assert.ok(summary.includes('- WARNING: 2'))
  assert.ok(summary.includes('MutableDefaultArgument'))
  assert.ok(summary.includes('LooseEquality'))
  assert.ok(!summary.includes('<script>'))
})
