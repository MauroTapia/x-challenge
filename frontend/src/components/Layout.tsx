import type { ReactNode } from 'react'
import { NavLink } from 'react-router-dom'

const links = [
  { to: '/', label: 'Inicio' },
  { to: '/search', label: 'Buscar' },
]

/**
 * Mobile-first shell. < 640 px: single column + bottom nav. 640–1024 px: narrow sidebar.
 * > 1024 px: full sidebar with labels.
 */
export function Layout({ children }: { children: ReactNode }) {
  return (
    <div className="mx-auto flex min-h-screen max-w-6xl">
      <nav aria-label="Principal" className="hidden w-20 shrink-0 border-r border-neutral-200 p-4 sm:block lg:w-64">
        <ul className="space-y-2">
          {links.map((l) => (
            <li key={l.to}>
              <NavLink to={l.to} className="block rounded-full px-3 py-2 hover:bg-neutral-100">
                {l.label}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
      <main className="min-w-0 flex-1 border-neutral-200 pb-16 sm:border-r sm:pb-0">{children}</main>
      <nav
        aria-label="Inferior"
        className="fixed inset-x-0 bottom-0 flex justify-around border-t border-neutral-200 bg-white py-2 sm:hidden"
      >
        {links.map((l) => (
          <NavLink key={l.to} to={l.to} className="px-4 py-2">
            {l.label}
          </NavLink>
        ))}
      </nav>
    </div>
  )
}
