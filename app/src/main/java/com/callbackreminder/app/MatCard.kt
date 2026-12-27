package com.callbackreminder.app

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Material cards (locked pictures store-manager-screens.png and other-roles-screens.png): the same TaskCard as every task, in
 * light blue, with the items and the short checklist under it. What each card asks for and writes is in MatFlow.
 */

@Composable
internal fun MatTaskCard(
    tt: TeamTask, now: Long, done: Boolean, doneAt: Long, highlighted: Boolean, pos: RowPos?, expanded: Boolean, onToggle: () -> Unit, onTick: () -> Unit,
    starred: Boolean = false, onStar: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val m = tt.mat ?: return
    val flow by MatFlow.flow.collectAsState()
    val waiting = tt.waitAt > 0L
    val tryDone = {
        val why = MatFlow.blocked(tt)
        if (why != null) Toast.makeText(ctx, why, Toast.LENGTH_SHORT).show() else onTick()
    }
    val (n, all) = remember(tt, flow) { MatFlow.count(tt) }
    val from = when (m.step) {
        "check" -> if (m.refill) "for the store" else "from ${m.conName.ifBlank { tt.fromFirst }}, contractor"
        "buy", "bilty", "pay" -> "from ${tt.fromRole.ifBlank { tt.fromFirst }}"
        "hand" -> "${m.conName}, contractor"
        "bill" -> listOf(m.vendorName, "goes to the site").filter { it.isNotBlank() }.joinToString(" · ")
        "match" -> listOf(m.vendorName, "by bilty").filter { it.isNotBlank() }.joinToString(" · ")
        else -> m.vendorName
    }
    TaskCard(
        title = tt.title,
        done = done,
        onTick = tryDone,
        time = if (done) "Done " + Fmt.dueLabel(doneAt) else tt.due.takeIf { it > 0L }?.let { Fmt.dueLabel(it) },
        late = !waiting && tt.due in 1..now,
        person = if (m.refill) "Store" else m.house,
        personIcon = Icons.Rounded.Place,
        chips = listOfNotNull(
            RowChip("🔴 Urgent", ChipTone.RED).takeIf { !done && tt.urgent },
            RowChip("Needed ${MatFlow.day(m.needBy)}", ChipTone.ORANGE).takeIf { !done && m.needBy > 0L && m.step in setOf("check", "buy") },
            RowChip("Bilty ${m.biltyNo}", ChipTone.MUTED).takeIf { m.step == "pay" && m.biltyNo.isNotBlank() },
            when (m.step) {
                "check", "hand" -> RowChip(if (m.live.size == 1) "1 item" else "${m.live.size} items", ChipTone.MUTED)
                else -> RowChip("$n/$all", ChipTone.MUTED).takeIf { all > 0 }
            },
            RowChip("TEST · ${tt.role}", ChipTone.ORANGE).takeIf { tt.test },
        ),
        sub = listOf("Demand ${m.partNo}", from).filter { it.isNotBlank() }.joinToString(" · "),
        starred = starred,
        onStar = if (done) null else onStar,
        noTimeChip = false,
        banner = when {
            done -> null
            waiting -> CardBanner("Waiting for ${MatFlow.waitsFor(tt) ?: "goods"} · since ${TeamUi.shortWhen(tt.waitAt)}" +
                if (tt.waitUntil > 0L) " · comes ${PlotUi.comes(tt.waitUntil, tt.waitTimed)}" else "", ChipTone.ORANGE)
            m.step == "hand" -> CardBanner("Ready · contractor told at ${TeamUi.shortWhen(tt.createdAt)}", ChipTone.GREEN)
            tt.status == Team.REOPENED && tt.reason.isNotBlank() -> CardBanner(tt.reason, ChipTone.RED)
            else -> null
        },
        tint = CardColours.PALETTE.first { it.name == "Sky" }.fill(LocalDarkTheme.current).takeIf { !done },
        panelFromEdge = true,
        expanded = expanded,
        onClick = onToggle,
        highlighted = highlighted,
        pos = pos,
    ) { MatPanel(tt, m, open = tt.open && !done, onDone = onTick) }
}

private enum class MatAsk { WAIT, CHANGE, CLOSE_REST, NOT_CORRECT, ASK_BUYER, PICK_BUYER, NOT_URGENT }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatPanel(t: TeamTask, m: Mat, open: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val flow by MatFlow.flow.collectAsState()
    DisposableEffect(Unit) {
        val regs = MatFlow.listen()
        onDispose { regs.forEach { it.remove() } }
    }
    LaunchedEffect(t.id) { TeamSync.markOpened(ctx, t.id) }
    var who by remember { mutableStateOf<Boolean?>(null) }   // true = WhatsApp, false = Call
    var ask by remember { mutableStateOf<MatAsk?>(null) }
    // The part "TO BUY" stays open once he starts to order.
    var ordering by rememberSaveable(t.id) { mutableStateOf(false) }
    val checks = remember(t, flow) { MatFlow.checks(m) }

    var msgs by remember(t.id) { mutableStateOf<List<TeamMsg>>(emptyList()) }
    val photosNeeded = checks.any { it.kind == MatFlow.Kind.PHOTO } || m.step in setOf("bilty", "pay", "match", "verify", "bill")
    if (photosNeeded) DisposableEffect(t.id) {
        val reg = TeamRepo.watchMsgs(t.id) { all -> msgs = all.filter { it.kind == Team.PHOTO && it.checkLine.isNotEmpty() && it.data != null && !it.isDeleted } }
        onDispose { reg?.remove() }
    }
    var photoFor by remember { mutableStateOf("") }
    val addPhoto = rememberTeamPhotoPicker(multi = true, send = true) { bytes ->
        checks.firstOrNull { it.key == photoFor }?.let { c ->
            TeamRepo.send(t, Team.PHOTO, c.label, tag = Team.PROOF, data = bytes, checkLine = c.key)
            if (c.key !in t.ticks) MatFlow.tick(t, c.key, "")
        }
    }

    if (m.step == "check") MatNote(m)
    if (m.step in setOf("bilty", "match", "pay")) MatCopies(m, msgs)
    if (m.step == "pay") Surface(shape = RoundedCornerShape(12.dp), color = cs.surface, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Amount to pay", fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
            Text("Rs ${MatFlow.num(m.amount)}", fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold)
        }
    }

    // ---- the items
    val key = MatFlow.lineKey(m.step)
    if (m.step == "check" && open && !m.refill && m.live.any { MatFlow.qty(t, it) == null }) Surface(
        onClick = { MatFlow.allIn(t) }, shape = RoundedCornerShape(12.dp), color = cs.surface, modifier = Modifier.fillMaxWidth().height(40.dp).padding(bottom = 4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.primary, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("All in stock", color = cs.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp)
        }
    }
    if (m.step != "pay" && m.step != "bilty") m.live.forEachIndexed { i, l ->
        if (i > 0) HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
        val q = if (key != null) MatFlow.qty(t, l) else null
        val asked = MatFlow.pcs(l.qty, l.unit)
        when (m.step) {
            "bill" -> {
                val site = m.siteQty[l.k]
                MatRow(m, l, null, l.label, if (m.siteAt == 0L) "not received at site yet" else "Site received ${MatFlow.num(site ?: 0)} · ${m.siteName} · ${TeamUi.shortWhen(m.siteAt)}", false) {
                    Icon(if (m.siteAt > 0L) Icons.Rounded.Check else Icons.Rounded.Schedule, contentDescription = if (m.siteAt > 0L) "Received" else "Not yet",
                        tint = if (m.siteAt > 0L) Tones.done.fg else Tones.amber.fg, modifier = Modifier.padding(end = 6.dp).size(20.dp))
                }
                MatRow(m, null, q != null, "Bill received", "Quantity on the bill", false, open, { MatFlow.tick(t, "B${l.k}", if (q == null) "${l.qty}" else null) }) {
                    MatNumber(q?.toString().orEmpty(), l.unit, open, "Bill quantity of ${l.label}") { MatFlow.tick(t, "B${l.k}", it) }
                }
                if (q != null && site != null && q != site) MatRed("Bill says ${MatFlow.num(q)}, site received ${MatFlow.num(site)}. ${MatFlow.num(kotlin.math.abs(q - site))} ${if (site < q) "short" else "more"}.")
            }
            "verify" -> {
                val off = l.qty - l.got
                MatRow(m, l, null, "${l.label}: received ${MatFlow.num(l.got)}", "ordered ${MatFlow.num(l.qty)}" + if (off == 0) "" else " · ${MatFlow.num(kotlin.math.abs(off))} ${if (off > 0) "short" else "more"}", off != 0) {}
            }
            "check", "recv", "match", "site" -> if (m.step == "check" && m.refill) MatRow(m, l, null, l.label, "for the store", false) { MatQty(l) } else {
                val word = when (m.step) { "check" -> "asked"; "match" -> "on the bill"; else -> "ordered" }
                val miss = q != null && q < l.qty
                MatRow(m, l, q != null, l.label, "$word $asked" + if (miss) " · ${MatFlow.num(l.qty - q!!)} short" else "", miss, open, { MatFlow.tick(t, "L${l.k}", if (q == null) "${l.qty}" else null) }) {
                    MatNumber(q?.toString().orEmpty(), if (m.step == "check") l.unit else "came", open, (if (m.step == "check") "In stock: " else "Came: ") + l.label) { MatFlow.tick(t, "L${l.k}", it) }
                }
            }
            else -> MatRow(m, l, null, l.label, if (m.step == "hand" && l.more > 0) "${MatFlow.num(l.more)} more are being bought" else "", false) { MatQty(l) }
        }
    }
    if (m.step == "bill") {
        val bad = m.verAt > 0L && !m.verOk
        MatRow(m, null, null, if (m.verAt == 0L) "Admin: not verified yet" else if (m.verOk) "Admin verified" else "Admin: not correct",
            if (m.verAt == 0L) "" else m.verName + " · " + TeamUi.shortWhen(m.verAt) + if (bad && m.verReason.isNotBlank()) " · “${m.verReason}”" else "", bad) {
            Icon(if (m.verOk) Icons.Rounded.Check else if (bad) Icons.Rounded.Close else Icons.Rounded.Schedule, contentDescription = null,
                tint = if (m.verOk) Tones.done.fg else if (bad) cs.error else Tones.amber.fg, modifier = Modifier.padding(end = 6.dp).size(20.dp))
        }
        MatStrip(t, msgs.filter { it.checkLine == "in:goods" || it.checkLine == "ver" }, "from the site")
    }
    if (m.step == "verify") MatStrip(t, msgs.filter { it.checkLine == "in:goods" }, "${m.conName}, contractor\n${TeamUi.shortWhen(m.gotAt)}")

    // ---- what must be bought
    val buy = if (m.step == "check") MatFlow.toBuy(t) else emptyList()
    val buying = m.step == "check" && buy.isNotEmpty() && (m.refill || ordering || m.toSite || "sent" in t.ticks || m.live.any { l -> MatFlow.qty(t, l)?.let { it < l.qty } == true })
    if (buying) {
        val one = buy.singleOrNull()
        if (!m.refill) Text("TO BUY · " + (one?.let { "${MatFlow.pcs(it.qty, it.unit)} of ${it.label}" } ?: "${buy.size} items").uppercase(), fontSize = 11.5.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.ExtraBold, color = cs.error, modifier = Modifier.padding(top = 8.dp, bottom = 5.dp))
        if (!m.refill) MatSwitch("Goes to ${m.house}", "Comes to store", m.dest != "site", open) { MatFlow.set(t, "dest", if (it) "store" else "site") }
    }
    if (m.step == "buy") MatSwitch("Local vendor", "Other city", m.city == "other", open) { MatFlow.set(t, "city", if (it) "other" else "local") }

    // ---- the checklist
    if (m.step != "check" || buying) checks.forEach { c ->
        val mark = t.ticks[c.key]
        val sub = if (c.key == "sent" && mark != null) listOf(m.vendorName, TeamUi.shortWhen(mark.at)).filter { it.isNotBlank() }.joinToString(" · ") else c.sub
        val photos = msgs.filter { it.checkLine == c.key }
        val flip = {
            when {
                c.kind == MatFlow.Kind.PHOTO && mark == null && photos.isEmpty() -> { photoFor = c.key; addPhoto() }
                c.key == "sent" -> MatFlow.orderSent(t, mark == null)
                c.kind == MatFlow.Kind.NUMBER && mark == null -> Toast.makeText(ctx, "Type it in the box", Toast.LENGTH_SHORT).show()
                else -> MatFlow.tick(t, c.key, if (mark == null) "" else null)
            }
        }
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
        MatRow(m, null, mark != null, c.label, sub, false, open, flip, faded = c.kind == MatFlow.Kind.PHOTO && photos.isEmpty() && mark == null) {
            if (c.kind == MatFlow.Kind.NUMBER) MatNumber(mark?.value.orEmpty(), if (c.number == "Rs") "Rs" else "", open, c.label, money = c.number == "Rs") { MatFlow.tick(t, c.key, it) }
        }
        if (c.kind == MatFlow.Kind.PHOTO) PlotLinePhotos(t, photos, open, onAdd = { photoFor = c.key; addPhoto() }) { x ->
            TeamRepo.deleteMsgId(t, x.id)
            if (photos.size == 1 && mark != null) MatFlow.tick(t, c.key, null)
        }
    }

    val (n, all) = MatFlow.count(t)
    val still = if (m.step in setOf("recv", "match") && m.live.all { MatFlow.qty(t, it) != null }) MatFlow.short(t) else 0
    if (still > 0) MatRed("${MatFlow.num(still)} still to come." + if (m.restClosed.isNotBlank()) " Closed: ${m.restClosed}" else "")
    if (m.step == "check") { if (!m.refill) Text("${m.live.count { MatFlow.qty(t, it) != null }} of ${m.live.size} in stock", fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)) }
    else if (all > 0) Text("$n of $all ticked", fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    MatFlow.next(t)?.let { Text(boldLead("Next: ", it), fontSize = 12.5.sp, lineHeight = 16.sp, color = cs.onSurfaceVariant) }

    if (open) {
        Spacer(Modifier.height(6.dp))
        val waiting = t.waitAt > 0L
        val ready = MatFlow.blocked(t) == null
        val what = MatFlow.waitsFor(t)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val label = when (m.step) { "pay" -> "Paid"; "hand" -> "Handed over"; "site" -> "Received"; "verify" -> "Verified"; else -> "Done" }
            BarSlot(Icons.Rounded.Check, label, Tones.done.pair, if (ready) onDone else null, true, Modifier.weight(1f))
            if (m.step == "check") BarSlot(Icons.Rounded.Person, "To purchaser", chipColors(ChipTone.ORANGE), if (buy.isEmpty()) null else ({ ask = MatAsk.PICK_BUYER }), true, Modifier.weight(1f))
            if (m.step == "verify") BarSlot(Icons.AutoMirrored.Rounded.Undo, "Not correct", Tones.late.pair, { ask = MatAsk.NOT_CORRECT }, true, Modifier.weight(1f))
            if (what != null) BarSlot(
                null, if (waiting) (if (what == "vendor") "Vendor answered" else "${what.removePrefix("the ").replaceFirstChar { it.uppercase() }} came") else if (m.step == "site") "Not come yet" else "Waiting for $what",
                chipColors(ChipTone.ORANGE),
                {
                    if (waiting) PlotActions.stopWaiting(ctx, t, "${what.replaceFirstChar { it.uppercase() }} came")
                    else if (what == "the rest" && still > 0 && MatFlow.on("grnNo", true) && "grn" !in t.ticks) Toast.makeText(ctx, "Type the GRN number for what came first", Toast.LENGTH_SHORT).show()
                    else ask = MatAsk.WAIT
                }, true, Modifier.weight(1f), lines = 2,
            )
            BarSlot(Icons.Rounded.Call, "Call", Tones.call.pair, { who = false; if (m.step == "check") ordering = true }, true, Modifier.weight(1f))
            BarSlot(null, "WhatsApp", WhatsAppGreen to WhatsAppInk, { who = true; if (m.step == "check") ordering = true }, true, Modifier.weight(1f))
        }
    }
    val buyer = m.buyer.ifBlank { t.fromUid.takeIf { t.fromRole.equals("purchaser", ignoreCase = true) }.orEmpty() }
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        PlotLink(TeamUi.timelineLabel(t)) { TeamUi.openTimeline(t.id) }
        if (open && m.step in setOf("recv", "match") && buyer.isNotBlank()) PlotLink("Ask purchaser") { ask = MatAsk.ASK_BUYER }
        if (open && m.step == "check" && t.urgent) PlotLink("Not urgent") { ask = MatAsk.NOT_URGENT }
        if (open && still > 0 && m.restClosed.isBlank()) PlotLink("Close the rest") { ask = MatAsk.CLOSE_REST }
        if (open && m.step in setOf("check", "buy", "recv", "match", "bill")) Text("Change or cancel", color = cs.error, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            modifier = Modifier.clickable { ask = MatAsk.CHANGE }.padding(vertical = 5.dp))
    }

    who?.let { wa -> MatWhoSheet(t, m, wa) { who = null } }
    val close = { ask = null }
    when (ask) {
        MatAsk.WAIT -> {
            val what = MatFlow.waitsFor(t) ?: "goods"
            val came = m.live.sumOf { MatFlow.qty(t, it) ?: 0 }
            PlotWaitDialog(
                close, title = if (m.step == "site") "Not come yet" else "Waiting for $what",
                body = if (what == "the rest" && still > 0) "${MatFlow.num(still)} still to come. The ${MatFlow.num(came)} that came are ready${if (m.refill) "" else " for the contractor"}. Your time stops while waiting."
                    else "Write why. Your time stops while waiting and is given back when it comes.",
                whenHead = "WHEN WILL IT COME? (OPTIONAL)",
            ) { r, until, timed -> close(); MatFlow.startWaiting(ctx, t, r, until, timed) }
        }
        MatAsk.CLOSE_REST -> TeamReasonDialog("Close the rest", "${MatFlow.num(still)} are not coming. The contractor gets a message with your reason.",
            listOf("Vendor has no more", "Not needed"), "Close the rest", close) { r, extras -> close(); MatFlow.closeRest(t, r.trim()); sendExtras(t, extras) }
        // Photos and voice go on the Timeline first, so they travel with the answer to the store manager.
        MatAsk.NOT_CORRECT -> TeamReasonDialog("Not correct", "Write what is wrong. The store manager and the contractor see it.",
            listOf("Quantity is less", "Quality is bad", "Goods not there"), "Not correct", close) { r, extras -> close(); sendExtras(t, extras); MatFlow.notCorrect(t, r.trim()) }
        MatAsk.CHANGE -> MatChange(t, m, close)
        MatAsk.ASK_BUYER -> MatAskBuyer(t, m, buyer, close)
        MatAsk.NOT_URGENT -> AlertDialog(
            onDismissRequest = close, title = { Text("Not urgent?") },
            text = { Text("This card and every next step of it stop being urgent. You can't switch it back on.") },
            confirmButton = { Button(onClick = { close(); MatFlow.notUrgent(t) }) { Text("Not urgent") } },
            dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        )
        MatAsk.PICK_BUYER -> MatPickBuyer(t.test, MatFlow.buyers(), close) { b -> close(); MatFlow.toPurchaser(t, b.takeUnless { t.test }); onDone() }
        null -> Unit
    }
}

// -------------------------------------------------------------------- pieces

/** One line: box (when it can be ticked), picture, name with a small line under it, and the number at the end. */
@Composable
private fun MatRow(
    m: Mat, l: MatLine?, on: Boolean?, title: String, sub: String, red: Boolean, open: Boolean = false, onClick: (() -> Unit)? = null, faded: Boolean = false, end: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().then(if (open && onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 46.dp).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        if (on != null) Checkbox(checked = on, onCheckedChange = if (open && onClick != null) ({ onClick() }) else null, modifier = Modifier.size(36.dp).alpha(if (faded) 0.4f else 1f))
        if (l != null) {
            MatPic(m, l.pic)
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f).padding(start = if (l == null && on == null) 4.dp else 0.dp, end = 6.dp)) {
            Text(title, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
            if (sub.isNotBlank()) Text(sub, fontSize = 11.5.sp, lineHeight = 15.sp, color = if (red) cs.error else cs.onSurfaceVariant, fontWeight = if (red) FontWeight.Bold else FontWeight.Normal)
        }
        end()
    }
}

@Composable
private fun MatPic(m: Mat, pic: String) {
    val ctx = LocalContext.current
    val key = if (pic.startsWith("d_")) "d_${m.demand}_${pic.drop(2)}" else pic
    val b by produceState(StoreDemand.picNow(key), key) { value = StoreDemand.pic(ctx, key) }
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).background(Color.White)) {
        b?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(36.dp)) }
    }
}

@Composable
private fun MatQty(l: MatLine) = Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(end = 4.dp)) {
    Text(MatFlow.num(l.qty), fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold)
    if (l.unit.isNotBlank()) Text(" ${l.unit}", fontSize = 11.5.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The number box at the end of a line: saves by itself a moment after typing, and when he leaves it. */
@Composable
private fun MatNumber(value: String, unit: String, open: Boolean, what: String, money: Boolean = false, onSave: (String?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    var v by remember { mutableStateOf(value) }
    var here by remember { mutableStateOf(false) }
    val save by rememberUpdatedState(onSave)
    val saved by rememberUpdatedState(value)
    fun keep() { if (v != saved) save(v.takeIf { it.isNotBlank() }) }
    LaunchedEffect(value) { if (!here) v = value }
    LaunchedEffect(v) { if (here && v != saved) { kotlinx.coroutines.delay(700); keep() } }
    DisposableEffect(Unit) { onDispose { if (here) keep() } }
    Row(
        Modifier.width(if (money) 112.dp else 98.dp).height(40.dp).clip(RoundedCornerShape(11.dp)).background(cs.surface.copy(alpha = if (open) 1f else 0.5f))
            .border(1.dp, if (here) cs.primary else cs.outline, RoundedCornerShape(11.dp)).padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (money) Text("Rs", fontSize = 11.sp, lineHeight = 14.sp, color = cs.onSurfaceVariant)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (v.isEmpty()) Text("Number", fontSize = 12.sp, lineHeight = 16.sp, color = cs.onSurfaceVariant.copy(alpha = 0.7f), maxLines = 1, softWrap = false)
            BasicTextField(
                v, { x -> v = x.filter { it in '0'..'9' }.take(if (money || unit.isEmpty()) 9 else 5) }, enabled = open, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold, color = cs.onSurface, textAlign = TextAlign.End),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { keep(); focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = what }.onFocusChanged { if (here && !it.isFocused) keep(); here = it.isFocused },
            )
        }
        if (unit.isNotBlank() && !money && v.isNotEmpty()) Text(unit, fontSize = 10.5.sp, lineHeight = 13.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(36.dp))
    }
}

@Composable
private fun MatRed(text: String) = Surface(shape = RoundedCornerShape(10.dp), color = Tones.red.bg, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text(text, color = Tones.red.fg, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
}

@Composable
private fun MatSwitch(a: String, b: String, second: Boolean, open: Boolean, onPick: (Boolean) -> Unit) =
    BoxTabs(listOf(a, b), if (second) 1 else 0, { if (open && (it == 1) != second) onPick(it == 1) }, Modifier.fillMaxWidth().padding(vertical = 4.dp), small = true)

/** The contractor's note, photos and voice note, on the first card. */
@Composable
private fun MatNote(m: Mat) {
    val ctx = LocalContext.current
    if (m.note.isNotBlank()) Text(boldLead("Note: ", m.note), fontSize = 12.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(bottom = 4.dp))
    if (m.notePhotos.isNotEmpty()) {
        val photos by produceState(emptyList<ByteArray>(), m.demand) { value = m.notePhotos.mapNotNull { StoreDemand.photo(m.demand, it) } }
        MatThumbs(photos, "from the contractor") {}
    }
    m.voice?.let { (i, ms) ->
        val b by produceState<ByteArray?>(null, m.demand) { value = StoreDemand.photo(m.demand, i) }
        VoicePlayer("mat-${m.demand}", b, ms, "", MaterialTheme.colorScheme.onSurface, Modifier.fillMaxWidth().padding(bottom = 4.dp))
    }
}

/** The bill and bilty photos the purchaser added, side by side. */
@Composable
private fun MatCopies(m: Mat, msgs: List<TeamMsg>) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple("in:bill", "Bill", m.vendorName), Triple("in:bilty", "Bilty", m.biltyNo)).forEach { (key, name, sub) ->
            val photos = msgs.filter { it.checkLine == key }.mapNotNull { it.data }
            var view by remember { mutableStateOf(false) }
            Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(cs.surface.copy(alpha = 0.6f)).clickable(enabled = photos.isNotEmpty()) { view = true }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                MatThumb(photos.firstOrNull())
                Column(Modifier.padding(start = 8.dp)) {
                    Text(name, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold)
                    Text(if (photos.isEmpty()) "No photo" else sub, fontSize = 11.5.sp, lineHeight = 14.sp, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (view) PhotoViewer(photos, onDismiss = { view = false })
        }
    }
}

@Composable
private fun MatThumb(bytes: ByteArray?) {
    val bmp = remember(bytes) { bytes?.let { TeamMedia.bitmap(it)?.asImageBitmap() } }
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (bmp != null) Image(bmp, contentDescription = "Photo", contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp))
    }
}

@Composable
private fun MatStrip(t: TeamTask, photos: List<TeamMsg>, by: String) = MatThumbs(photos.mapNotNull { it.data }, by) { i -> photos.getOrNull(i)?.let { TeamRepo.markPlayed(t.id, it) } }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatThumbs(photos: List<ByteArray>, by: String, onShown: (Int) -> Unit) {
    if (photos.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    var at by remember { mutableStateOf<Int?>(null) }
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(cs.surface.copy(alpha = 0.6f)).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        photos.forEachIndexed { i, b -> Box(Modifier.clickable { at = i }) { MatThumb(b) } }
        Text(by, fontSize = 11.5.sp, lineHeight = 14.sp, color = cs.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterVertically))
    }
    at?.let { PhotoViewer(photos, start = it, onDismiss = { at = null }, onShown = onShown) }
}

// -------------------------------------------------------------------- windows

private data class MatWho(val name: String, val number: String, val vendor: Boolean, val msg: String)

/** Who this card can call: vendors while ordering, else the people of this demand. */
private fun matPeople(t: TeamTask, m: Mat, vendors: List<MatVendor>): List<MatWho> {
    val staff = { uid: String, role: String -> TeamRepo.member(uid)?.takeIf { uid != TeamRepo.uid || t.test }?.let { MatWho("${it.first} · $role", it.waNumber, false, "") } }
    val con = MatWho("${m.conName} · contractor", m.conWa, false, if (m.step == "hand") "Demand ${m.partNo} is ready. Please come and collect it from the store." else "").takeIf { m.conWa.isNotBlank() }
    val vendor = MatWho(m.vendorName.ifBlank { "Vendor" }, m.vendorWa, true, "Demand ${m.partNo}").takeIf { m.vendorWa.isNotBlank() }
    val from = staff(t.fromUid, t.fromRole.ifBlank { "team" })
    return when (m.step) {
        "check", "buy" -> {
            val order = MatFlow.order(t)
            val mine = { v: MatVendor -> v.sells.any { it.equals(m.sec, ignoreCase = true) } }
            (vendors.filter(mine) + vendors.filterNot(mine)).filter { it.wa.isNotBlank() }
                .map { v -> MatWho(listOf(v.name + if (v.city == "other") ", other city" else "", v.sells.joinToString(", ")).filter { it.isNotBlank() }.joinToString(" · "), v.wa, true, order) }
        }
        "site" -> listOfNotNull(MatWho("${m.officeName.ifBlank { "Store manager" }} · store manager", m.officeWa, false, "").takeIf { m.officeWa.isNotBlank() })
        "verify", "hand" -> listOfNotNull(con, from)
        "pay" -> listOfNotNull(from)
        else -> listOfNotNull(vendor, from, m.buyer.takeIf { it.isNotBlank() && it != t.fromUid }?.let { staff(it, "purchaser") }, con.takeIf { m.step == "bill" })
    }.distinctBy { it.number + it.vendor }.filter { it.number.isNotBlank() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatWhoSheet(t: TeamTask, m: Mat, whatsApp: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val vendors by MatFlow.vendors.collectAsState()
    val ordering = m.step == "check" || m.step == "buy"
    val people = matPeople(t, m, vendors)
    var new by remember { mutableStateOf(false) }
    fun go(p: MatWho) {
        onDismiss()
        if (whatsApp) WhatsApp.open(ctx, p.number, p.msg) else dial(ctx, p.number)
        MatFlow.contact(t, p.name.substringBefore(" · "), p.number, whatsApp, ordering && p.vendor)
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        KeepAppScale {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 20.dp + navBarMissing()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (whatsApp) "WhatsApp who?" else "Call who?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (people.isEmpty()) Text(if (ordering) "No vendors yet. The office adds them on the website, in Settings › Material › Vendors." else "Nobody here has a number yet.", fontSize = 13.sp, color = cs.onSurfaceVariant)
                people.forEachIndexed { i, p ->
                    MatChoice((if (whatsApp) "💬 " else "📞 ") + p.name, if (!whatsApp || p.msg.isBlank()) "" else if (i > 0 && p.msg == people[0].msg) "Same message" else "“${p.msg}”", PlotUi.nice(p.number)) { go(p) }
                }
                if (ordering) Surface(onClick = { new = true }, shape = RoundedCornerShape(14.dp), color = cs.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(20.dp))
                        Text("New vendor", fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp, color = cs.onPrimaryContainer, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        Text("type name and number", fontSize = 12.sp, lineHeight = 15.sp, color = cs.onPrimaryContainer)
                    }
                }
                PlotSheetButton("Cancel", onDismiss)
            }
        }
    }
    if (new) {
        var name by remember { mutableStateOf("") }
        var number by remember { mutableStateOf("") }
        val ok = name.isNotBlank() && number.count(Char::isDigit) >= 10
        AlertDialog(
            onDismissRequest = { new = false }, title = { Text("New vendor") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name *") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(number, { x -> number = x.filter { it.isDigit() || it == '+' }.take(16) }, label = { Text("WhatsApp number *") }, placeholder = { Text("0300 1234567") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    Text("Saved in the vendors list on the website, marked New.", fontSize = 12.5.sp, lineHeight = 16.sp, color = cs.onSurfaceVariant)
                }
            },
            confirmButton = { Button(enabled = ok, onClick = { MatFlow.newVendor(t, name.trim(), number); new = false; go(MatWho(name.trim(), number, true, MatFlow.order(t))) }) { Text(if (whatsApp) "Open WhatsApp" else "Call") } },
            dismissButton = { TextButton(onClick = { new = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MatChoice(title: String, sub: String, end: String = "", onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (end.isNotBlank()) Text(end, fontSize = 13.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            }
            if (sub.isNotBlank()) Text(sub, fontSize = 13.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant, maxLines = 8, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Change or cancel an item: a new number (0 = cancel) and a short reason; the contractor sees both. */
@Composable
private fun MatChange(t: TeamTask, m: Mat, onDismiss: () -> Unit) {
    var line by remember { mutableStateOf(m.live.singleOrNull()) }
    var n by remember { mutableStateOf(m.live.singleOrNull()?.qty ?: 0) }
    val l = line
    val who = if (m.refill) "The person who asked" else m.conName.ifBlank { "The contractor" }
    if (l == null) AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Change or cancel") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Which item?")
                m.live.forEach { x -> MatChoice(x.label, "", MatFlow.pcs(x.qty, x.unit)) { line = x; n = x.qty } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Back") } },
    ) else TeamReasonDialog(
        "Change or cancel", "0 means cancel. $who gets a message with your reason.", listOf("Not available", "Wrong size", "Not needed"), if (n == 0) "Cancel item" else "Change", onDismiss,
        top = { MatStepper(m, l, n) { n = it } }, ready = n != l.qty,
    ) { r, extras -> onDismiss(); MatFlow.change(t, l, n, r.trim()); sendExtras(t, extras) }
}

@Composable
private fun MatStepper(m: Mat, l: MatLine, n: Int, onChange: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    MatPic(m, l.pic)
    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
        Text(l.label, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
        Text("asked ${MatFlow.pcs(l.qty, l.unit)}", fontSize = 12.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    QtyStepper(n, l.unit, onChange)
}

/** − 4 pcs +, and the number can be typed. */
@Composable
internal fun QtyStepper(n: Int, unit: String, onChange: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    @Composable fun step(icon: ImageVector, what: String, to: Int) = Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(cs.primary).clickable { onChange(to.coerceIn(0, StoreDemand.MAX_QTY)) }, contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = what, tint = cs.onPrimary, modifier = Modifier.size(20.dp)) }
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(cs.surfaceVariant).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
        step(Icons.Rounded.Remove, "One less", n - 1)
        Column(Modifier.width(50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicTextField(
                "$n", { x -> onChange(x.filter { it in '0'..'9' }.take(5).toIntOrNull() ?: 0) }, singleLine = true, cursorBrush = SolidColor(cs.primary),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold, color = cs.onSurface, textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Quantity" },
            )
            if (unit.isNotBlank()) Text(unit, fontSize = 9.5.sp, lineHeight = 12.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        step(Icons.Rounded.Add, "One more", n + 1)
    }
}

/** The people chosen on the website (Steps and people, Buy). Nobody chosen: nothing is sent, except a test, which always comes to the owner. */
@Composable
internal fun MatPickBuyer(test: Boolean, buyers: List<TeamMember>, onDismiss: () -> Unit, onPick: (TeamMember?) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(if (buyers.isEmpty()) "No purchaser chosen" else "To which purchaser?") },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (buyers.isEmpty()) Text("The owner chooses the purchasers on the website: Settings › Material › Steps and people › Buy.")
            if (test) Text("Test demand: the Buy card comes to you, not to the purchaser.")
            buyers.forEach { b -> MatChoice(b.name, b.designation) { onPick(b) } }
            if (test && buyers.isEmpty()) MatChoice("Send to me (test)", "") { onPick(null) }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)

/** Something is short: a ready message to the purchaser with the Timeline's own @ (Helping), never a new task (L12). */
@Composable
private fun MatAskBuyer(t: TeamTask, m: Mat, buyerUid: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val buyer = TeamRepo.member(buyerUid)
    val said = m.live.filter { l -> MatFlow.qty(t, l)?.let { it < l.qty } == true }.joinToString(" ") { l ->
        "${l.label}: ${MatFlow.num(l.qty)} on the bill, ${MatFlow.num(MatFlow.qty(t, l) ?: 0)} came, ${MatFlow.num(l.qty - (MatFlow.qty(t, l) ?: 0))} are short."
    }
    var text by remember { mutableStateOf("${buyer?.let { "@" + memberTag(it, TeamRepo.members.value) + " " }.orEmpty()}Demand ${m.partNo}: ${said.ifBlank { "…" }} Please ask the vendor.") }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Ask purchaser") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Goes on the Timeline with @. The purchaser sees it in the Helping list. Your task stays with you.")
                OutlinedTextField(text, { text = it }, label = { Text("Message") }, trailingIcon = voiceMic(text) { text = it }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), maxLines = 6)
            }
        },
        confirmButton = {
            Button(enabled = text.isNotBlank(), onClick = {
                onDismiss()
                if (buyer != null && buyer.uid != TeamRepo.uid) HelpRepo.mentionAll(HelpRef("t:${t.id}", t.title), listOf(buyer), t.events.map { it.at to it.text }, text)
                val ok = TeamRepo.send(t, Team.TEXT, text)
                Toast.makeText(ctx, if (ok) "Asked ${buyer?.first ?: "the purchaser"}" else "Couldn't send: check Settings › Team", Toast.LENGTH_SHORT).show()
            }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
