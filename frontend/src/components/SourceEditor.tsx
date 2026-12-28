import Editor from '@monaco-editor/react'
import '../monaco'

export default function SourceEditor({ code, dark, language, onChange }: {
  code: string
  dark: boolean
  language: string
  onChange: (code: string) => void
}) {
  return <Editor height="320px" language={language} theme={dark ? 'vs-dark' : 'light'} value={code}
    onChange={value => onChange(value ?? '')}
    options={{ ariaLabel: 'Source code', minimap: { enabled: false }, tabSize: 4 }} />
}
