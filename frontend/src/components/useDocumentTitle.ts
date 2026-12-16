import { useEffect } from 'react'

/**
 * The title of the page, for the tab, the history and screen readers (007, Q21). Not a `<title>` element: React would
 * add it after the one in index.html, and the browser uses the first.
 */
export function useDocumentTitle(title: string) {
  useEffect(() => {
    document.title = `${title} · x-challenge`
  }, [title])
}
