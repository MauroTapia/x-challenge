import { useUserTweets } from '../api/tweets'
import { TweetList } from '../components/TweetList'

export function ProfileTweets({ username }: { username: string }) {
  const tweets = useUserTweets(username)
  return (
    <section aria-label="Tweets">
      <TweetList feed={tweets} emptyMessage={`@${username} todavía no publicó nada.`} />
    </section>
  )
}
