package com.callbackreminder.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Every display size (Extra small · Small · Default · Large) on a small and a big phone: the main screens are drawn,
 * a card is opened, and nothing may stick out past the screen's sides (the v0.37 Timeline button bug). A picture of
 * each lands in app/build/screenshots, and report.txt there lists what was checked.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class DisplaySizeTest(private val size: Int, private val phone: String) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "size{0}-{1}")
        fun params(): List<Array<Any>> = Appearance.SIZES.indices.flatMap { s ->
            listOf(arrayOf<Any>(s, "small"), arrayOf<Any>(s, "big"))
        }

        private val out = File("build/screenshots").apply { mkdirs() }
    }

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val ctx: Application get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        RuntimeEnvironment.setQualifiers(if (phone == "small") "w320dp-h640dp-xhdpi" else "w411dp-h891dp-xxhdpi")
        ReminderStore.init(ctx)
        SmsStore.init(ctx)
        ToScheduleStore.init(ctx)
        MyTaskStore.init(ctx)
        DossierStore.init(ctx)
        RecordingStore.init(ctx)
        OffDays.init(ctx)
        Appearance.setDisplaySize(ctx, size)
        sampleData()
    }

    /** A believable day: long task names, long person names, late ones and ones with no time. */
    private fun sampleData() {
        if (ReminderStore.items.value.isNotEmpty()) return
        val now = System.currentTimeMillis()
        val h = 3_600_000L
        runCatching { ReminderStore.add("Ali Hassan Contractor", "03001234567", "Tile order confirm with the supplier before Friday", now - 3 * h) }
        runCatching { ReminderStore.add("Basharat Ali Site Engineer", "03028603871", "Steel bar cutting list for Block C second floor slab", now + 5 * h) }
        runCatching { ReminderStore.add("Bilal", "03211234567", "Door frames advance", now + 30 * h) }
        runCatching { ReminderStore.add("Ilyas", "03331234567", "Send rate list", now - 26 * h) }
        runCatching { ToScheduleStore.add("", "", "Review Phase 2 budget with the accountant and the architect") }
        runCatching { MyTaskStore.add("Cement stock count at the main store", "", now + 2 * h, "", "") }
        runCatching { MyTaskStore.add("Call the bank about the guarantee", "", 0L, "", "") }
    }

    private fun shoot(name: String, content: @Composable () -> Unit, open: String? = null, dark: Boolean = true, act: () -> Unit = {}) {
        rule.setContent { CallbackTheme(dark = dark) { content() } }
        rule.waitForIdle()
        if (open != null) {
            rule.onAllNodesWithText(open, substring = true).fetchSemanticsNodes().firstOrNull()?.let {
                rule.onAllNodesWithText(open, substring = true)[0].performClick()
                rule.waitForIdle()
            }
        }
        act()
        rule.waitForIdle()
        val label = "$name-${Appearance.SIZES[size].first.replace(" ", "")}-$phone"
        val shot = runCatching {
            // Draw the window straight onto a picture (the test clock never lets a screen capture finish).
            val v = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            rule.runOnUiThread { v.draw(Canvas(bmp)) }
            File(out, "$label.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.exceptionOrNull()?.let { " · no picture: $it" } ?: ""
        val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        val width = root.boundsInRoot.width
        val off = mutableListOf<String>()
        val cut = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val b = n.boundsInRoot
            val what = n.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "node ${n.id}"
            if (b.width > 0f && (b.left < -1f || b.right > width + 1f)) off += "$what [${b.left.toInt()}..${b.right.toInt()} of ${width.toInt()}]"
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { get ->
                val rs = mutableListOf<TextLayoutResult>()
                val r = if (get(rs)) rs.firstOrNull() else null
                if (r != null) {
                    val t = r.layoutInput.text.text
                    val broken = (0 until r.lineCount - 1).any { i ->
                        val e = r.getLineEnd(i); e in 1 until t.length && (t[e - 1].isLetterOrDigit() && t[e].isLetterOrDigit() || t[e] in ",.:;!?")
                    }
                    if (broken || (0 until r.lineCount).any { r.isLineEllipsized(it) }) cut += t.replace("\n", " ")
                }
            }
            // A row that scrolls sideways may hold more than the screen on purpose: check only what is fully on screen
            // (the page you see of a sliding pager, a tab in view), not the parts waiting off to the side.
            if (n.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) == null) n.children.forEach { walk(it) }
            else n.children.filter { it.boundsInRoot.left >= -1f && it.boundsInRoot.right <= width + 1f }.forEach { walk(it) }
        }
        walk(root)
        File(out, "report.txt").appendText(
            "$label: " + (if (off.isEmpty()) "nothing off screen" else "OFF SCREEN ${off.joinToString(" | ")}") +
                (if (cut.isEmpty()) "" else " · TEXT CUT: ${cut.joinToString(" | ")}") + shot + "\n"
        )
        assertTrue("$label: off screen: $off", off.isEmpty())
    }

    @Test
    fun followUps() = shoot("followups", { FollowUpsScreen(0, {}, {}) }, open = "Tile order confirm")

    @Test
    fun needsYou() = shoot("needsyou", { ReviewPage(0, {}, {}, {}) }, open = "Send rate list")

    @Test
    fun myTasks() = shoot("mytasks", { MyTasksScreen(0) }, open = "Cement stock count")

    @Test
    fun appearance() = shoot("appearance", { AppearanceSettingsScreen {} })

    @Test
    fun home() = shoot("home", {
        HomeScreen(
            resumeKey = 0, onOpenCalls = {}, onOpenTexts = { _, _ -> }, onOpenSetup = {}, onOpenRecordingSettings = {},
            onOpenToSchedule = {}, onOpenDossierReview = {}, onOpenPeople = {}, onOpenPerson = {},
            onOpenItem = {},
        )
    })

    /** A cart and two sent demands, so the store screens show what a contractor sees. */
    private fun storeData(): StoreDemand.Section {
        StoreDemand.listenCatalogue(ctx)
        val depts = StoreDemand.catalogue.value!!.depts
        val pprc = depts[1].sections[0]
        fun l(s: StoreDemand.Section, i: Int, size: String, qty: Int) = StoreDemand.line(s, s.items[i], size).copy(qty = qty)
        val lines = listOf(l(depts[0].sections[0], 0, "", 50), l(depts[0].sections[2], 0, "", 4000), l(pprc, 1, "25 mm", 12), l(pprc, 1, "32 mm", 4), l(pprc, 0, "25 mm", 20))
        StoreDemand.edit(ctx) { StoreDemand.Cart(lines, "House 19A") }
        val parts = StoreDemand.partsOf(lines).mapIndexed { i, ls ->
            StoreDemand.Part("1000.${i + 1}", ls[0].section, ls[0].site, if (ls[0].site) "ordered" else "sent", ls, setOf(0), if (i == 0) "ordered, it comes to your site" else "")
        }
        StoreDemand.mine.value = listOf(StoreDemand.Demand(1000, "House 19A", System.currentTimeMillis(), parts))
        return pprc
    }

    @Test
    fun storeFront() { storeData(); shoot("store-front", { StoreShopScreen({}, {}, {}) }, dark = false) }

    @Test
    fun storeDept() { storeData(); shoot("store-dept", { StoreShopScreen({}, {}, {}) }, open = "Plumbing", dark = false) }

    @Test
    fun storeSizes() {
        val s = storeData()
        shoot("store-sizes", { SizesContent(s, s.items[1], StoreDemand.cart.value.lines) {} }, dark = false)
    }

    @Test
    fun storeFind() {
        storeData()
        shoot("store-find", { StoreShopScreen({}, {}, {}) }, dark = false) { rule.onNode(hasSetTextAction()).performTextInput("25 mm elbow") }
    }

    @Test
    fun storeCart() { storeData(); shoot("store-cart", { StoreShopScreen({}, {}, {}) }, open = "See cart") }

    @Test
    fun storeMine() { storeData(); shoot("store-mine", { MyDemandsScreen({}, {}) }) }

    @Test
    fun storeMineOpen() { storeData(); shoot("store-mine-open", { MyDemandsScreen(null, {}) }, open = "PPRC") }

    @Test
    fun contractorSignIn() = shoot("contractor-sign-in", { SignInGateScreen() }, open = "I am a contractor", dark = false)

    /** One material card as the cloud makes it. */
    private fun mat(step: String, city: String = "local", dest: String = "store", refill: Boolean = false, ticks: Map<String, String> = emptyMap(), batches: Int = 0): TeamTask {
        val lines = listOf(MatLine(0, "PPRC elbow", "25 mm", "pcs", "", 40, 0, 0, emptyMap()), MatLine(1, "PPRC pipe", "32 mm", "ft", "", 1200, 0, 1100, emptyMap()))
        val now = System.currentTimeMillis()
        return TeamTask(id = "mt_$step", title = "${step}: PPRC pipes and fittings", fromUid = "a", fromName = "Contractor One", toUid = "b", toName = "Person Two", toPhone = "", viewers = listOf("a", "b"),
            createdAt = now - 3_600_000L, deadline = now + 7_200_000L, urgent = false, dateBy = Team.GIVER_DATE, due = now + 7_200_000L, status = Team.DATED, seenAt = 1L, doneAt = 0L,
            checkedAt = 0L, moreDue = 0L, moreReason = "", moreAt = 0L, reason = "", passedTo = "", events = emptyList(),
            ticks = ticks.mapValues { PlotTick(now, "Person Two", it.value) },
            mat = Mat(step, "1000", "1000.3", "PPRC pipes and fittings", "19A", now + 86_400_000L, "Send the long pieces first", emptyList(), null, refill, "a", "Contractor One", "03001234567",
                lines, dest, "Bilal Sanitary Store", "03211234567", "4471", 1850, "", city, "", batches, "", 0L, "", emptyMap(), 0L, false, "", "", 0L, "Person Two", "03001234567", true))
    }

    private fun card(step: String, t: TeamTask) = shoot("mat-$step", {
        androidx.compose.foundation.lazy.LazyColumn { item { MatTaskCard(t, System.currentTimeMillis(), false, 0L, false, RowPos.SINGLE, true, {}, {}) } }
    }, dark = step == "buy" || step == "recv")

    @Test fun matCheck() = card("check", mat("check", ticks = mapOf("L0" to "25")))
    @Test fun matBuy() = card("buy", mat("buy", city = "other"))
    @Test fun matBilty() = card("bilty", mat("bilty"))
    @Test fun matPay() = card("pay", mat("pay"))
    @Test fun matRecv() = card("recv", mat("recv", ticks = mapOf("L0" to "30")))
    @Test fun matMatch() = card("match", mat("match"))
    @Test fun matSite() = card("site", mat("site", dest = "site"))
    @Test fun matVerify() = card("verify", mat("verify", dest = "site"))
    @Test fun matBill() = card("bill", mat("bill", dest = "site"))
    @Test fun matHand() = card("hand", mat("hand"))

    /** What a card asks for before Done, and what is still to buy (the same rules as functions/material.js). */
    @Test
    fun matRules() {
        val check = mat("check", ticks = mapOf("L0" to "25"))
        assertTrue(MatFlow.toBuy(check).map { it.qty } == listOf(15, 1200) && MatFlow.blocked(check) != null)
        assertTrue(MatFlow.blocked(mat("check", ticks = mapOf("sent" to ""))) == null)
        assertTrue(MatFlow.blocked(mat("check", ticks = mapOf("L0" to "40", "L1" to "1200"))) == null)
        // A refill never comes from the store itself.
        assertTrue(MatFlow.toBuy(mat("check", refill = true, ticks = mapOf("L0" to "40"))).size == 2)
        val all = mapOf("L0" to "40", "L1" to "1200", "match" to "")
        assertTrue(MatFlow.blocked(mat("recv", ticks = all)) != null && MatFlow.blocked(mat("recv", ticks = all + ("grn" to "88"))) == null)
        assertTrue(MatFlow.blocked(mat("recv", ticks = all + ("L0" to "10") + ("grn" to "88")))!!.startsWith("30 "))
        assertTrue(MatFlow.blocked(mat("buy", ticks = mapOf("sent" to ""))) == null && MatFlow.blocked(mat("buy", city = "other", ticks = mapOf("sent" to ""))) != null)
        assertTrue(MatFlow.count(mat("bill", ticks = mapOf("B0" to "40"))) == (1 to 3))
        // To purchaser shows the people ticked on the website, and nobody when none is.
        val team = listOf("a", "b", "c").map { TeamMember(it, it, "", "", Team.MEMBER, "", emptyList(), "active", 0L, 0L) }
        assertTrue(MatFlow.buyers(team).isEmpty())
        MatFlow.flow.value = mapOf("who" to mapOf("buy" to listOf("b", "c")))
        assertTrue(MatFlow.buyers(team).map { it.uid } == listOf("b", "c"))
        MatFlow.flow.value = emptyMap()
        // One line for one thing on the Timeline.
        val log = listOf(TaskEvent(1L, "sent"), TaskEvent(2L, "called"))
        assertTrue(Team.goneLines(log, null, 3L) { it == "sent" } == log.take(1))
        assertTrue(Team.goneLines(log, "called", 3L) { false } == log.drop(1) && Team.goneLines(log, "sent", 3L) { false }.isEmpty())
        assertTrue(Team.goneLines(log, "called", 700_000L) { false }.isEmpty())
    }

    @Test
    fun storeSearch() {
        storeData()
        val cat = StoreDemand.catalogue.value!!
        fun found(q: String) = StoreDemand.search(cat, q).map { it.item.name + "|" + it.size }
        assertTrue(found("25 mm elbow").containsAll(listOf("PPRC elbow|25 mm", "PPRC elbow 45°|25 mm")))
        assertTrue(found("25mm Elbows") == found("25 mm elbow") && found("۲۵ ایم ایم ایلبو") == found("25 mm elbow"))
        assertTrue(found("2 inch elbow") == listOf("PVC elbow|2 inch"))
        assertTrue(found("zzz").isEmpty() && found(" ").isEmpty())
        // Every item's picture is inside the app.
        val files = ctx.assets.list("")!!.toSet()
        val keys = cat.depts.flatMap { d -> listOf(d.pic) + d.sections.flatMap { s -> listOf(s.pic) + s.items.map { it.pic } } }.distinct()
        assertTrue("missing: ${keys.filter { "$it.webp" !in files }}", keys.all { "$it.webp" in files })
        // Same item + size is one line, 0 takes it out; one part for each section.
        val lines = StoreDemand.cart.value.lines
        assertTrue(StoreDemand.withQty(lines, lines[0], 60).size == lines.size && StoreDemand.withQty(lines, lines[0], 0).size == lines.size - 1)
        assertTrue(StoreDemand.partsOf(lines).map { it.size } == listOf(1, 1, 3))
    }
}
