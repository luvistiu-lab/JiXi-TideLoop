export type TabKey = 'study' | 'capture' | 'theater' | 'assess' | 'vault' | 'sync';
export type StudyMode = 'card' | 'cloze' | 'dictation' | 'shadowing' | 'story';
export type FsrsState = 'new' | 'learning' | 'review' | 'relearning';
export type ContractMode = 'gentle' | 'standard' | 'strict';
export type ThemeName = 'default' | 'forest' | 'parchment' | 'dark';

export interface VocabCard {
  id: string;
  word: string;
  lemma?: string;
  phonetic: string;
  phoneticUk?: string;
  pos?: string;
  meaning: string;
  meaningEn?: string;
  sentence: string;
  sentenceZh?: string;
  etymology?: string;
  collocations?: string[];
  synonyms?: string[];
  examTags?: string[];
  cefrLevel?: string;
  deckId?: string;
  sourceType: string;
  sourceLabel: string;
  sourceUrl?: string;
  timestampSec?: number;
  fsrsState: FsrsState;
  stability: number;
  difficulty: number;
  reps: number;
  lapses: number;
  elapsedDays?: number;
  scheduledDays?: number;
  dueAtMs: number;
  lastReviewedAtMs: number;
  createdAtMs: number;
  updatedAtMs: number;
  version: number;
  deletedAtMs?: number | null;
  starred?: boolean;
  notes?: string;
}

export interface ReviewLog {
  id: string;
  cardId: string;
  rating: number;
  mode: string;
  elapsedMs: number;
  stabilityBefore: number;
  stabilityAfter: number;
  difficultyAfter: number;
  retrievability: number;
  reviewedAtMs: number;
}

export interface UserProfile {
  cefrLevel: string;
  abilityTheta: number;
  estimatedVocab: number;
  targetExam: string;
  dailyNewGoal: number;
  dailyReviewGoal: number;
  desiredRetention: number;
  knownWords: string[];
  subscribedDecks: string[];
  updatedAtMs: number;
  version: number;
}

export interface AssessmentResult {
  id: string;
  theta: number;
  se: number;
  cefrLevel: string;
  estimatedVocab: number;
  recommendedDeck?: string;
  dimensions: Record<string, number>;
  examReadiness: Record<string, string>;
  totalQuestions: number;
  correctCount: number;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface MediaSegment {
  start: number;
  end: number;
  en: string;
  zh?: string;
}

export interface WorthyCandidate {
  word: string;
  lemma?: string;
  phonetic?: string;
  phoneticUk?: string;
  pos?: string;
  meaning: string;
  meaningEn?: string;
  sentence: string;
  sentenceZh?: string;
  etymology?: string;
  collocations?: string[];
  synonyms?: string[];
  examTags?: string[];
  cefrLevel: string;
  worthinessScore: number;
  zoneTag: 'golden_i1' | 'exam_core' | 'stretch' | 'basic';
  recommendReason?: string;
  sourceType: string;
  sourceLabel: string;
  sourceUrl?: string;
  timestampSec?: number;
  inVault?: boolean;
  selected?: boolean;
}

export interface MediaSource {
  id: string;
  title: string;
  sourceType: string;
  sourceUrl?: string;
  thumbnailUrl?: string;
  fullText: string;
  segments: MediaSegment[];
  worthyWords?: WorthyCandidate[];
  cefrAvg?: string;
  createdAtMs: number;
  updatedAtMs: number;
  deletedAtMs?: number | null;
}

export interface DisciplineState {
  hp: number;
  maxHp: number;
  streak: number;
  coins: number;
  shields: number;
  contract: ContractMode;
  dailyGoal: number;
  reviewedToday: number;
  consecutiveGood: number;
  penaltyActive: boolean;
  penaltyDone: number;
  theme: ThemeName;
  unlockedThemes: string[];
  achievements: string[];
  totalStudyMinutes: number;
  updatedAtMs: number;
  version: number;
}

export interface AiConfig {
  baseUrl: string;
  apiKey: string;
  model: string;
}

export interface SyncMeta {
  serverUrl: string;
  username: string;
  token: string;
  cursor: number;
  deviceId: string;
  autoSync: boolean;
  dirtyCardIds?: string[];
  gistToken: string;
  gistId: string;
  webdavUrl: string;
  webdavUser: string;
  webdavPass: string;
}

export interface AppState {
  cards: VocabCard[];
  reviewLogs: ReviewLog[];
  profile: UserProfile;
  assessments: AssessmentResult[];
  mediaSources: MediaSource[];
  discipline: DisciplineState;
  aiConfig: AiConfig;
  logs: { text: string; type: 'info' | 'reward' | 'danger'; time: number }[];
}
