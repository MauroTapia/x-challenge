// Friendly aliases over the generated contract types. Never hand-write API shapes (golden rule I).
import type { components } from './schema'

type Schemas = components['schemas']

export type Tweet = Schemas['Tweet']
export type TweetPage = Schemas['TweetPage']
export type CreateTweetRequest = Schemas['CreateTweetRequest']
export type UserSummary = Schemas['UserSummary']
export type UserProfile = Schemas['UserProfile']
export type UserPage = Schemas['UserPage']
export type LoginRequest = Schemas['LoginRequest']
export type RegisterRequest = Schemas['RegisterRequest']
export type AuthResponse = Schemas['AuthResponse']
export type Problem = Schemas['Problem']
