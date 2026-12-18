import type { ProjectStatus } from '../../core/shop/shop.models';

// Rooms and styles offered in "A new room" (NewProject mockup).
export const PROJECT_ROOMS = [
  { value: 'living', label: 'Living' },
  { value: 'bedroom', label: 'Bedroom' },
  { value: 'dining', label: 'Dining' },
  { value: 'kitchen', label: 'Kitchen' },
  { value: 'bathroom', label: 'Bathroom' },
  { value: 'workspace', label: 'Workspace' },
  { value: 'outdoor', label: 'Outdoor' },
];

export const PROJECT_STYLES = [
  { value: 'Classic', mood: 'salon' },
  { value: 'Scandinavian', mood: 'linen' },
  { value: 'Modern', mood: 'stone' },
  { value: 'Art Deco', mood: 'moss' },
  { value: 'Mediterranean', mood: 'walnut' },
];

export const STATUS_LABELS: Record<ProjectStatus, string> = {
  planning: 'Planning',
  in_progress: 'In progress',
  done: 'Completed',
};

export function projectRoomLabel(value?: string): string {
  return PROJECT_ROOMS.find((r) => r.value === value)?.label ?? value ?? '';
}

/** The picture of a project card: the mood of its style. */
export function projectMood(style?: string): string {
  return PROJECT_STYLES.find((s) => s.value === style)?.mood ?? 'linen';
}

/** "Edited today", "Edited 3 days ago", or the month. */
export function editedLabel(iso: string): string {
  const days = Math.floor((Date.now() - new Date(iso).getTime()) / 86_400_000);
  if (days <= 0) return 'Edited today';
  if (days === 1) return 'Edited yesterday';
  if (days < 30) return `Edited ${days} days ago`;
  return new Date(iso).toLocaleDateString('en-GB', { month: 'long', year: 'numeric' });
}
