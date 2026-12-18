// Until ateliers upload real photos, each piece gets one of the soft gradient "photos"
// of the mockups (mood--linen, mood--walnut…), chosen from its color.
const BY_COLOR: Record<string, string> = {
  bone: 'linen',
  sand: 'stone',
  walnut: 'walnut',
  moss: 'moss',
  clay: 'dusk',
  ink: 'salon',
};
const ALL = ['linen', 'stone', 'walnut', 'dusk', 'moss'];

export function moodFor(product: { _id: string; color?: string }): string {
  const byColor = product.color && BY_COLOR[product.color.toLowerCase()];
  if (byColor) return byColor;
  const sum = [...product._id].reduce((total, ch) => total + ch.charCodeAt(0), 0);
  return ALL[sum % ALL.length];
}

/** Light gradients need dark text on top of them. */
export function isDarkMood(mood: string): boolean {
  return ['walnut', 'moss', 'dusk', 'salon'].includes(mood);
}
