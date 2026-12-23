import { useQuery } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { channelAbout } from '@capytube/youtube'
import type { ChannelDetails } from '@capytube/core'
import { useYouTube } from '../../shared/youtube'
import { useT } from '../../i18n'
import { useSubscribers } from '../../ui/Cards'
import { Icon } from '../../ui/Icon'
import { RichText } from '../../ui/RichText'
import { SubscribeButton } from '../../ui/SubscribeButton'

/** Banner, picture, name, counts and the start of the description, which opens in full. */
export function ChannelHeader({ id, details: d }: { id: string; details?: ChannelDetails }) {
  const t = useT()
  const subscribers = useSubscribers()
  if (!d) {
    return (
      <>
        <div className="skeleton aspect-[6/1] rounded-2xl" />
        <div className="flex items-center gap-6"><div className="skeleton size-36 rounded-full" /><div className="skeleton h-9 w-72 rounded-full" /></div>
      </>
    )
  }
  const videos = d.videoCount && (/video/i.test(d.videoCount) ? d.videoCount : t('videoCount', d.videoCount))
  const facts = [subscribers(d.channel.subscribers), videos].filter(Boolean).join(' · ')
  return (
    <>
      {d.banner && <img src={d.banner} alt="" className="aspect-[6/1] w-full rounded-2xl bg-fill object-cover" />}
      <header className="flex items-center gap-6">
        <img src={d.channel.avatar} alt="" className="size-36 shrink-0 rounded-full bg-fill" />
        <div className="flex min-w-0 flex-col items-start gap-1.5">
          <h1 className="flex items-center gap-2.5 font-display text-[30px] font-bold leading-tight tracking-tight">
            {d.channel.name}
            {d.verified && <span role="img" aria-label={t('verified')} title={t('verified')} className="grid size-[18px] shrink-0 place-items-center rounded-full bg-muted text-bg"><Icon name="check" size={13} strokeWidth={3.2} /></span>}
          </h1>
          <p className="text-[14px] text-muted">{d.handle && <span className="font-semibold text-fg">{d.handle}</span>}{d.handle && facts && ' · '}{facts}</p>
          <About id={id} name={d.channel.name} preview={d.description} />
          <div className="mt-1.5"><SubscribeButton channel={{ id, name: d.channel.name, avatar: d.channel.avatar }} /></div>
        </div>
      </header>
    </>
  )
}

/** One line of the description; pressed, the channel's whole story: text, links, when it joined. */
function About({ id, name, preview }: { id: string; name: string; preview?: string }) {
  const t = useT()
  const yt = useYouTube()
  const dialog = useRef<HTMLDialogElement>(null)
  const [open, setOpen] = useState(false)
  const about = useQuery({ queryKey: ['channel-about', id], queryFn: () => channelAbout(yt, id), enabled: open, staleTime: Infinity })
  const d = about.data
  return (
    <>
      <button onClick={() => { setOpen(true); dialog.current?.showModal() }} className="flex max-w-3xl min-w-0 self-stretch text-left transition-colors duration-200 text-[14px] text-muted hover:text-fg">
        <span className="truncate">{preview || t('aboutChannel')}</span>
        {preview ? <span className="ml-1.5 shrink-0 font-semibold text-fg">{t('showMore')}</span> : <Icon name="chevronRight" size={15} className="ml-0.5 shrink-0 self-center" />}
      </button>
      {/* A press on the shade around it, or on a link inside, closes it, as Escape does. */}
      <dialog ref={dialog} aria-label={t('aboutChannel')} onClose={() => setOpen(false)} onClick={(e) => { if (e.target === dialog.current || (e.target as Element).closest('a')) dialog.current?.close() }}
        className="glass-float fixed m-auto w-[560px] rounded-3xl text-fg">
        <div className="flex max-h-[76vh] flex-col">
          <header className="flex items-center justify-between gap-4 px-5 pb-2 pt-4">
            <h2 className="truncate font-display text-[18px] font-bold">{name}</h2>
            <button aria-label={t('windowClose')} onClick={() => dialog.current?.close()} className="press grid size-7 shrink-0 place-items-center rounded-md text-muted hover:bg-fill hover:text-fg"><Icon name="close" size={16} /></button>
          </header>
          <div className="quiet-scroll flex flex-col gap-5 overflow-y-auto px-5 pb-5">
            <p className="whitespace-pre-line break-words text-[14px] leading-relaxed"><RichText text={d?.description ?? preview ?? ''} times={false} /></p>
            {about.isError ? <p role="alert" className="flex items-center gap-3 text-[13px] text-muted">{t('moreError')}<button className="btn" onClick={() => void about.refetch()}>{t('retry')}</button></p>
              : !d ? <div className="skeleton h-16 rounded-xl" aria-busy="true" /> : (
                <>
                  {d.links.length > 0 && (
                    <section>
                      <h3 className="mb-2 text-[14px] font-semibold">{t('links')}</h3>
                      <ul className="flex flex-col gap-2">
                        {d.links.map((link) => (
                          <li key={link.title + link.url} className="min-w-0 text-[13.5px]">
                            <p className="truncate">{link.title}</p>
                            <p className="truncate"><RichText text={link.url} /></p>
                          </li>
                        ))}
                      </ul>
                    </section>
                  )}
                  {d.facts.length > 0 && <ul className="flex flex-col gap-1.5 border-t border-line pt-4 text-[13.5px] text-muted">{d.facts.map((fact) => <li key={fact}>{fact}</li>)}</ul>}
                </>
              )}
          </div>
        </div>
      </dialog>
    </>
  )
}
