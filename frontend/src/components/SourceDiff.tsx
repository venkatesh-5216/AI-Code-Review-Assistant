import { DiffEditor } from '@monaco-editor/react'
import '../monaco'

export default function SourceDiff({ before, after, language, dark }: {
  before: string
  after: string
  language: string
  dark: boolean
}) {
  return <DiffEditor original={before} modified={after} language={language} height="360px"
    theme={dark ? 'vs-dark' : 'light'}
    options={{ readOnly: true, originalEditable: false, renderSideBySide: true, wordWrap: 'on' }} />
}
