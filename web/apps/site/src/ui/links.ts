/** Addresses inside the site (hash routing works on GitHub Pages without a server). */
export const links = {
  home: () => '#/',
  watch: (id: string, list?: string) => `#/watch?v=${encodeURIComponent(id)}${list ? `&list=${encodeURIComponent(list)}` : ''}`,
  search: (q: string) => `#/search?q=${encodeURIComponent(q)}`,
  channel: (id: string) => `#/channel/${encodeURIComponent(id)}`,
  short: (id: string) => `#/shorts?v=${encodeURIComponent(id)}`,
  playlist: (id: string) => `#/playlist?list=${encodeURIComponent(id)}`,
}
