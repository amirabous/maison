import type { SpaceLink } from '../../core/layout/space-shell/space-shell';

/** The menu of the designer space. */
export function designerLinks(openRequests = 0): SpaceLink[] {
  return [
    { path: '/designer', label: 'Overview', exact: true },
    { path: '/designer/requests', label: 'Requests', count: openRequests },
    { path: '/designer/projects', label: 'Client projects' },
    { path: '/designer/portfolio', label: 'Portfolio' },
    { path: '/designer/looks', label: 'My looks' },
    { path: '/designer/profile', label: 'Public profile' },
  ];
}
