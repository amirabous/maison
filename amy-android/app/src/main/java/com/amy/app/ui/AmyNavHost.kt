package com.amy.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.components.Navigator
import com.amy.app.ui.screens.*

/**
 * The map of the app: which address shows which screen.
 * The addresses are the website's (app.routes.ts), so a notification link like "/designer/requests" opens here too.
 */
@Composable
fun AmyNavHost() {
    val controller = rememberNavController()
    val nav = remember(controller) { Navigator(controller) }
    CompositionLocalProvider(LocalNav provides nav) {
        NavHost(controller, startDestination = "home") {
            composable("home") { HomeScreen() }

            // Accounts
            composable("login") { Guarded(Rule.Guest) { LoginScreen() } }
            composable("signup?role={role}", listOf(navArgument("role") { nullable = true; type = NavType.StringType })) {
                Guarded(Rule.Guest) { SignupScreen(it.arg("role")) }
            }
            composable("forgot-password") { ForgotPasswordScreen() }
            composable("welcome") { Guarded(Rule.Onboarding) { WelcomeScreen() } }
            composable("pending") { Guarded(Rule.Pending) { PendingScreen() } }

            // Shop
            composable("shop?category={category}", listOf(navArgument("category") { nullable = true; type = NavType.StringType })) {
                ShopScreen(it.arg("category"))
            }
            composable("shop/{id}") { ProductScreen(it.id()) }
            composable("ateliers/{id}") { AtelierScreen(it.id()) }
            composable("cart") { Guarded(Rule.SignedIn) { CartScreen() } }
            composable("orders") { Guarded(Rule.SignedIn) { OrdersScreen() } }
            composable("orders/{id}/confirmed") { Guarded(Rule.SignedIn) { ConfirmationScreen(it.id()) } }

            // Designers
            composable("designers") { DesignersScreen() }
            composable("designers/{id}") { DesignerScreen(it.id()) }
            composable("appointments?sent={sent}", listOf(navArgument("sent") { nullable = true; type = NavType.StringType })) {
                Guarded(Rule.SignedIn) { AppointmentsScreen(it.arg("sent") == "1") }
            }

            // Inspiration, favorites, Studio, account
            composable("discover") { DiscoverScreen() }
            composable("discover/{id}") { LookScreen(it.id()) }
            composable("favorites") { Guarded(Rule.SignedIn) { FavoritesScreen() } }
            composable("studio") { Guarded(Rule.SignedIn) { ProjectsScreen() } }
            composable("studio/new?look={look}", listOf(navArgument("look") { nullable = true; type = NavType.StringType })) {
                Guarded(Rule.SignedIn) { ProjectsScreen(newProject = true, look = it.arg("look")) }
            }
            composable("studio/{id}") { Guarded(Rule.SignedIn) { BoardScreen(it.id()) } }
            composable("account") { Guarded(Rule.SignedIn) { AccountScreen() } }
            composable("contact") { ContactScreen() }

            // Designer space
            composable("designer") { Guarded(Rule.Role("designer")) { DesignerDashScreen() } }
            composable("designer/requests") { Guarded(Rule.Role("designer")) { RequestsScreen() } }
            composable("designer/projects") { Guarded(Rule.Role("designer")) { ClientProjectsScreen() } }
            composable("designer/portfolio") { Guarded(Rule.Role("designer")) { PortfolioScreen() } }
            composable("designer/profile") { Guarded(Rule.Role("designer")) { DesignerProfileScreen() } }

            // Atelier space
            composable("atelier") { Guarded(Rule.Role("atelier")) { AtelierDashScreen() } }
            composable("atelier/pieces") { Guarded(Rule.Role("atelier")) { PiecesScreen() } }
            composable("atelier/pieces/{id}") { Guarded(Rule.Role("atelier")) { PieceEditScreen(it.id()) } }
            composable("atelier/orders") { Guarded(Rule.Role("atelier")) { AtelierOrdersScreen() } }
            composable("atelier/orders/{id}") { Guarded(Rule.Role("atelier")) { SaleScreen(it.id()) } }
            composable("atelier/profile") { Guarded(Rule.Role("atelier")) { AtelierProfileScreen() } }

            // Admin space
            composable("admin") { Guarded(Rule.Role("admin")) { AdminDashScreen() } }
            composable("admin/approvals") { Guarded(Rule.Role("admin")) { ApprovalsScreen() } }
            composable("admin/users") { Guarded(Rule.Role("admin")) { AdminUsersScreen() } }
            composable("admin/moderation") { Guarded(Rule.Role("admin")) { ModerationScreen() } }
            composable("admin/gallery") { Guarded(Rule.Role("admin")) { AdminGalleryScreen() } }
            composable("admin/orders") { Guarded(Rule.Role("admin")) { AdminOrdersScreen() } }
            composable("admin/categories") { Guarded(Rule.Role("admin")) { CategoriesScreen() } }
            composable("projects") { Guarded(Rule.SignedIn) { ProjectsScreen() } }
        }
    }
}

fun NavBackStackEntry.arg(name: String): String? = arguments?.getString(name)
fun NavBackStackEntry.id(): String = arguments?.getString("id") ?: ""
