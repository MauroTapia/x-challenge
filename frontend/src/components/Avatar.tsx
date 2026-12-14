const PALETTE = ['bg-sky-600', 'bg-emerald-600', 'bg-amber-600', 'bg-rose-600', 'bg-violet-600', 'bg-teal-600']

/** Up to two initials from the display name, falling back to the username. */
export function initials(displayName: string, username: string): string {
  const words = displayName.trim().split(/\s+/).filter(Boolean)
  const letters = words.length > 0 ? words.slice(0, 2).map((w) => w[0]) : [username[0] ?? '?']
  return letters.join('').toUpperCase()
}

/** Stable color per username so the same user always looks the same. */
export function colorFor(username: string): string {
  let hash = 0
  for (const char of username) {
    hash = (hash * 31 + char.charCodeAt(0)) | 0
  }
  return PALETTE[Math.abs(hash) % PALETTE.length]!
}

interface Props {
  displayName: string
  username: string
  size?: 'sm' | 'md' | 'lg'
}

const SIZES = { sm: 'h-8 w-8 text-xs', md: 'h-10 w-10 text-sm', lg: 'h-20 w-20 text-2xl' }

export function Avatar({ displayName, username, size = 'md' }: Props) {
  return (
    <span
      aria-hidden="true"
      className={`inline-flex shrink-0 items-center justify-center rounded-full font-semibold text-white ${SIZES[size]} ${colorFor(username)}`}
    >
      {initials(displayName, username)}
    </span>
  )
}
