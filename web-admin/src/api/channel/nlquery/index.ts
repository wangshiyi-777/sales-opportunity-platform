import request from '@/config/axios'

export interface NlQueryIntentOption {
  key: string
  label: string
  example: string
}

export interface NlQueryResult {
  matchedIntent?: string | null
  intentLabel?: string | null
  answer?: string | null
  sql?: string | null
  rows: Record<string, any>[]
  supportedIntents: NlQueryIntentOption[]
}

export const NlQueryApi = {
  ask: async (question: string): Promise<NlQueryResult> =>
    await request.post({ url: `/channel/nl-query/ask`, data: { question } })
}
