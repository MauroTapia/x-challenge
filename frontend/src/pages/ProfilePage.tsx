import { Link, useParams, useSearchParams } from 'react-router-dom'
import { ApiError } from '../api/errors'
import type { FollowListKind } from '../api/queryKeys'
import type { UserProfile } from '../api/types'
import { useFollowList, useProfile } from '../api/users'
import { useAuth } from '../auth/useAuth'
import { Avatar } from '../components/Avatar'
import { FollowButton } from '../components/FollowButton'
import { LoadError } from '../components/LoadError'
import { useDocumentTitle } from '../components/useDocumentTitle'
import { UserList } from '../components/UserList'
import { ProfileBio } from './ProfileBio'
import { ProfileTweets } from './ProfileTweets'

export function ProfilePage() {
  const username = useParams().username!
  useDocumentTitle(`@${username}`)
  return (
    <section>
      <h1 className="border-b border-neutral-200 p-4 text-xl font-bold">Perfil</h1>
      {/* from one profile to another, nothing half done is left: an open form, an error */}
      <Profile key={username.toLowerCase()} username={username} />
    </section>
  )
}

function Profile({ username }: { username: string }) {
  const { data: profile, error, refetch } = useProfile(username)
  if (profile) {
    return (
      <>
        <Header profile={profile} />
        <Tabs username={profile.username} />
      </>
    )
  }
  if (error instanceof ApiError && error.status === 404) {
    return <p className="p-4 break-words">No existe ningún usuario @{username}.</p>
  }
  if (error) return <LoadError error={error} retry={() => void refetch()} />
  return (
    <p role="status" className="p-4 text-neutral-600">
      Cargando…
    </p>
  )
}

function Header({ profile }: { profile: UserProfile }) {
  const { user } = useAuth()
  const counters = [
    [profile.tweetsCount, 'tweet', 'tweets'],
    [profile.followersCount, 'seguidor', 'seguidores'],
    [profile.followingCount, 'seguido', 'seguidos'],
  ] as const
  return (
    <header className="space-y-3 p-4">
      <div className="flex items-start justify-between gap-3">
        <Avatar displayName={profile.displayName} username={profile.username} size="lg" />
        <FollowButton user={profile} />
      </div>
      <div>
        <h2 className="text-lg font-bold break-words">{profile.displayName}</h2>
        <p className="text-neutral-600">@{profile.username}</p>
      </div>
      <ProfileBio bio={profile.bio} editable={user?.id === profile.id} />
      <ul aria-label="Contadores" className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
        {counters.map(([count, one, many]) => (
          <li key={many}>
            <strong>{count.toLocaleString('es')}</strong> {count === 1 ? one : many}
          </li>
        ))}
      </ul>
    </header>
  )
}

const TABS = [
  { tab: null, text: 'Tweets' },
  { tab: 'followers', text: 'Seguidores' },
  { tab: 'following', text: 'Seguidos' },
] as const

/** Links, so each tab has its address (`?tab=`) and going back works. An unknown one is the first. */
function Tabs({ username }: { username: string }) {
  const [params] = useSearchParams()
  const current = TABS.find(({ tab }) => tab === params.get('tab'))?.tab ?? null
  return (
    <>
      <nav aria-label="Secciones del perfil" className="border-b border-neutral-200">
        <ul className="flex">
          {TABS.map(({ tab, text }) => (
            <li key={text} className="flex-1 text-center">
              <Link
                to={{ search: tab ? `?tab=${tab}` : '' }}
                aria-current={tab === current ? 'page' : undefined}
                className={`block border-b-2 px-1 py-3 text-sm hover:bg-neutral-100 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-sky-700 ${tab === current ? 'border-sky-700 font-bold' : 'border-transparent text-neutral-600'}`}
              >
                {text}
              </Link>
            </li>
          ))}
        </ul>
      </nav>
      {current ? (
        <FollowList key={current} username={username} kind={current} />
      ) : (
        <ProfileTweets username={username} />
      )}
    </>
  )
}

const LISTS: Record<FollowListKind, { label: string; empty: (username: string) => string }> = {
  followers: { label: 'Seguidores', empty: (username) => `@${username} todavía no tiene seguidores.` },
  following: { label: 'Seguidos', empty: (username) => `@${username} todavía no sigue a nadie.` },
}

function FollowList({ username, kind }: { username: string; kind: FollowListKind }) {
  const query = useFollowList(username, kind)
  const { label, empty } = LISTS[kind]
  return <UserList label={label} query={query} empty={empty(username)} />
}
