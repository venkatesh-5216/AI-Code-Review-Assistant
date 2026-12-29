export type Profile = { id: number; name: string; email: string }
export type Session = { accessToken: string; user: Profile }
export type Review = {
  id: number; projectName: string; uploadType: string; createdAt: string
  summary: string; findingCount: number
  qualityScore?: number | null
}
export type Finding = {
  severity: string; issue: string; explanation: string; suggestion: string
  fileName: string; lineNumber: number | null; analyzer: string
}
export type Metrics = {
  classes: number; methods: number; cyclomaticComplexity: number; linesOfCode: number
  averageMethodLength: number; maintainabilityIndex: number | null; parsedFiles: number; totalFiles: number
}
export type Detail = {
  review: Review; findings: Finding[]
  analysis: {
    metrics: Metrics | null; aiStatus: string | null; aiSummary: string | null
    documentation: string | null; spotbugsStatus: string | null
  }
}
