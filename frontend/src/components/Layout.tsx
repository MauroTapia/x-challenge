import type { ReactNode } from 'react'
import { Account } from './Account'
import { Navigation } from './Navigation'

const brand = <span className="shrink-0 px-3 font-bold text-sky-800">x-challenge</span>

/**
 * The frame of every page but the forms (007, Q9). Phones: a bar at the top with the user, one at the bottom with the
 * sections. From 640 px: a sidebar with both, wider from 1024 px.
 */
export function Layout({ children }: { children: ReactNode }) {
  return (
    <div className="mx-auto min-h-screen max-w-6xl sm:flex">
      <a
        href="#contenido"
        className="sr-only z-20 rounded-lg bg-white p-3 font-semibold focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      >
        Ir al contenido
      </a>
      <header className="sticky top-0 z-10 flex items-center justify-between gap-4 border-b border-neutral-200 bg-white px-2 py-2 sm:hidden">
        {brand}
        <Account placement="top" />
      </header>
      <aside className="sticky top-0 hidden h-screen w-44 shrink-0 flex-col gap-6 border-r border-neutral-200 p-3 sm:flex lg:w-64">
        {brand}
        <Navigation label="Principal" direction="column" />
        <div className="mt-auto">
          <Account placement="sidebar" />
        </div>
      </aside>
      <main
        id="contenido"
        tabIndex={-1}
        className="min-w-0 flex-1 border-neutral-200 pb-16 outline-none sm:border-r sm:pb-0"
      >
        {children}
      </main>
      <div className="fixed inset-x-0 bottom-0 border-t border-neutral-200 bg-white py-1 sm:hidden">
        <Navigation label="Inferior" direction="row" />
      </div>
    </div>
  )
}
