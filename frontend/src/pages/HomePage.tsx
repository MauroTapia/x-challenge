import { Link } from 'react-router-dom'
import { useTimeline } from '../api/tweets'
import { Compose } from '../components/Compose'
import { TweetList } from '../components/TweetList'
import { useDocumentTitle } from '../components/useDocumentTitle'
import { textLink } from './formStyles'

/** What the people you follow and you have written, and the box to write more. */
export function HomePage() {
  useDocumentTitle('Inicio')
  const timeline = useTimeline()
  return (
    <>
      <h1 className="px-4 pt-4 text-xl font-bold">Inicio</h1>
      <Compose />
      <TweetList
        feed={timeline}
        emptyMessage={
          <>
            Todavía no hay tweets. Escribí el primero, o{' '}
            <Link to="/search" className={textLink}>
              buscá a quién seguir
            </Link>
            .
          </>
        }
      />
    </>
  )
}
