/** What the choice below needs to know of a youtubei.js format. */
interface Sound {
  has_video?: boolean
  is_drc?: boolean
  is_vb?: boolean
  is_original?: boolean
}

/**
 * The formats to play: every picture, and one version of the sound, the video's own. An account is
 * offered each sound three times under one id (as made, with even loudness, with louder voices):
 * taken for one another, the sound counts as already sent and never comes. And dubbed videos come
 * in dozens of languages, of which the player would take the first, Arabic.
 */
export function ownSound<T extends Sound>(formats: T[]): T[] {
  const plain = formats.filter((format) => !format.is_drc && !format.is_vb)
  const original = plain.some((format) => !format.has_video && format.is_original)
  return original ? plain.filter((format) => format.has_video || format.is_original) : plain
}
