import { create } from 'zustand'

/** One short line at the foot of the window: what a press did, when nothing else on the page shows it. */
export const useToast = create<{ text: string; count: number }>()(() => ({ text: '', count: 0 }))

export const toast = (text: string) => useToast.setState(({ count }) => ({ text, count: count + 1 }))
