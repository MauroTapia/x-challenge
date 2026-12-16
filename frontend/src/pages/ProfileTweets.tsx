/**
 * The place of the user's tweets (`GET /users/{username}/tweets`). The tweets lane fills it in: it only has to change
 * this component, which is mounted again for each user.
 */
export function ProfileTweets({ username }: { username: string }) {
  return (
    <section aria-label="Tweets">
      <p className="p-4 text-neutral-600">Acá van a estar los tweets de @{username}.</p>
    </section>
  )
}
