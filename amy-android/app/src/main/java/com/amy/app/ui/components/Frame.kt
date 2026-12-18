package com.amy.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.amy.app.data.AmyUser
import com.amy.app.data.AuthState
import com.amy.app.data.Notice
import com.amy.app.data.Session
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmySpace
import com.amy.app.ui.theme.AmyType
import kotlinx.coroutines.launch

// The frame around every page: the header (MENU · AMY · BAG), the menu, the bell and the footer.
// App addresses are the SAME as the website's ("shop/123", "designer/requests"), so links inside
// notifications open the right screen on the phone too.

/** Moves between screens. go("shop/123") works like routerLink="/shop/123". */
class Navigator(private val controller: NavHostController) {
    fun go(path: String) {
        val route = path.trim().removePrefix("/").ifEmpty { "home" }
        runCatching { controller.navigate(route) { launchSingleTop = true } }
            .onFailure { runCatching { controller.navigate("home") } }
    }

    /** Opens a page and forgets the current one (after signing in, after checkout…). */
    fun replace(path: String) {
        val route = path.removePrefix("/").ifEmpty { "home" }
        val current = controller.currentDestination?.id
        runCatching {
            controller.navigate(route) {
                if (current != null) popUpTo(current) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    /** Back to the home page, forgetting everything before. */
    fun home() {
        runCatching { controller.navigate("home") { popUpTo(0) { inclusive = true } } }
    }

    fun back() {
        if (!controller.popBackStack()) home()
    }
}

val LocalNav = staticCompositionLocalOf<Navigator> { error("No navigator") }

/** Light status-bar icons (clock, battery) over dark screens, dark icons over the bone pages. */
@Composable
fun StatusBarIcons(light: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    if (view.isInEditMode) return
    val window = (view.context as? android.app.Activity)?.window ?: return
    androidx.compose.runtime.SideEffect {
        androidx.core.view.WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !light
    }
}

/** Where the account link goes, by role and status (same rule as the website's header). */
fun accountPath(user: AmyUser?): String = when {
    user == null -> "login"
    user.status == "pending" || user.status == "rejected" -> "pending"
    user.role == "designer" -> "designer"
    user.role == "atelier" -> "atelier"
    user.role == "admin" -> "admin"
    else -> "account"
}

private val MAIN_LINKS = listOf("shop" to "Collections", "designers" to "Designers", "studio" to "Studio", "discover" to "Discover")

enum class Chrome { Normal, Overlay }

/**
 * A normal page: header on top, the content in a scrolling list, the dark footer at the end.
 * Overlay = the header floats over the first block (home page, look page).
 */
@Composable
fun AmyPage(
    current: String,
    chrome: Chrome = Chrome.Normal,
    footer: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var bellOpen by remember { mutableStateOf(false) }
    BackHandler(menuOpen || bellOpen) { menuOpen = false; bellOpen = false }

    Box(Modifier.fillMaxSize().background(AmyColors.Bone)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = if (chrome == Chrome.Overlay) 0.dp else 0.dp),
        ) {
            if (chrome == Chrome.Normal) item("header-space") { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(HEADER_HEIGHT)) }
            content()
            if (footer) item("footer") { Footer() }
            else item("bottom-space") { Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars).height(24.dp)) }
        }
        val overlayTransparent = chrome == Chrome.Overlay && !menuOpen && !bellOpen &&
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 200
        StatusBarIcons(light = overlayTransparent)
        Header(
            current = current,
            transparent = overlayTransparent,
            menuOpen = menuOpen,
            bellOpen = bellOpen,
            onMenu = { menuOpen = !menuOpen; bellOpen = false },
            onBell = { bellOpen = !bellOpen; menuOpen = false },
            closeAll = { menuOpen = false; bellOpen = false },
        )
    }
}

private val HEADER_HEIGHT = 72.dp

@Composable
private fun Header(
    current: String,
    transparent: Boolean,
    menuOpen: Boolean,
    bellOpen: Boolean,
    onMenu: () -> Unit,
    onBell: () -> Unit,
    closeAll: () -> Unit,
) {
    val nav = LocalNav.current
    val state by Session.state.collectAsState()
    val user by Session.user.collectAsState()
    val bag by Session.cartCount.collectAsState()
    val notices by Session.notices.collectAsState()
    val fg = if (transparent) AmyColors.Bone else AmyColors.Ink
    val line = if (transparent) AmyColors.Bone.copy(alpha = 0.2f) else AmyColors.Line

    Column(Modifier.fillMaxWidth().background(if (transparent) Color.Transparent else AmyColors.Bone.copy(alpha = 0.97f))) {
        Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars))
        Box(Modifier.fillMaxWidth().height(HEADER_HEIGHT).underline(line).padding(horizontal = AmySpace.gutter)) {
            Caps(
                if (menuOpen) "Close" else "Menu",
                Modifier.align(Alignment.CenterStart).clickable(onClick = onMenu).padding(vertical = 12.dp),
                color = fg, size = 11.sp,
            )
            Text(
                "AMY",
                Modifier.align(Alignment.Center).clickable { closeAll(); nav.home() },
                style = AmyType.display(26.sp).copy(color = fg, letterSpacing = 0.45.em),
            )
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state == AuthState.Ready) {
                    Caps(
                        if (notices.unread > 0) "Notices ${notices.unread}" else "Notices",
                        Modifier.clickable(onClick = onBell).padding(vertical = 12.dp),
                        color = fg, size = 11.sp,
                    )
                }
                Caps("Bag ($bag)", Modifier.clickable { closeAll(); nav.go("cart") }.padding(vertical = 12.dp), color = fg, size = 11.sp)
            }
        }
        if (menuOpen) {
            Column(Modifier.fillMaxWidth().background(AmyColors.Bone).underline(AmyColors.Line).padding(horizontal = AmySpace.gutter, vertical = 16.dp)) {
                MAIN_LINKS.forEach { (path, label) -> MenuLink(label, current.startsWith(path)) { closeAll(); nav.go(path) } }
                when (state) {
                    AuthState.Ready -> {
                        MenuLink("Favorites", current == "favorites") { closeAll(); nav.go("favorites") }
                        MenuLink("My account", false) { closeAll(); nav.go(accountPath(user)) }
                    }
                    AuthState.NeedsRegistration -> MenuLink("Finish sign-up", false) { closeAll(); nav.go("welcome") }
                    AuthState.Loading -> {}
                    else -> MenuLink("Sign in", current == "login") { closeAll(); nav.go("login") }
                }
                MenuLink("Contact", current == "contact") { closeAll(); nav.go("contact") }
            }
        }
        if (bellOpen) {
            val scope = rememberCoroutineScope()
            Column(
                Modifier.fillMaxWidth().heightIn(max = 520.dp).background(AmyColors.Bone).underline(AmyColors.Line)
                    .verticalScroll(rememberScrollState()).padding(horizontal = AmySpace.gutter, vertical = 8.dp),
            ) {
                NoticeList(notices.items, notices.unread,
                    onOpen = { n -> closeAll(); scope.launch { Session.markRead(n.id) }; n.link?.let { nav.go(it) } },
                    onReadAll = { scope.launch { Session.readAll() } })
            }
        }
    }
}

@Composable
private fun MenuLink(label: String, active: Boolean, onClick: () -> Unit) {
    Caps(
        label,
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp)
            .then(if (active) Modifier.underline(AmyColors.Ink) else Modifier)
            .padding(bottom = if (active) 12.dp else 0.dp),
        size = 11.sp,
    )
}

/** The list of notifications (the website's bell panel). */
@Composable
fun NoticeList(items: List<Notice>, unread: Int, dark: Boolean = false, onOpen: (Notice) -> Unit, onReadAll: () -> Unit) {
    val fg = if (dark) AmyColors.Bone else AmyColors.Ink
    StatusBarIcons(light = dark)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Caps("Notifications", Modifier.weight(1f), color = if (dark) AmyColors.BoneSoft else AmyColors.TextMuted)
            if (unread > 0) Caps("Mark all read", Modifier.clickable(onClick = onReadAll).padding(8.dp), color = fg)
        }
        if (items.isEmpty()) {
            Muted("Nothing yet. We will let you know here.", Modifier.padding(vertical = 16.dp))
        }
        items.forEach { n ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .overline(if (dark) AmyColors.BoneFaint else AmyColors.Line)
                    .clickable { onOpen(n) }
                    .padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!n.read) Box(Modifier.width(6.dp).height(6.dp).background(fg))
                    Text(n.title, style = AmyType.body.copy(fontSize = 15.sp, color = fg, fontWeight = androidx.compose.ui.text.font.FontWeight(if (n.read) 300 else 400)))
                }
                Text(n.body, maxLines = 4, style = AmyType.body.copy(fontSize = 13.sp, lineHeight = 20.sp, color = if (dark) AmyColors.BoneSoft else AmyColors.TextBody))
                Caps(shortStamp(n.createdAt), color = if (dark) AmyColors.BoneSoft else AmyColors.TextMuted, size = 9.sp)
            }
        }
    }
}

/** The dark footer of the website: three link columns and the giant AMY. */
@Composable
fun Footer() {
    val nav = LocalNav.current
    val columns = listOf(
        "Amy" to listOf("Collections" to "shop", "Designers" to "designers", "Studio" to "studio", "Discover" to "discover"),
        "Professionals" to listOf("Join as a designer" to "signup?role=designer", "Sell your pieces" to "signup?role=atelier"),
        "Client care" to listOf("Your orders" to "orders", "Appointments" to "appointments", "Favorites" to "favorites", "Contact us" to "contact"),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .background(AmyColors.Night)
            .padding(horizontal = AmySpace.gutter)
            .padding(top = 64.dp)
            .windowInsetsPadding(WindowInsets.navigationBars),
        verticalArrangement = Arrangement.spacedBy(40.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Caps("Amy", color = AmyColors.BoneSoft)
            Text(
                "Furniture from independent ateliers, and the designers who bring rooms to life.",
                style = AmyType.display(26.sp).copy(color = AmyColors.Bone, lineHeight = 32.sp),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(48.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            columns.forEach { (title, links) ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Caps(title, color = AmyColors.BoneSoft)
                    links.forEach { (label, path) ->
                        Text(
                            label,
                            Modifier.clickable { nav.go(path) },
                            style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.Bone),
                        )
                    }
                }
            }
        }
        Text(
            "AMY",
            Modifier.fillMaxWidth(),
            style = AmyType.display(96.sp).copy(color = AmyColors.Bone.copy(alpha = 0.9f), letterSpacing = 0.12.em),
            textAlign = TextAlign.Center,
        )
        Row(
            Modifier.fillMaxWidth().overline(AmyColors.BoneFaint).padding(vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Caps("© 2026 Amy", color = AmyColors.BoneSoft, size = 9.sp)
            Caps("Privacy · Terms", color = AmyColors.BoneSoft, size = 9.sp)
        }
    }
}

/** A page without the header (sign-in, bag, moodboard): a slim bar with ← and AMY. */
@Composable
fun BarePage(
    title: String = "",
    dark: Boolean = false,
    onBack: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val nav = LocalNav.current
    val fg = if (dark) AmyColors.Bone else AmyColors.Ink
    Column(Modifier.fillMaxSize().background(if (dark) AmyColors.Night else AmyColors.Bone)) {
        Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars))
        Box(Modifier.fillMaxWidth().height(64.dp).underline(if (dark) AmyColors.BoneFaint else AmyColors.Line).padding(horizontal = AmySpace.gutter)) {
            Caps(
                "← " + (if (title.isEmpty()) "Back" else title),
                Modifier.align(Alignment.CenterStart).clickable { onBack?.invoke() ?: nav.back() }.padding(vertical = 12.dp),
                color = fg, size = 11.sp,
            )
            Text("AMY", Modifier.align(Alignment.Center).clickable { nav.home() }, style = AmyType.display(22.sp).copy(color = fg, letterSpacing = 0.45.em))
            Box(Modifier.align(Alignment.CenterEnd)) { trailing() }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

/** Scrolling column with the page padding, for the bare pages. */
@Composable
fun ScrollBody(modifier: Modifier = Modifier, gap: androidx.compose.ui.unit.Dp = 24.dp, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AmySpace.gutter)
            .padding(top = 32.dp, bottom = 48.dp)
            .windowInsetsPadding(WindowInsets.navigationBars),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) { content() }
}

// ── The designer, atelier and admin spaces ────────────────────────────────────

data class SpaceLink(val path: String, val label: String, val count: Int = 0)

/**
 * The frame of the professional spaces (the website's space-shell): the dark menu.
 * On a phone it sits on top, like the website does under 800 px.
 */
@Composable
fun SpaceShell(
    title: String,
    links: List<SpaceLink>,
    current: String,
    admin: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val nav = LocalNav.current
    val user by Session.user.collectAsState()
    val notices by Session.notices.collectAsState()
    val scope = rememberCoroutineScope()
    var bellOpen by remember { mutableStateOf(false) }
    BackHandler(bellOpen) { bellOpen = false }
    StatusBarIcons(light = true)

    LazyColumn(Modifier.fillMaxSize().background(AmyColors.Bone)) {
        item("side") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(AmyColors.Night)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 20.dp, bottom = 8.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("AMY", Modifier.clickable { nav.home() }, style = AmyType.display(24.sp).copy(color = AmyColors.Bone, letterSpacing = 0.45.em))
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (notices.unread > 0) "Notices  ${notices.unread}" else "Notices",
                        Modifier.clickable { bellOpen = !bellOpen }.padding(vertical = 10.dp),
                        style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.Bone.copy(alpha = 0.75f)),
                    )
                }
                Caps(title, Modifier.padding(horizontal = 28.dp).padding(top = 10.dp, bottom = 16.dp), color = if (admin) AmyColors.AdminGold else AmyColors.BoneSoft, size = 9.sp)
                if (bellOpen) {
                    Box(Modifier.padding(horizontal = 28.dp).padding(bottom = 12.dp)) {
                        NoticeList(notices.items, notices.unread, dark = true,
                            onOpen = { n -> bellOpen = false; scope.launch { Session.markRead(n.id) }; n.link?.let { nav.go(it) } },
                            onReadAll = { scope.launch { Session.readAll() } })
                    }
                }
                FlowRow(Modifier.padding(horizontal = 16.dp)) {
                    links.forEach { link ->
                        val active = link.path == current
                        Row(
                            Modifier.heightIn(min = 46.dp).clickable { nav.go(link.path) }.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(link.label, style = AmyType.body.copy(fontSize = 14.sp, color = if (active) AmyColors.Bone else AmyColors.Bone.copy(alpha = 0.6f)))
                            if (active) Text("—", style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.Bone))
                            else if (link.count > 0) Caps(link.count.toString(), Modifier.ruled(AmyColors.Bone.copy(alpha = 0.3f)).padding(horizontal = 7.dp, vertical = 2.dp), color = AmyColors.Bone, size = 9.sp)
                        }
                    }
                }
                Row(Modifier.padding(horizontal = 28.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Caps(user?.name ?: "", color = AmyColors.BoneSoft, size = 9.sp, modifier = Modifier.weight(1f))
                    Caps("Shop", Modifier.clickable { nav.go("shop") }.padding(vertical = 12.dp), color = AmyColors.BoneSoft, size = 9.sp)
                    Caps("Account", Modifier.clickable { nav.go("account") }.padding(vertical = 12.dp), color = AmyColors.BoneSoft, size = 9.sp)
                    Caps("Sign out", Modifier.clickable { Session.signOut(); nav.home() }.padding(vertical = 12.dp), color = AmyColors.BoneSoft, size = 9.sp)
                }
            }
        }
        content()
        item("space-end") { Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars).height(72.dp)) }
    }
}

/** The page padding inside a space (32 px top on phones, like the website). */
fun LazyListScope.spaceBlock(key: String, gap: androidx.compose.ui.unit.Dp = 20.dp, content: @Composable () -> Unit) {
    item(key) {
        Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            content()
        }
    }
}

/** A space page's title: "Good evening, *Salim*". */
@Composable
fun SpaceTitle(caption: String, title: String, italic: String = "") {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Caps(caption, color = AmyColors.TextMuted)
        DisplayTitle(title, italic, size = 40.sp)
    }
}
