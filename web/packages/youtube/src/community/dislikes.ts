/** Return YouTube Dislike (returnyoutubedislikeapi.com): an estimate, since YouTube hides the count. */
export async function dislikes(videoId: string): Promise<number | undefined> {
  const answer = await fetch(`https://returnyoutubedislikeapi.com/votes?videoId=${encodeURIComponent(videoId)}`)
  if (!answer.ok) return undefined
  const votes = (await answer.json()) as { dislikes?: number }
  return votes.dislikes
}
