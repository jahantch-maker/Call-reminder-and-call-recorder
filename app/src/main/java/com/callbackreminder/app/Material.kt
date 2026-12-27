package com.callbackreminder.app

import android.content.Context
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Material: one step of a store demand on the phone (locks L4-L33). The cloud (functions/material.js) opens every step as a
 * normal team task with mat: true; this file reads it, says what its card asks for, and writes what its buttons do.
 */

/** One item on a material card. [raw] is the line as the cloud keeps it, so a changed quantity writes the rest back untouched. */
data class MatLine(
    val k: Int, val name: String, val size: String, val unit: String, val pic: String, val qty: Int, val more: Int, val got: Int, val raw: Map<String, Any?>,
) {
    val label get() = listOf(name, size).filter { it.isNotBlank() }.joinToString(" ")
}

data class MatVendor(val id: String, val name: String, val wa: String, val city: String, val sells: List<String>)

/** What a material step has besides a normal task. */
data class Mat(
    val step: String, val demand: String, val partNo: String, val sec: String, val house: String, val needBy: Long, val note: String,
    val notePhotos: List<Int>, val voice: Pair<Int, Long>?, val refill: Boolean, val conUid: String, val conName: String, val conWa: String,
    val lines: List<MatLine>, val dest: String, val vendorName: String, val vendorWa: String, val biltyNo: String, val amount: Int, val buyer: String,
    val city: String, val how: String, val batches: Int, val restClosed: String, val siteAt: Long, val siteName: String, val siteQty: Map<Int, Int>,
    val verAt: Long, val verOk: Boolean, val verName: String, val verReason: String, val gotAt: Long, val officeName: String, val officeWa: String, val sitePhoto: Boolean,
) {
    val toSite get() = dest == "site" && !refill
    val live get() = lines.filter { it.qty > 0 }

    /** The card shows a change at once, before the cloud answers. */
    fun with(f: Map<String, Any>): Mat {
        @Suppress("UNCHECKED_CAST")
        val v = f["vendor"] as? Map<String, Any?>
        return copy(
            lines = f["lines"]?.let(::linesOf) ?: lines, dest = f["dest"] as? String ?: dest, city = f["city"] as? String ?: city, how = f["how"] as? String ?: how,
            restClosed = f["restClosed"] as? String ?: restClosed, vendorName = v?.get("n")?.toString() ?: vendorName, vendorWa = v?.get("wa")?.toString() ?: vendorWa,
            batches = if ("batches" in f) batches + 1 else batches,
        )
    }

    companion object {
        private fun str(v: Any?) = v?.toString().orEmpty()
        private fun int(v: Any?) = (v as? Number)?.toInt() ?: 0
        private fun long(v: Any?) = (v as? Number)?.toLong() ?: 0L
        private fun map(v: Any?) = v as? Map<*, *> ?: emptyMap<Any, Any>()

        fun linesOf(v: Any?): List<MatLine> = (v as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.map { m ->
            val pic = str(m["pic"]).ifEmpty { (m["photo"] as? Number)?.let { "d_$it" }.orEmpty() }
            MatLine(int(m["k"]), str(m["name"]), str(m["size"]), str(m["unit"]), pic, int(m["qty"]), int(m["more"]), int(m["got"]), m.entries.associate { str(it.key) to it.value })
        }

        fun of(s: DocumentSnapshot): Mat? {
            if (s.getBoolean("mat") != true) return null
            val con = map(s.get("con")); val v = map(s.get("vendor")); val site = map(s.get("site")); val ver = map(s.get("ver")); val voice = map(s.get("voice")); val office = map(s.get("office"))
            return Mat(
                str(s.get("mstep")), str(s.get("demand")), str(s.get("partNo")), str(s.get("sec")), str(s.get("house")), long(s.get("needBy")), str(s.get("note")),
                (s.get("notePhotos") as? List<*>).orEmpty().map { int(it) }, voice["i"]?.let { int(it) to long(voice["ms"]) }, s.getBoolean("refill") == true,
                str(con["uid"]), str(con["name"]), str(con["wa"]), linesOf(s.get("lines")), str(s.get("dest")), str(v["n"]), str(v["wa"]), str(s.get("biltyNo")), int(s.get("amount")),
                str(s.get("buyer")), str(s.get("city")), str(s.get("how")), (s.get("batches") as? List<*>)?.size ?: 0, str(s.get("restClosed")),
                long(site["at"]), str(site["name"]), (site["q"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.associate { int(it["k"]) to int(it["qty"]) },
                long(ver["at"]), ver["ok"] == true, str(ver["name"]), str(ver["reason"]), long(s.get("gotAt")), str(office["n"]), str(office["wa"]), s.getBoolean("sitePhoto") != false,
            )
        }
    }
}

object MatFlow {
    /** config/storeFlow of the website (Settings › Material › Steps and people); empty = the standard way. */
    val flow = MutableStateFlow<Map<String, Any?>>(emptyMap())
    val vendors = MutableStateFlow<List<MatVendor>>(emptyList())
    private var asked = false

    private fun str(v: Any?) = v?.toString().orEmpty()
    fun on(key: String, normal: Boolean): Boolean = flow.value[key] as? Boolean ?: normal

    /** Live while a material card is open; Firestore keeps both for when there is no internet. */
    fun listen(): List<ListenerRegistration> {
        val team = TeamRepo.teamRef()?.takeIf { TeamRepo.activeNow } ?: return emptyList()
        return listOf(
            team.collection("config").document("storeFlow").healingListener { s, _ -> if (s != null) flow.value = s.data.orEmpty() },
            team.collection("vendors").healingListener { s, _ ->
                if (s != null) vendors.value = s.documents.map { d ->
                    MatVendor(d.id, str(d.get("n")), str(d.get("wa")), str(d.get("city")), (d.get("sells") as? List<*>).orEmpty().map(::str))
                }.sortedBy { it.name.lowercase() }
            },
        )
    }

    /** The settings come down once with the first material task, so a Done from a notification follows them too. */
    fun load() {
        if (asked) return
        asked = true
        TeamRepo.teamRef()?.collection("config")?.document("storeFlow")?.get()?.addOnSuccessListener { flow.value = it.data.orEmpty() }?.addOnFailureListener { asked = false }
    }

    // ---------------------------------------------------------------- what a card asks for
    enum class Kind { TICK, NUMBER, PHOTO }
    data class Check(val key: String, val label: String, val sub: String, val kind: Kind, val number: String = "Number")

    /** The tick key of a card's item lines: "L" = in stock / came, "B" = on the bill, null = the lines are only shown. */
    fun lineKey(step: String): String? = when (step) { "check", "recv", "match", "site" -> "L"; "bill" -> "B"; else -> null }

    private fun grn() = Check("grn", "Paper GRN made", "GRN number", if (on("grnNo", true)) Kind.NUMBER else Kind.TICK)

    /** The checklist under the items. */
    fun checks(m: Mat): List<Check> = when (m.step) {
        "check" -> listOf(Check("sent", "Order sent to vendor", "Tick after you send it on WhatsApp or by call", Kind.TICK))
        "buy" -> listOfNotNull(
            Check("sent", "Order sent to vendor", "Tick after you send it on WhatsApp or by call", Kind.TICK),
            Check("bill", "Photo of the bill", "", Kind.PHOTO).takeIf { m.city == "other" && on("bill", true) },
            Check("bilty", "Photo of the bilty", "", Kind.PHOTO).takeIf { m.city == "other" && on("bilty", true) },
            Check("biltyNo", "Bilty number", "", Kind.NUMBER).takeIf { m.city == "other" },
        )
        "recv" -> listOf(Check("match", "Goods match the bill", "", Kind.TICK), grn())
        "match" -> listOf(Check("match", "Bilty, bill and goods match", "", Kind.TICK), grn())
        "bill" -> listOf(grn())
        "bilty" -> listOf(Check("got", "Bilty received in the office", "", Kind.TICK), Check("amount", "Bilty amount", "", Kind.NUMBER, "Rs"))
        "site" -> if (m.sitePhoto) listOf(Check("goods", "Photo of the goods", "", Kind.PHOTO)) else emptyList()
        "hand" -> listOfNotNull(
            Check("slip", "Paper slip number", "", Kind.NUMBER).takeIf { on("slipNo", false) },
            Check("slipPhoto", "Photo of the signed slip", "", Kind.PHOTO).takeIf { on("slipPhoto", false) },
        )
        else -> emptyList()
    }

    /** The typed quantity of a line, or null while it isn't ticked. */
    fun qty(t: TeamTask, l: MatLine): Int? = t.ticks[lineKey(t.mat!!.step) + l.k]?.let { it.value.toIntOrNull() ?: 0 }

    /** Check and order: what must be bought, each line with the quantity still missing. */
    fun toBuy(t: TeamTask): List<MatLine> = t.mat!!.live.mapNotNull { l ->
        val n = if (t.mat.refill) 0 else qty(t, l) ?: 0
        if (n < l.qty) l.copy(qty = l.qty - n) else null
    }

    /** Receiving: what was ordered and has not come yet. */
    fun short(t: TeamTask): Int = t.mat!!.live.sumOf { l -> (l.qty - (qty(t, l) ?: 0)).coerceAtLeast(0) }

    /** Ticked and all lines of a card, for "2/3" and "2 of 3 ticked". */
    fun count(t: TeamTask): Pair<Int, Int> {
        val m = t.mat!!
        val lines = lineKey(m.step)?.let { key -> m.live.map { key + it.k } }.orEmpty()
        val all = lines + checks(m).map { it.key }
        return all.count { it in t.ticks } to all.size
    }

    /** What he waits for on this card ("goods", "bilty"…), or null when it has no Waiting button. */
    fun waitsFor(t: TeamTask): String? = t.mat!!.let { m ->
        when (m.step) {
            "buy" -> if (m.city == "other") "bilty" else "vendor"
            "recv", "match" -> if (m.batches > 0 || (m.live.any { qty(t, it) != null } && short(t) > 0)) "the rest" else "goods"
            "bill" -> "bill"
            "bilty" -> "bilty"
            "site" -> "goods"
            else -> null
        }
    }

    /** Why Done can't be tapped yet, or null. */
    fun blocked(t: TeamTask): String? {
        val m = t.mat ?: return null
        val left = checks(m).filter { it.key !in t.ticks }
        return when {
            t.waitAt > 0L -> "You are waiting on this card. Tap the orange button when it comes, then Done"
            m.step == "check" -> if (toBuy(t).isEmpty() || m.how == "buyer" || "sent" in t.ticks) null else "Tick what is in stock, and order the rest first"
            lineKey(m.step) != null && m.live.any { qty(t, it) == null } -> if (m.step == "bill") "Type the quantity on the bill first" else "Type how many came first"
            (m.step == "recv" || m.step == "match") && short(t) > 0 && m.restClosed.isBlank() -> "${"%,d".format(Locale.US, short(t))} still to come. Tap “Waiting for the rest”"
            left.isNotEmpty() -> left[0].let { if (it.kind == Kind.PHOTO) "${it.label} is needed first" else "Tick “${it.label}” first" }
            (m.step == "recv" || m.step == "match") && m.batches == 0 && m.live.all { qty(t, it) == 0 } -> "Nothing came? Use “Change or cancel”"
            m.step == "bill" && on("grnWaits", false) && !m.verOk -> "Waiting for the admin to verify the goods at site"
            else -> null
        }
    }

    // ---------------------------------------------------------------- texts
    fun num(n: Int): String = "%,d".format(Locale.US, n)
    fun pcs(n: Int, unit: String) = "${num(n)} $unit".trim()

    fun day(ms: Long): String {
        val d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
        return when (d) {
            LocalDate.now() -> "today"
            LocalDate.now().plusDays(1) -> "tomorrow"
            else -> d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
        }
    }

    /** The order as it is typed into WhatsApp for a vendor (L7); the owner can add a line of his own on the website. */
    fun order(t: TeamTask): String {
        val m = t.mat!!
        val lines = if (m.step == "check") toBuy(t) else m.live
        val by = Instant.ofEpochMilli(m.needBy).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
        return listOfNotNull(
            "Demand ${m.partNo}", *lines.map { "${it.label}: ${pcs(it.qty, it.unit)}" }.toTypedArray(), "Needed by: $by".takeIf { m.needBy > 0L },
            if (m.toSite) "Deliver to: ${m.house}" else "Deliver to: Store",
            "At site: ${m.conName} ${PhoneNo.show(m.conWa)}".trim().takeIf { m.toSite && m.conName.isNotBlank() },
            (flow.value["waText"] as? String)?.trim()?.takeIf { it.isNotEmpty() },
        ).joinToString("\n")
    }

    /** What comes after Done, under the list. */
    fun next(t: TeamTask): String? = t.mat!!.let { m ->
        when (m.step) {
            "check" -> if (toBuy(t).isEmpty()) "contractor is told to come and collect" else if (m.live.any { (qty(t, it) ?: 0) > 0 } || "sent" in t.ticks) null else "tick what is in stock, or buy it"
            "buy" -> if (m.city == "other") "Admin · Receive bilty" else if (m.toSite) "Contractor · Receive at site" else "Store manager · Receive goods + GRN"
            "recv", "match" -> if (m.refill) "goods are in the store" else "contractor is told to come and collect"
            "site" -> "Admin · Verify at site"
            "bilty" -> "Cashier · Pay bilty, Store manager · Match + GRN"
            else -> null
        }
    }

    // ---------------------------------------------------------------- what the buttons write
    private fun me() = TeamRepo.me.value

    fun tick(t: TeamTask, key: String, value: String?) = TeamRepo.plotUpdate(
        t, mapOf("ticks.$key" to if (value == null) FieldValue.delete() else mapOf("at" to System.currentTimeMillis(), "name" to me()?.name.orEmpty(), "value" to value)), null,
    )

    /** "All in stock": every line that isn't ticked gets the asked quantity. */
    fun allIn(t: TeamTask) = TeamRepo.plotUpdate(t, t.mat!!.live.filter { qty(t, it) == null }.associate {
        "ticks.L${it.k}" to mapOf("at" to System.currentTimeMillis(), "name" to me()?.name.orEmpty(), "value" to it.qty.toString())
    }, null)

    fun orderSent(t: TeamTask, on: Boolean) {
        val m = t.mat!!
        val f = mutableMapOf<String, Any>("ticks.sent" to if (!on) FieldValue.delete() else mapOf("at" to System.currentTimeMillis(), "name" to me()?.name.orEmpty(), "value" to ""))
        if (m.step == "check") f["how"] = if (on) "vendor" else ""
        // Ticking and unticking leaves one line at most.
        TeamRepo.plotUpdate(t, f, if (on) "📦 Order sent" + (if (m.vendorName.isBlank()) "" else " to ${m.vendorName}") else null) { it.startsWith("📦 Order sent") || it == "Order not sent yet" }
    }

    fun set(t: TeamTask, field: String, value: String) = TeamRepo.plotUpdate(t, mapOf(field to value), null)

    fun contact(t: TeamTask, name: String, number: String, whatsApp: Boolean, vendor: Boolean) = TeamRepo.plotUpdate(
        t, if (vendor) mapOf("vendor" to mapOf("n" to name, "wa" to number)) else emptyMap(), (if (whatsApp) "💬 ${me()?.first} opened WhatsApp for " else "📞 ${me()?.first} called ") + name,
    )

    /** Purchasers the website names for "Buy": one goes straight, several = he picks. */
    fun buyers(all: List<TeamMember> = TeamRepo.members.value.filter { it.active }): List<TeamMember> {
        val who = (flow.value["who"] as? Map<*, *>)?.get("buy") ?: "Purchaser"
        val list = (who as? List<*>)?.map(::str) ?: listOf(str(who))
        return all.filter { it.uid in list }.ifEmpty { all.filter { it.designation in list } }.ifEmpty { all.filter { m -> m.also.any { it in list } } }
    }

    /** The store manager takes Urgent off; the steps that follow copy it from this card. */
    fun notUrgent(t: TeamTask) = TeamRepo.plotUpdate(t, mapOf("urgent" to false), "Marked not urgent")

    fun toPurchaser(t: TeamTask, buyer: TeamMember?) =
        TeamRepo.plotUpdate(t, mapOf("how" to "buyer", "buyer" to buyer?.uid.orEmpty(), "ticks.sent" to FieldValue.delete()), "➜ To purchaser" + (buyer?.let { " ${it.first}" } ?: ""))

    /** A vendor typed on the phone joins the website's list marked New (L30). */
    fun newVendor(t: TeamTask, name: String, number: String) {
        TeamRepo.teamRef()?.collection("vendors")?.document()?.set(mapOf(
            "n" to name, "wa" to number, "city" to t.mat!!.city.ifBlank { "local" }, "sells" to listOf(t.mat.sec), "isNew" to true, "by" to me()?.uid.orEmpty(), "at" to System.currentTimeMillis(),
        ))?.addOnFailureListener { CrashLog.record(TeamRepo.ctx(), it, "New vendor") }
    }

    fun startWaiting(c: Context, t: TeamTask, reason: String, until: Long, timed: Boolean) {
        val m = t.mat!!
        val what = waitsFor(t) ?: "goods"
        val rest = what == "the rest" && m.live.any { (qty(t, it) ?: 0) > 0 }
        val f = mutableMapOf<String, Any>("waitAt" to System.currentTimeMillis(), "waitReason" to reason, "waitUntil" to until, "waitTimed" to timed)
        if (rest) {
            // What came is ready for the contractor now; the card stays open for the rest (L12).
            val came = m.live.mapNotNull { l -> (qty(t, l) ?: 0).takeIf { it > 0 }?.let { l to it } }
            f["batches"] = FieldValue.arrayUnion(mapOf("at" to System.currentTimeMillis(), "grn" to t.ticks["grn"]?.value.orEmpty(), "q" to came.map { (l, n) -> mapOf("k" to l.k, "qty" to n) }))
            f["lines"] = m.lines.map { l -> l.raw + ("qty" to (l.qty - (qty(t, l) ?: 0)).coerceAtLeast(0)) }
            f["ticks"] = emptyMap<String, Any>()
        }
        TeamRepo.plotUpdate(t, f, (if (rest) "📦 Came: " + m.live.filter { (qty(t, it) ?: 0) > 0 }.joinToString(", ") { "${it.label} ${pcs(qty(t, it) ?: 0, it.unit)}" } + (t.ticks["grn"]?.value?.takeIf { it.isNotBlank() }?.let { " · GRN $it" } ?: "") + "\n" else "") +
            "⏸ Waiting for $what · $reason" + if (until > 0L) " · comes ${PlotUi.comes(until, timed)}" else "")
        TaskAlarms.scheduleComes(c, t.copy(waitAt = 1L, waitReason = reason, waitUntil = until, waitTimed = timed))
    }

    /** A line changed or cancelled (0) by the office: the cloud changes it on the other open cards and tells the contractor. */
    fun change(t: TeamTask, l: MatLine, to: Int, reason: String) {
        val f = mutableMapOf<String, Any>(
            "lines" to t.mat!!.lines.map { if (it.k == l.k) it.raw + ("qty" to to) else it.raw },
            "chg" to mapOf("at" to System.currentTimeMillis(), "k" to l.k, "from" to l.qty, "to" to to, "reason" to reason),
        )
        // A tick for more than is asked now is no longer right.
        listOf("L", "B").forEach { key -> if ((t.ticks[key + l.k]?.value?.toIntOrNull() ?: 0) > to || (to == 0 && key + l.k in t.ticks)) f["ticks.$key${l.k}"] = FieldValue.delete() }
        TeamRepo.plotUpdate(t, f, "✎ ${me()?.first} ${if (to == 0) "cancelled ${l.label}" else "changed ${l.label}: ${num(l.qty)} → ${num(to)}"} · “$reason”")
    }

    fun closeRest(t: TeamTask, reason: String) = TeamRepo.plotUpdate(t, mapOf("restClosed" to reason), "✕ The rest is not coming · “$reason”")
    fun notCorrect(t: TeamTask, reason: String) = TeamRepo.plotUpdate(t, mapOf("status" to Team.RETURNED, "reason" to reason), "✗ Not correct · “$reason”")
}
