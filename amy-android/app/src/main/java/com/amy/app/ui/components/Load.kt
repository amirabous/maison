package com.amy.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.amy.app.data.friendlyMessage

/** What a screen knows about the data it asked for: still loading, here it is, or a problem. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

/** Data loaded from the API, with a way to load it again (after a change, or "Try again"). */
class Loader<T>(private val state: MutableState<Load<T>>, private val again: () -> Unit) {
    val load: Load<T> get() = state.value
    val value: T? get() = (state.value as? Load.Ok<T>)?.value

    fun reload() = again()

    /** Changes the data on screen without asking the API (after an action that answered the new version). */
    fun set(value: T) {
        state.value = Load.Ok(value)
    }
}

/**
 * Loads data when the screen opens (and again when one of the keys changes).
 * Example: val product = rememberLoader(id) { Network.api.product(id) }
 */
@Composable
fun <T> rememberLoader(vararg keys: Any?, block: suspend () -> T): Loader<T> {
    val state = remember(*keys) { mutableStateOf<Load<T>>(Load.Loading) }
    var round by remember(*keys) { mutableIntStateOf(0) }
    LaunchedEffect(*keys, round) {
        if (state.value !is Load.Ok) state.value = Load.Loading
        state.value = try {
            Load.Ok(block())
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Load.Failed(friendlyMessage(e))
        }
    }
    return remember(state) { Loader(state) { round++ } }
}

/** Shows the loading circle or the problem, and the content once the data is there. */
@Composable
fun <T> Loaded(loader: Loader<T>, dark: Boolean = false, content: @Composable (T) -> Unit) {
    when (val l = loader.load) {
        is Load.Loading -> Loading(dark = dark)
        is Load.Failed -> Problem(l.message, onRetry = { loader.reload() })
        is Load.Ok -> content(l.value)
    }
}
