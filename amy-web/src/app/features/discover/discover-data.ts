// Rooms and styles of the Discover mockup. "value" is what the API stores in design.room / project.room.
export const ROOMS = [
  { value: 'living', label: 'Living' },
  { value: 'bedroom', label: 'Bedroom' },
  { value: 'dining', label: 'Dining' },
  { value: 'kitchen', label: 'Kitchen' },
  { value: 'workspace', label: 'Workspace' },
  { value: 'bathroom', label: 'Bathroom' },
];

export const LOOK_STYLES = ['Modern', 'Art Deco', 'Scandinavian', 'Classic', 'Mediterranean'];

export function roomLabel(value?: string): string {
  return ROOMS.find((r) => r.value === value)?.label ?? (value ? value[0].toUpperCase() + value.slice(1) : '');
}

const MOODS = ['salon', 'linen', 'moss', 'stone', 'walnut', 'dusk'];

/** A gradient "photo" for a look until real photos exist (always the same one for the same look). */
export function lookMood(id: string): string {
  const sum = [...id].reduce((total, ch) => total + ch.charCodeAt(0), 0);
  return MOODS[sum % MOODS.length];
}
