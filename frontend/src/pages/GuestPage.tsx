import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { useDocumentTitle } from '../components/useDocumentTitle'

interface Props {
  title: string
  children: ReactNode
  /** The way to the other form. */
  footer: ReactNode
}

/** The frame of /login and /register: outside the layout, with only the form to deal with. */
export function GuestPage({ title, children, footer }: Props) {
  useDocumentTitle(title)
  return (
    <main className="mx-auto flex min-h-screen w-full max-w-sm flex-col justify-center gap-6 px-4 py-8">
      <Link to="/search" className="self-start font-bold text-sky-800">
        x-challenge
      </Link>
      <h1 className="text-2xl font-bold">{title}</h1>
      {children}
      <p className="text-sm">{footer}</p>
    </main>
  )
}
