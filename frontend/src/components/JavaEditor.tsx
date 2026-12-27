import Editor from '@monaco-editor/react'
import '../monaco'

export default function JavaEditor({ code, dark, onChange }: {
  code: string
  dark: boolean
  onChange: (code: string) => void
}) {
  return <Editor height="320px" language="java" theme={dark ? 'vs-dark' : 'light'} value={code}
    onChange={value => onChange(value ?? '')}
    options={{ ariaLabel: 'Java source code', minimap: { enabled: false }, tabSize: 4 }} />
}
