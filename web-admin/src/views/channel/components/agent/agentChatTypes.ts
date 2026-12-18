import type { AgentCard, AgentPending } from '@/api/channel/agent'

export interface ChatItem {
  id: number
  role: 'user' | 'assistant'
  text: string
  segments: Segment[]
  cards: AgentCard[]
  pending?: AgentPending
  status: 'streaming' | 'waiting' | 'done' | 'error'
  runId?: string
  lastSequence: number
  lastBlockId?: string
  activeTool?: string
  attachment?: { name: string; chars: number }
}

export type Segment =
  | { kind: 'text'; text: string }
  | { kind: 'tool'; name: string; card?: AgentCard }
