import { NavLink } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'

interface Props {
  /** Tells the two navigations apart for assistive technology. */
  label: string
  direction: 'column' | 'row'
}

/** The sections of the app for whoever is looking (007, Q20). */
export function Navigation({ label, direction }: Props) {
  const { user } = useAuth()
  const sections = user
    ? [
        { to: '/', text: 'Inicio' },
        { to: '/search', text: 'Buscar' },
        { to: `/u/${user.username}`, text: 'Perfil' },
      ]
    : [{ to: '/search', text: 'Buscar' }]
  return (
    <nav aria-label={label}>
      <ul className={direction === 'column' ? 'space-y-1' : 'flex justify-around'}>
        {sections.map(({ to, text }) => (
          <li key={to}>
            <NavLink
              to={to}
              end={to === '/'}
              className={({ isActive }) =>
                `block rounded-full px-3 py-2 hover:bg-neutral-100 focus-visible:outline-2 focus-visible:outline-sky-700 ${isActive ? 'font-bold' : ''}`
              }
            >
              {text}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  )
}
