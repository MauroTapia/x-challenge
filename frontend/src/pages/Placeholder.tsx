/** Temporary page body; each feature lane replaces its placeholder through its spec-kit feature. */
export function Placeholder({ title }: { title: string }) {
  return (
    <section className="p-4">
      <h1 className="text-xl font-bold">{title}</h1>
    </section>
  )
}
