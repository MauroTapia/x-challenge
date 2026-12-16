import { Link, useLocation } from 'react-router-dom'
import { loginPath } from '../auth/loginPath'
import { useAuth } from '../auth/useAuth'
import { UserMenu } from './UserMenu'

/** The user menu, or the ways in for a visitor, which lead back to this page (007, Q3, Q15). */
export function Account({ placement }: { placement: 'top' | 'sidebar' }) {
  const { user } = useAuth()
  const location = useLocation()
  if (user) return <UserMenu opens={placement === 'top' ? 'down' : 'up'} />
  const link = `rounded-full py-2 text-center whitespace-nowrap focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-700 ${placement === 'sidebar' ? 'w-full' : ''}`
  return (
    <div
      className={`flex items-center gap-x-2 gap-y-1 text-sm font-semibold ${placement === 'sidebar' ? 'flex-col' : 'min-w-0 flex-wrap justify-end'}`}
    >
      <Link to={loginPath(location)} className={`${link} bg-sky-700 px-3 text-white hover:bg-sky-800`}>
        Iniciar sesión
      </Link>
      <Link to={loginPath(location, '/register')} className={`${link} px-2 text-sky-800 hover:bg-neutral-100`}>
        Crear cuenta
      </Link>
    </div>
  )
}
