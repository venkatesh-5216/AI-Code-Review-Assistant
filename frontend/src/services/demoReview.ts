import type { Detail } from '../types/api'
import { api } from './api'

export const demoProjectName = 'Multilingual sample'

const sample = [
  {
    name: 'Sample.java',
    before: 'import java.util.*;\n\nclass Sample {\n    void BAD_NAME() {}\n}\n',
    after: 'class Sample {\n    void describe() {}\n}\n',
  },
  {
    name: 'items.py',
    before: 'def add_item(item, items=[]):\n    items.append(item)\n    return items\n',
    after: 'def add_item(item, items=None):\n    if items is None:\n        items = []\n    items.append(item)\n    return items\n',
  },
  {
    name: 'compare.js',
    before: 'function sameValue(left, right) {\n  var equal = left == right;\n  return equal;\n}\n',
    after: 'function sameValue(left, right) {\n  return left === right;\n}\n',
  },
]

export async function runDemoReview(version: 'before' | 'after') {
  const form = new FormData()
  form.set('projectName', version === 'before' ? demoProjectName : demoProjectName + ' (fixed)')
  form.set('aiReview', 'false')
  for (const source of sample) {
    form.append('files', new Blob([source[version]], { type: 'text/plain' }), source.name)
  }
  const { data } = await api.post<Detail>('/reviews', form, { timeout: 90_000 })
  return data.review.id
}
