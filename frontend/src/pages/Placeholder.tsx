import { useDocumentTitle } from '../components/useDocumentTitle'

interface Props {
  title: string
  /** For the tab, when it is not the heading. */
  documentTitle?: string
}

/** Temporary page body; each feature lane replaces its placeholder through its spec-kit feature. */
export function Placeholder({ title, documentTitle = title }: Props) {
  useDocumentTitle(documentTitle)
  return (
    <section className="p-4">
      <h1 className="text-xl font-bold">{title}</h1>
    </section>
  )
}
