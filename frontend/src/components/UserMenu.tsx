import { useEffect, useId, useRef, useState, type FocusEvent, type KeyboardEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { Avatar } from './Avatar'

/**
 * Who is signed in, and the way out (007, Q9). A button that shows and hides a panel, not `role="menu"`, which promises
 * arrow keys. `opens`: where there is room for the panel.
 */
export function UserMenu({ opens = 'down' }: { opens?: 'up' | 'down' }) {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const root = useRef<HTMLDivElement>(null)
  const button = useRef<HTMLButtonElement>(null)
  const panelId = useId()

  useEffect(() => {
    if (!open) return
    const closeIfOutside = (event: PointerEvent) => {
      if (!root.current?.contains(event.target as Node)) setOpen(false)
    }
    document.addEventListener('pointerdown', closeIfOutside)
    return () => document.removeEventListener('pointerdown', closeIfOutside)
  }, [open])

  if (!user) return null

  function closeWithEscape(event: KeyboardEvent) {
    if (event.key !== 'Escape' || !open) return
    setOpen(false)
    button.current?.focus()
  }

  function closeWhenFocusLeaves(event: FocusEvent) {
    // No destination means a click on something that does not take focus: in Safari, even the logout button.
    if (event.relatedTarget && !root.current?.contains(event.relatedTarget)) setOpen(false)
  }

  function signOut() {
    void logout() // this tab is signed out as soon as it is called
    void navigate('/login', { replace: true }) // also from a public page, where nothing else would leave it (Q8)
  }

  return (
    <div ref={root} className="relative min-w-0" onKeyDown={closeWithEscape} onBlur={closeWhenFocusLeaves}>
      <button
        ref={button}
        type="button"
        aria-expanded={open}
        aria-controls={open ? panelId : undefined}
        onClick={() => setOpen((shown) => !shown)}
        className="flex w-full min-w-0 items-center gap-2 rounded-full p-1 text-left hover:bg-neutral-100 focus-visible:outline-2 focus-visible:outline-sky-700"
      >
        <Avatar displayName={user.displayName} username={user.username} size="sm" />
        <span className="min-w-0 text-sm leading-tight">
          <span className="block truncate font-semibold">{user.displayName}</span>
          <span className="block truncate text-neutral-600">@{user.username}</span>
        </span>
      </button>
      {open && (
        <div
          id={panelId}
          className={`absolute right-0 z-10 min-w-full rounded-lg border border-neutral-200 bg-white p-1 shadow-lg ${opens === 'up' ? 'bottom-full mb-2' : 'top-full mt-2'}`}
        >
          <button
            type="button"
            onClick={signOut}
            className="w-full rounded-md px-3 py-2 text-left whitespace-nowrap hover:bg-neutral-100 focus-visible:outline-2 focus-visible:outline-sky-700"
          >
            Cerrar sesión
          </button>
        </div>
      )}
    </div>
  )
}
