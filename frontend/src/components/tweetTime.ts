const MINUTE = 60_000
const HOUR = 60 * MINUTE
const DAY = 24 * HOUR

const sameYear = new Intl.DateTimeFormat('es', { day: 'numeric', month: 'short' })
const otherYear = new Intl.DateTimeFormat('es', { day: 'numeric', month: 'short', year: 'numeric' })
const full = new Intl.DateTimeFormat('es', { dateStyle: 'long', timeStyle: 'short' })

/** How long ago, while it is less than a day; then the date, in the time zone of whoever looks. */
export function tweetTime(createdAt: string, now = new Date()): string {
  const date = new Date(createdAt)
  const age = now.getTime() - date.getTime()
  if (age < MINUTE) return 'ahora'
  if (age < HOUR) return `${Math.floor(age / MINUTE)} min`
  if (age < DAY) return `${Math.floor(age / HOUR)} h`
  return (date.getFullYear() === now.getFullYear() ? sameYear : otherYear).format(date)
}

export const fullTime = (createdAt: string) => full.format(new Date(createdAt))
