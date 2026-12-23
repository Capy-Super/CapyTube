import { expect, test } from 'vitest'
import { nextPage, pageOf } from './pages'

test('a page that failed to load can be asked for again, once loaded it cannot', async () => {
  let online = false
  const first = pageOf([1], async () => {
    if (!online) throw new Error('offline')
    return pageOf([2])
  })
  await expect(nextPage(first.next!)).rejects.toThrow('offline')
  online = true
  await expect(nextPage(first.next!)).resolves.toEqual({ items: [2] })
  await expect(nextPage(first.next!)).rejects.toThrow('expired')
})
