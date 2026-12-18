import { Routes } from '@angular/router';
import { authGuard, clientGuard, guestGuard, onboardingGuard, pendingGuard, roleGuard, rolesGuard } from './core/auth/auth.guards';

// The map of the website: which address shows which page.
// loadComponent = the page's code is downloaded only when someone opens it ("lazy loading").
// data.chrome = how the frame looks: 'overlay' (header over the photo), 'none' (no header/footer), default 'normal'.
export const routes: Routes = [
  {
    path: '',
    title: 'Amy',
    data: { chrome: 'overlay' },
    loadComponent: () => import('./features/home/home-page').then((m) => m.HomePage),
  },
  {
    path: 'login',
    title: 'Sign in · Amy',
    data: { chrome: 'none' },
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login-page').then((m) => m.LoginPage),
  },
  {
    path: 'signup',
    title: 'Join Amy',
    data: { chrome: 'none' },
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/signup-page').then((m) => m.SignupPage),
  },
  {
    path: 'forgot-password',
    title: 'Forgotten password · Amy',
    data: { chrome: 'none' },
    loadComponent: () => import('./features/auth/forgot-password-page').then((m) => m.ForgotPasswordPage),
  },
  {
    path: 'welcome',
    title: 'Welcome · Amy',
    data: { chrome: 'none' },
    canActivate: [onboardingGuard],
    loadComponent: () => import('./features/auth/welcome-page').then((m) => m.WelcomePage),
  },
  {
    path: 'pending',
    title: 'Application under review · Amy',
    data: { chrome: 'none' },
    canActivate: [pendingGuard],
    loadComponent: () => import('./features/pending/pending-page').then((m) => m.PendingPage),
  },
  {
    path: 'account',
    title: 'Your account · Amy',
    canActivate: [authGuard],
    loadComponent: () => import('./features/account/account-page').then((m) => m.AccountPage),
  },
  // ── Shop ──────────────────────────────────────────────────────────────────
  {
    path: 'shop',
    title: 'Collections · Amy',
    loadComponent: () => import('./features/shop/shop-page').then((m) => m.ShopPage),
  },
  {
    path: 'shop/:id',
    title: 'Piece · Amy',
    loadComponent: () => import('./features/shop/product-page').then((m) => m.ProductPage),
  },
  {
    path: 'cart',
    title: 'Your bag · Amy',
    data: { chrome: 'none' },
    canActivate: [clientGuard],
    loadComponent: () => import('./features/cart/cart-page').then((m) => m.CartPage),
  },
  {
    path: 'orders',
    title: 'Your orders · Amy',
    canActivate: [clientGuard],
    loadComponent: () => import('./features/orders/orders-page').then((m) => m.OrdersPage),
  },
  {
    path: 'orders/:id/confirmed',
    title: 'Order confirmed · Amy',
    data: { chrome: 'none' },
    canActivate: [clientGuard],
    loadComponent: () => import('./features/orders/confirmation-page').then((m) => m.ConfirmationPage),
  },
  {
    path: 'favorites',
    title: 'Favorites · Amy',
    canActivate: [clientGuard],
    loadComponent: () => import('./features/favorites/favorites-page').then((m) => m.FavoritesPage),
  },
  // ── Designers ─────────────────────────────────────────────────────────────
  {
    path: 'designers',
    title: 'Designers · Amy',
    loadComponent: () => import('./features/designers/designers-page').then((m) => m.DesignersPage),
  },
  {
    path: 'designers/:id',
    title: 'Designer · Amy',
    loadComponent: () => import('./features/designers/designer-page').then((m) => m.DesignerPage),
  },
  {
    path: 'ateliers/:id',
    title: 'Atelier · Amy',
    loadComponent: () => import('./features/ateliers/atelier-page').then((m) => m.AtelierPage),
  },
  {
    path: 'appointments',
    title: 'Your appointments · Amy',
    canActivate: [clientGuard],
    loadComponent: () => import('./features/appointments/appointments-page').then((m) => m.AppointmentsPage),
  },
  // ── Discover ──────────────────────────────────────────────────────────────
  {
    path: 'discover',
    title: 'Discover · Amy',
    loadComponent: () => import('./features/discover/discover-page').then((m) => m.DiscoverPage),
  },
  {
    path: 'discover/:id',
    title: 'Shop the look · Amy',
    data: { chrome: 'overlay' },
    loadComponent: () => import('./features/discover/look-page').then((m) => m.LookPage),
  },
  {
    path: 'map',
    title: 'The craft map · Amy',
    loadComponent: () => import('./features/craft-map/craft-map-page').then((m) => m.CraftMapPage),
  },
  // ── Studio (a client's projects) ──────────────────────────────────────────
  {
    path: 'studio',
    title: 'Your projects · Amy',
    canActivate: [clientGuard],
    loadComponent: () => import('./features/studio/projects-page').then((m) => m.ProjectsPage),
  },
  {
    path: 'studio/new',
    title: 'A new room · Amy',
    data: { newProject: true },
    canActivate: [clientGuard],
    loadComponent: () => import('./features/studio/projects-page').then((m) => m.ProjectsPage),
  },
  {
    path: 'studio/:id',
    title: 'Moodboard · Amy',
    data: { chrome: 'none' },
    canActivate: [rolesGuard('client', 'designer')],
    loadComponent: () => import('./features/studio/board-page').then((m) => m.BoardPage),
  },
  { path: 'projects', redirectTo: 'studio' },
  // ── Designer space ─────────────────────────────────────────────────────────
  {
    path: 'designer',
    data: { chrome: 'none' },
    canActivate: [roleGuard('designer')],
    children: [
      { path: '', title: 'Designer studio · Amy', loadComponent: () => import('./features/designer-space/designer-dash-page').then((m) => m.DesignerDashPage) },
      { path: 'requests', title: 'Requests · Amy', loadComponent: () => import('./features/designer-space/requests-page').then((m) => m.RequestsPage) },
      { path: 'projects', title: 'Client projects · Amy', loadComponent: () => import('./features/designer-space/client-projects-page').then((m) => m.ClientProjectsPage) },
      { path: 'looks', title: 'My looks · Amy', loadComponent: () => import('./features/designer-space/looks-page').then((m) => m.LooksPage) },
      { path: 'portfolio', title: 'Portfolio · Amy', loadComponent: () => import('./features/designer-space/portfolio-page').then((m) => m.PortfolioPage) },
      { path: 'profile', title: 'Public profile · Amy', loadComponent: () => import('./features/designer-space/profile-edit-page').then((m) => m.ProfileEditPage) },
    ],
  },
  // ── Atelier space ──────────────────────────────────────────────────────────
  {
    path: 'atelier',
    data: { chrome: 'none' },
    canActivate: [roleGuard('atelier')],
    children: [
      { path: '', title: 'Atelier · Amy', loadComponent: () => import('./features/atelier-space/atelier-dash-page').then((m) => m.AtelierDashPage) },
      { path: 'pieces', title: 'Your pieces · Amy', loadComponent: () => import('./features/atelier-space/pieces-page').then((m) => m.PiecesPage) },
      { path: 'pieces/:id', title: 'Piece · Amy', loadComponent: () => import('./features/atelier-space/piece-edit-page').then((m) => m.PieceEditPage) },
      { path: 'orders', title: 'Orders · Amy', loadComponent: () => import('./features/atelier-space/atelier-orders-page').then((m) => m.AtelierOrdersPage) },
      { path: 'orders/:id', title: 'Order · Amy', loadComponent: () => import('./features/atelier-space/sale-page').then((m) => m.SalePage) },
      { path: 'profile', title: 'Atelier profile · Amy', loadComponent: () => import('./features/atelier-space/atelier-profile-page').then((m) => m.AtelierProfilePage) },
    ],
  },
  // ── Admin space ────────────────────────────────────────────────────────────
  {
    path: 'admin',
    data: { chrome: 'none' },
    canActivate: [roleGuard('admin')],
    children: [
      { path: '', title: 'Administration · Amy', loadComponent: () => import('./features/admin-space/admin-dash-page').then((m) => m.AdminDashPage) },
      { path: 'approvals', title: 'Applications · Amy', loadComponent: () => import('./features/admin-space/approvals-page').then((m) => m.ApprovalsPage) },
      { path: 'users', title: 'Users · Amy', loadComponent: () => import('./features/admin-space/users-page').then((m) => m.UsersPage) },
      { path: 'moderation', title: 'Reviews · Amy', loadComponent: () => import('./features/admin-space/moderation-page').then((m) => m.ModerationPage) },
      { path: 'gallery', title: 'Discover gallery · Amy', loadComponent: () => import('./features/admin-space/admin-gallery-page').then((m) => m.AdminGalleryPage) },
      { path: 'orders', title: 'All orders · Amy', loadComponent: () => import('./features/admin-space/admin-orders-page').then((m) => m.AdminOrdersPage) },
      { path: 'categories', title: 'Categories & styles · Amy', loadComponent: () => import('./features/admin-space/categories-page').then((m) => m.CategoriesPage) },
    ],
  },
  // ── Help pages ────────────────────────────────────────────────────────────
  { path: 'delivery', title: 'Delivery · Amy', loadComponent: () => import('./features/info/delivery-page').then((m) => m.DeliveryPage) },
  { path: 'returns', title: 'Returns · Amy', loadComponent: () => import('./features/info/returns-page').then((m) => m.ReturnsPage) },
  { path: 'contact', title: 'Contact · Amy', loadComponent: () => import('./features/info/contact-page').then((m) => m.ContactPage) },
  // Any other address: a gentle "this page does not exist".
  {
    path: '**',
    title: 'Coming soon · Amy',
    loadComponent: () => import('./features/coming-soon/coming-soon-page').then((m) => m.ComingSoonPage),
  },
];
