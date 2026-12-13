/**
 * Mixes are playlists YouTube makes around one video. Their ids start with "RD", except
 * "RDCLAK" ones, which are real album playlists. Same rule as the Android app's FeedParser.
 */
export function isMix(playlistId: string): boolean {
  return playlistId.startsWith('RD') && !playlistId.startsWith('RDCLAK')
}

/** The video a mix is built around, when its id carries one (RD, RDMM, RDAMVM + 11 characters). */
export function mixSeed(playlistId: string): string | undefined {
  const match = /^RD(?:MM|AMVM)?([\w-]{11})$/.exec(playlistId)
  return match?.[1]
}
