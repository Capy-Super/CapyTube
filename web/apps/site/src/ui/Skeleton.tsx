/** Grey shapes where the first videos will be, so nothing jumps when they arrive. */
export function VideoGridSkeleton({ count = 12 }: { count?: number }) {
  return (
    <div className="grid grid-cols-[repeat(auto-fill,minmax(260px,1fr))] gap-x-5 gap-y-9" aria-busy="true">
      {Array.from({ length: count }, (_, i) => (
        <div key={i} className="flex flex-col gap-3">
          <div className="skeleton aspect-video rounded-xl" />
          <div className="flex gap-3">
            <div className="skeleton size-8 shrink-0 rounded-full" />
            <div className="flex flex-1 flex-col gap-2">
              <div className="skeleton h-3.5 w-11/12 rounded-full" />
              <div className="skeleton h-3 w-1/2 rounded-full" />
            </div>
          </div>
        </div>
      ))}
    </div>
  )
}

/** The same for a list: a picture on the left, lines on the right ([small] beside the player). */
export function VideoListSkeleton({ count = 8, small = false }: { count?: number; small?: boolean }) {
  return (
    <div className={`flex flex-col ${small ? 'gap-2' : 'gap-4'}`} aria-busy="true">
      {Array.from({ length: count }, (_, i) => (
        <div key={i} className={`flex ${small ? 'gap-2.5' : 'gap-4'}`}>
          <div className={`skeleton aspect-video shrink-0 ${small ? 'w-[140px] rounded-lg desk:w-[168px]' : 'w-[240px] rounded-xl desk:w-[360px]'}`} />
          <div className="flex flex-1 flex-col gap-2 pt-1">
            <div className="skeleton h-3.5 w-11/12 rounded-full" />
            <div className="skeleton h-3 w-1/2 rounded-full" />
          </div>
        </div>
      ))}
    </div>
  )
}
