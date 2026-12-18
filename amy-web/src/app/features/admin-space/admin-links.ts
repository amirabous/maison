import type { SpaceLink } from '../../core/layout/space-shell/space-shell';
import type { AdminStats } from '../../core/shop/admin.api';

/** The menu of the admin space. The small numbers come from GET /admin/stats. */
export function adminLinks(stats: AdminStats | null = null): SpaceLink[] {
  return [
    { path: '/admin', label: 'Overview', exact: true },
    { path: '/admin/approvals', label: 'Applications', count: stats?.pendingApprovals },
    { path: '/admin/users', label: 'Users' },
    { path: '/admin/moderation', label: 'Reviews', count: stats?.hiddenReviews },
    { path: '/admin/gallery', label: 'Discover gallery' },
    { path: '/admin/orders', label: 'Orders', count: stats?.ordersByStatus['paid'] },
    { path: '/admin/categories', label: 'Categories & styles' },
  ];
}

export const ROLE_LABELS: Record<string, string> = { client: 'Client', designer: 'Designer', atelier: 'Atelier', admin: 'Admin' };

export const USER_STATUS: Record<string, { label: string; tone: string }> = {
  active: { label: 'Active', tone: 'ok' },
  pending: { label: 'Waiting', tone: 'gold' },
  rejected: { label: 'Rejected', tone: 'bad' },
  suspended: { label: 'Suspended', tone: 'bad' },
};

export const ORDER_STATUS: Record<string, { label: string; tone: string }> = {
  pending_payment: { label: 'Awaiting payment', tone: 'wait' },
  paid: { label: 'Paid', tone: 'gold' },
  payment_failed: { label: 'Payment failed', tone: 'bad' },
  cancelled: { label: 'Cancelled', tone: 'off' },
  completed: { label: 'Completed', tone: 'ok' },
};
