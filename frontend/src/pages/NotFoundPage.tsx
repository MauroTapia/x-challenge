import { Link } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { useDocumentTitle } from '../components/useDocumentTitle'
import { textLink } from './formStyles'

/** 007, Q21. The way out depends on who is looking: the home page would send a visitor to sign in. */
export function NotFoundPage() {
  const { user } = useAuth()
  useDocumentTitle('Página no encontrada')
  return (
    <section className="space-y-3 p-4">
      <h1 className="text-xl font-bold">Página no encontrada</h1>
      <p>La dirección no existe o cambió de lugar.</p>
      <Link to={user ? '/' : '/search'} className={textLink}>
        {user ? 'Ir al inicio' : 'Ir a buscar'}
      </Link>
    </section>
  )
}
