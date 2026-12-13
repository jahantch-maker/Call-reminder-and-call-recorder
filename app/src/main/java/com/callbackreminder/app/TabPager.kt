package com.callbackreminder.app

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * N18 (29 Nov) Tabs that slide like Google Tasks (My tasks lists, Follow-ups people): one page per tab follows the
 * finger, and a tap on a tab slides to it too. [selected] stays the one source of what is picked: a swipe or a tap
 * sets it through [onSelect] once the page settles, and a jump from elsewhere (search, a notification) moves the page.
 */
@Composable
fun rememberTabPager(keys: List<String>, selected: String, onSelect: (String) -> Unit): PagerState {
    val keysNow by rememberUpdatedState(keys)
    val selNow by rememberUpdatedState(selected)
    val pick by rememberUpdatedState(onSelect)
    val index = keys.indexOf(selected).coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = index) { keysNow.size }
    LaunchedEffect(index, keys.size) { if (pager.currentPage != index && !pager.isScrollInProgress) pager.scrollToPage(index) }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { p -> keysNow.getOrNull(p)?.let { if (it != selNow) pick(it) } }
    }
    return pager
}

/**
 * Each page's own list position, kept while you move between tabs. 13 Dec (PHONE21) Kept also while a page opens on
 * top (a Timeline), so Back lands where you were: make it with [rememberPageLists].
 */
class PageLists(start: Map<String, LazyListState> = emptyMap()) {
    private val m = HashMap(start)
    fun of(key: String): LazyListState = m.getOrPut(key) { LazyListState() }

    companion object {
        val Saver = androidx.compose.runtime.saveable.listSaver<PageLists, Any>(
            save = { p -> p.m.flatMap { (k, st) -> listOf(k, st.firstVisibleItemIndex, st.firstVisibleItemScrollOffset) } },
            restore = { l -> PageLists(l.chunked(3).associate { (k, i, o) -> k as String to LazyListState(i as Int, o as Int) }) },
        )
    }
}

/** [PageLists] that survive a page opened on top; a new [fresh] value starts them all at the top again. */
@Composable
fun rememberPageLists(fresh: Int = 0): PageLists =
    androidx.compose.runtime.saveable.rememberSaveable(fresh, saver = PageLists.Saver) { PageLists() }

/** One list position that survives a page opened on top (Back lands where you were). */
@Composable
fun rememberKeptList(): LazyListState =
    androidx.compose.runtime.saveable.rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

/**
 * The header (title, switch, tab row) over the sliding pages. Each page starts with a gap the header's height
 * ([page] gets it as `top`), so the header scrolls away with the page's list and comes back at its top, as before;
 * between two pages it follows both lists smoothly. Dragging up or down on the header scrolls the list too.
 */
@Composable
fun TabPagerLayout(
    pager: PagerState,
    keys: List<String>,
    pages: PageLists,
    swipe: Boolean,
    header: @Composable () -> Unit,
    page: @Composable (key: String, state: LazyListState, top: Dp) -> Unit,
) {
    val drag = rememberDraggableState { d -> keys.getOrNull(pager.currentPage)?.let { pages.of(it).dispatchRawDelta(-d) } }
    SubcomposeLayout { c ->
        val head = subcompose("header") { Box(Modifier.draggable(drag, Orientation.Vertical)) { header() } }.map { it.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity)) }
        val h = head.maxOfOrNull { it.height } ?: 0
        val top = h.toDp()
        val body = subcompose("pages") {
            SwipePager(pager, key = { keys.getOrElse(it) { "$it" } }, swipe = swipe) { i -> keys.getOrNull(i)?.let { k -> page(k, pages.of(k), top) } }
        }.map { it.measure(c) }
        layout(c.maxWidth, c.maxHeight) {
            body.forEach { it.place(0, 0) }
            // How far the header has gone up: the page's scroll, up to its height (read here, so only this moves).
            fun gone(k: String?): Float {
                val s = k?.let { pages.of(it) } ?: return 0f
                return if (s.firstVisibleItemIndex > 0) h.toFloat() else minOf(s.firstVisibleItemScrollOffset, h).toFloat()
            }
            val cur = pager.currentPage
            val f = pager.currentPageOffsetFraction
            val a = gone(keys.getOrNull(cur))
            val b = if (f == 0f) a else gone(keys.getOrNull(if (f > 0f) cur + 1 else cur - 1))
            head.forEach { it.place(0, -(a + (b - a) * abs(f)).roundToInt()) }
        }
    }
}

/**
 * 5 Dec (Home redesign, "swipe like the mockup") The one sliding pager every tab screen uses: one page per swipe
 * however hard the fling (no skipping a list), the next page already drawn so it slides in with its content, and
 * every page fills the whole height so a swipe on the empty space under a short list works too.
 */
@Composable
fun SwipePager(
    pager: PagerState,
    modifier: Modifier = Modifier,
    key: ((Int) -> Any)? = null,
    swipe: Boolean = true,
    content: @Composable PagerScope.(Int) -> Unit,
) {
    HorizontalPager(
        state = pager,
        modifier = modifier,
        pageSize = PageSize.Fill,
        beyondViewportPageCount = 1,
        flingBehavior = PagerDefaults.flingBehavior(state = pager, pagerSnapDistance = PagerSnapDistance.atMost(1)),
        key = key,
        userScrollEnabled = swipe,
        verticalAlignment = androidx.compose.ui.Alignment.Top,
    ) { i -> val scope = this; Box(Modifier.fillMaxSize()) { scope.content(i) } }
}
