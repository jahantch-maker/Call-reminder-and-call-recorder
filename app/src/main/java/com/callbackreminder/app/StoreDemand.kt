package com.callbackreminder.app

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/*
 * Store demands (construction material): a contractor fills a cart like an online shop and sends it for one location.
 * The list of items comes from the website (Settings › Store items):
 *   teams/{t}/config/store: houses [names], depts [{ id, n, ur, c (#colour), pic, secs [{ id, n, ur, pic, items [{ id, n, ur, u (unit), s [sizes], site, pic }] }] }]
 *   teams/{t}/storePics/{id}: b (a picture added on the website). Any other picture name is a file of web/storeitems, built into the app.
 * Until the website saves its own list, both use web/storeitems/default.json.
 * A sent demand: teams/{t}/demands/{no}, with parts 1000.1, 1000.2… (one for each section and way it comes) and photos/{n}.
 */
object StoreDemand {
    data class Item(val id: String, val name: String, val ur: String, val unit: String, val sizes: List<String>, val site: Boolean, val pic: String)
    data class Section(val id: String, val name: String, val ur: String, val pic: String, val items: List<Item>)
    data class Dept(val id: String, val name: String, val ur: String, val colour: String, val pic: String, val sections: List<Section>)
    data class Catalogue(val houses: List<String>, val depts: List<Dept>)
    /** One item in one size, as Search shows it. */
    data class Hit(val section: Section, val item: Item, val size: String)

    /** A cart or demand line keeps its own copy of the item, so later changes on the website never alter it. [photo] is a file name in the cart. */
    data class Line(
        val id: String, val size: String, val name: String, val ur: String, val unit: String, val section: String, val site: Boolean,
        val pic: String, val qty: Int, val photo: String = "",
    ) {
        val key get() = "$id|$size"
    }

    /** [held]: lines he can't change any more (in stock, ordered or with the purchaser). [news]: the newest thing the store said about it. */
    data class Part(val no: String, val section: String, val site: Boolean, val status: String, val lines: List<Line>, val held: Set<Int> = emptySet(), val news: String = "")
    data class Demand(val no: Long, val house: String, val needBy: Long, val parts: List<Part>, val id: String = "$no", val test: Boolean = false, val refill: Boolean = false)

    const val MAX_QTY = 99_999
    const val OTHER = "Other items"
    const val REFILL = "Store (refill)"

    /** The four steps he sees; the third says what really happens now (functions/material.js partStatus). */
    fun steps(p: Part, refill: Boolean): Pair<List<String>, Int> = when {
        refill -> listOf("Sent", if (p.status == "buyer") "With purchaser" else "Ordering", "Ordered", "In store") to when (p.status) { "sent" -> 0; "checking", "buyer" -> 1; "ordered" -> 2; else -> 3 }
        p.site -> listOf("Sent", if (p.status == "buyer") "With purchaser" else "Checking", "Ordered", "Received") to when (p.status) { "sent" -> 0; "checking", "buyer" -> 1; "ordered" -> 2; else -> 3 }
        else -> listOf("Sent", when (p.status) { "buyer" -> "With purchaser"; "ordered" -> "Ordered"; else -> "Checking" }, "Come and collect", "Collected") to
            when (p.status) { "sent" -> 0; "checking", "buyer", "ordered" -> 1; "ready" -> 2; else -> 3 }
    }

    fun canOpen(me: TeamMember?): Boolean = me != null && (me.contractor || (me.active && me.can("storeDemand", false)))
    /** The store manager orders for the store itself (L15); the owner can too. */
    fun canRefill(me: TeamMember?): Boolean = me != null && me.active && (me.role == Team.OWNER || me.does("Store manager"))

    /** A contractor sees only his own locations (set on the website); everyone else sees all. */
    val myLocs = MutableStateFlow<List<String>?>(null)

    // ---------------------------------------------------------------- the list of items
    private fun str(v: Any?) = v?.toString().orEmpty()
    private fun maps(v: Any?) = (v as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }
    private fun strs(v: Any?) = (v as? List<*>).orEmpty().map { str(it).trim() }.filter { it.isNotEmpty() }

    fun catalogueOf(m: Map<*, *>) = Catalogue(
        strs(m["houses"]),
        maps(m["depts"]).map { d ->
            Dept(str(d["id"]), str(d["n"]), str(d["ur"]), str(d["c"]), str(d["pic"]), maps(d["secs"]).map { s ->
                Section(str(s["id"]), str(s["n"]), str(s["ur"]), str(s["pic"]), maps(s["items"]).map { i ->
                    Item(str(i["id"]), str(i["n"]), str(i["ur"]), str(i["u"]), strs(i["s"]), i["site"] == true, str(i["pic"]))
                })
            }.filter { it.items.isNotEmpty() })
        }.filter { it.sections.isNotEmpty() },
    )

    private fun plain(v: Any?): Any? = when (v) {
        is JSONObject -> v.keys().asSequence().associateWith { plain(v.get(it)) }
        is JSONArray -> (0 until v.length()).map { plain(v.get(it)) }
        else -> v
    }

    private fun default(c: Context) = catalogueOf(plain(JSONObject(c.assets.open("default.json").bufferedReader().use { it.readText() })) as Map<*, *>)

    private val _catalogue = MutableStateFlow<Catalogue?>(null)
    val catalogue: StateFlow<Catalogue?> = _catalogue.asStateFlow()

    /** Live while a store screen is open; without internet it is the list this phone read last. */
    fun listenCatalogue(c: Context): ListenerRegistration? {
        if (_catalogue.value == null) _catalogue.value = default(c)
        return TeamRepo.teamRef()?.collection("config")?.document("store")?.healingListener { s, _ ->
            if (s != null && s.exists()) _catalogue.value = catalogueOf(s.data.orEmpty())
        }
    }

    fun listenLocs(): ListenerRegistration? {
        val me = TeamRepo.me.value?.takeIf { it.contractor } ?: run { myLocs.value = null; return null }
        return TeamRepo.teamRef()?.collection("contractors")?.whereEqualTo("uid", me.uid)?.healingListener { s, _ ->
            if (s != null) myLocs.value = s.documents.flatMap { strs(it.get("locs")) }.distinct()
        }
    }

    /** "PPRC elbow" inside the PPRC section is just "Elbow". */
    fun shortName(section: String, name: String): String =
        if (section.isNotBlank() && name.startsWith("$section ", ignoreCase = true)) name.substring(section.length + 1).trim().replaceFirstChar { it.uppercase() } else name

    /** The same words however they are typed or spoken: "25MM elbows", "۲۵ ایم ایم ایلبو", "25 mm elbow". */
    fun words(s: String): List<String> = s.lowercase()
        .map { if (it in '۰'..'۹') '0' + (it - '۰') else if (it == 'ي') 'ی' else if (it == 'ك') 'ک' else it }.joinToString("")
        .replace("ایم ایم", "mm").replace("ملی میٹر", "mm").replace("انچ", "inch").replace("\"", " inch ").replace("inches", "inch")
        .replace(Regex("(\\d)(\\p{L})"), "$1 $2").split(Regex("[^\\p{L}\\p{N}\\p{M}/]+")).filter { it.isNotEmpty() }

    fun search(cat: Catalogue, q: String): List<Hit> {
        val want = words(q).map { if (it.length > 3) it.removeSuffix("s") else it }
        if (want.isEmpty()) return emptyList()
        return cat.depts.asSequence().flatMap { d -> d.sections.asSequence().flatMap { s -> s.items.asSequence().map { Triple(d, s, it) } } }.flatMap { (d, s, i) ->
            val base = words("${i.name} ${i.ur} ${s.name} ${s.ur} ${d.name} ${d.ur}")
            i.sizes.ifEmpty { listOf("") }.asSequence().mapNotNull { z ->
                val have = base + words(z)
                // A number must be the whole number: "2" is not 25.
                Hit(s, i, z).takeIf { want.all { w -> have.any { h -> if (w[0].isDigit()) h == w else h.startsWith(w) } } }
            }
        }.take(60).toList()
    }

    /** The items he orders most (from his own demands), then the first item of each section, for the front page. */
    fun often(cat: Catalogue, mine: List<Demand>): List<Pair<Section, Item>> {
        val all = cat.depts.flatMap { d -> d.sections.flatMap { s -> s.items.map { s to it } } }
        val times = mine.flatMap { d -> d.parts.flatMap { it.lines } }.groupingBy { it.id }.eachCount()
        val top = all.filter { it.second.id in times }.sortedByDescending { times[it.second.id] }
        return (top + cat.depts.flatMap { d -> d.sections.map { it to it.items.first() } }).distinctBy { it.second.id }.take(8)
    }

    // ---------------------------------------------------------------- pictures
    private val pics = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun picNow(key: String): ImageBitmap? = if (key.isEmpty()) null else pics.get(key)

    suspend fun pic(c: Context, key: String): ImageBitmap? = picNow(key) ?: if (key.isEmpty()) null else withContext(Dispatchers.IO) {
        runCatching {
            val bytes = when {
                key.startsWith("f_") -> file(c, key).readBytes()
                key.startsWith("c_") -> {
                    val ref = TeamRepo.teamRef()!!.collection("storePics").document(key)
                    val d = runCatching { ref.get(Source.CACHE).await() }.getOrNull()?.takeIf { it.exists() } ?: ref.get().await()
                    d.getBlob("b")!!.toBytes()
                }
                // An item he added by photo: "d_1000_0" = photo 0 of demand 1000.
                key.startsWith("d_") -> key.drop(2).let { photo(it.substringBeforeLast('_'), it.substringAfterLast('_').toInt())!! }
                else -> c.assets.open("$key.webp").use { it.readBytes() }
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap().also { pics.put(key, it) }
        }.getOrNull()
    }

    /** One photo (or the voice note) kept with a demand. */
    suspend fun photo(demand: String, i: Int): ByteArray? = runCatching {
        val ref = TeamRepo.teamRef()!!.collection("demands").document(demand).collection("photos").document("$i")
        val d = runCatching { ref.get(Source.CACHE).await() }.getOrNull()?.takeIf { it.exists() } ?: ref.get().await()
        d.getBlob("b")?.toBytes()
    }.getOrNull()

    // ---------------------------------------------------------------- the cart (kept when the app closes)
    data class Cart(val lines: List<Line> = emptyList(), val house: String = "", val note: String = "", val notePhotos: List<String> = emptyList(), val voice: String = "", val voiceMs: Long = 0L)

    private val _cart = MutableStateFlow(Cart())
    val cart: StateFlow<Cart> = _cart.asStateFlow()
    private var loaded = false

    private fun prefs(c: Context) = c.getSharedPreferences("store_cart", Context.MODE_PRIVATE)
    private fun file(c: Context, name: String) = File(File(c.filesDir, "demand").apply { mkdirs() }, name)

    fun loadCart(c: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val o = plain(JSONObject(prefs(c).getString("cart", null) ?: return)) as Map<*, *>
            _cart.value = Cart(maps(o["lines"]).map(::lineOf), str(o["house"]), str(o["note"]), strs(o["photos"]), str(o["voice"]), (o["voiceMs"] as? Number)?.toLong() ?: 0L)
        }
    }

    private fun lineOf(m: Map<*, *>) = Line(
        str(m["id"]), str(m["size"]), str(m["name"]), str(m["ur"]), str(m["unit"]), str(m["sec"]), m["site"] == true, str(m["pic"]),
        (m["qty"] as? Number)?.toInt() ?: 0, str(m["photo"]),
    )

    private fun saved(l: Line): Map<String, Any> = mapOf(
        "id" to l.id, "size" to l.size, "name" to l.name, "ur" to l.ur, "unit" to l.unit, "sec" to l.section, "site" to l.site, "pic" to l.pic, "qty" to l.qty,
    )

    fun edit(c: Context, change: (Cart) -> Cart) {
        val new = change(_cart.value)
        _cart.value = new
        prefs(c).edit().putString("cart", JSONObject()
            .put("lines", JSONArray(new.lines.map { JSONObject(saved(it) + ("photo" to it.photo)) }))
            .put("house", new.house).put("note", new.note).put("photos", JSONArray(new.notePhotos)).put("voice", new.voice).put("voiceMs", new.voiceMs).toString()).apply()
    }

    fun line(section: Section, item: Item, size: String) = Line(item.id, size, item.name, item.ur, item.unit, section.name, item.site, item.pic, 0)

    /** The same item and size is one line; 0 takes it out of the cart. */
    fun withQty(lines: List<Line>, l: Line, qty: Int): List<Line> {
        val n = qty.coerceIn(0, MAX_QTY)
        return when {
            n == 0 -> lines.filter { it.key != l.key }
            lines.any { it.key == l.key } -> lines.map { if (it.key == l.key) it.copy(qty = n) else it }
            else -> lines + l.copy(qty = n)
        }
    }

    fun setQty(c: Context, l: Line, qty: Int) {
        edit(c) { it.copy(lines = withQty(it.lines, l, qty)) }
        if (qty <= 0 && l.photo.isNotEmpty()) file(c, l.photo).delete()
    }

    fun keepPhoto(c: Context, bytes: ByteArray): String = "f_${UUID.randomUUID()}.jpg".also { file(c, it).writeBytes(bytes) }
    fun dropPhoto(c: Context, name: String) { edit(c) { it.copy(notePhotos = it.notePhotos - name) }; file(c, name).delete() }

    fun setVoice(c: Context, bytes: ByteArray?, ms: Long = 0L) {
        _cart.value.voice.takeIf { it.isNotEmpty() }?.let { file(c, it).delete() }
        val name = bytes?.let { b -> "f_${UUID.randomUUID()}.voice".also { file(c, it).writeBytes(b) } }.orEmpty()
        edit(c) { it.copy(voice = name, voiceMs = ms) }
    }
    fun voice(c: Context): ByteArray? = _cart.value.voice.takeIf { it.isNotEmpty() }?.let { runCatching { file(c, it).readBytes() }.getOrNull() }

    fun addOther(c: Context, name: String, qty: Int, photo: String) =
        setQty(c, Line("other-${UUID.randomUUID()}", "", name.trim().ifEmpty { "Item in the photo" }, "", "pieces", OTHER, false, photo, 0, photo), qty)

    // ---------------------------------------------------------------- sending and his own demands
    /** 1000.1, 1000.2…: one part for each section, apart when some of it goes to the site and some comes from the store. */
    fun partsOf(lines: List<Line>): List<List<Line>> = lines.groupBy { it.section to it.site }.values.toList()

    /** Saves the cart as one demand and empties it. Needs internet, because the number is the next one of the whole office. */
    suspend fun send(c: Context, needBy: Long, test: Boolean = false, urgent: Boolean = false): String {
        val team = TeamRepo.teamRef() ?: error("Sign in to the team first.")
        val me = TeamRepo.me.value ?: error("Sign in to the team first.")
        val cart = _cart.value
        val photos = mutableListOf<ByteArray>()
        fun add(name: String): Int? = name.takeIf { it.isNotEmpty() }?.let { runCatching { file(c, it).readBytes() }.getOrNull() }?.let { photos += it; photos.size - 1 }
        val refill = cart.house == REFILL
        val (body, voice) = withContext(Dispatchers.IO) {
            // One list for all photos; the voice note is the last of them.
            val parts = partsOf(if (refill) cart.lines.map { it.copy(site = false) } else cart.lines).map { ls ->
                mapOf("sec" to ls[0].section, "site" to ls[0].site, "status" to "sent", "lines" to ls.map { l ->
                    val p = add(l.photo)
                    (if (l.photo.isEmpty()) saved(l) else saved(l) + ("pic" to "")) + (if (p == null) emptyMap<String, Any>() else mapOf<String, Any>("photo" to p))
                })
            }
            (parts to cart.notePhotos.mapNotNull { add(it) }) to add(cart.voice)
        }
        val (parts, note) = body
        val counter = team.collection("demandNo").document(if (test) "t" else "n")
        val no = FirebaseFirestore.getInstance().runTransaction { t ->
            val n = (t.get(counter).getLong("n") ?: if (test) 0L else 999L) + 1
            val id = if (test) "T$n" else "$n"
            val ref = team.collection("demands").document(id)
            t.set(counter, mapOf("n" to n))
            t.set(ref, mapOf(
                "no" to n, "test" to test, "urgent" to urgent, "refill" to refill, "con" to me.uid, "house" to (if (refill) "" else cart.house), "by" to me.uid, "byName" to me.name, "at" to System.currentTimeMillis(),
                "needBy" to needBy, "note" to cart.note.trim(), "notePhotos" to note, "parts" to parts,
            ) + (if (voice == null) emptyMap() else mapOf("voice" to mapOf("i" to voice, "ms" to cart.voiceMs))))
            photos.forEachIndexed { i, b -> t.set(ref.collection("photos").document(i.toString()), mapOf("b" to Blob.fromBytes(b))) }
            id
        }.await()
        edit(c) { Cart(house = it.house) }
        (cart.lines.map { it.photo } + cart.notePhotos + cart.voice).filter { it.isNotEmpty() }.forEach { file(c, it).delete() }
        return no
    }

    val mine = MutableStateFlow<List<Demand>>(emptyList())

    private var sentByMe = emptyList<Demand>()
    private var forMe = emptyList<Demand>()

    /** The demands he sent and the ones the office sent for his location (L15). */
    fun listenMine(): ListenerRegistration? {
        val me = TeamRepo.me.value?.uid ?: return null
        val col = TeamRepo.teamRef()?.collection("demands") ?: return null
        fun show() { mine.value = (sentByMe + forMe).distinctBy { it.id }.sortedWith(compareByDescending<Demand> { it.test }.thenByDescending { it.no }) }
        val a = col.whereEqualTo("by", me).healingListener { s, _ -> if (s != null) { sentByMe = s.documents.map(::demandOf); show() } }
        val b = col.whereEqualTo("con", me).healingListener { s, _ -> if (s != null) { forMe = s.documents.map(::demandOf); show() } }
        return ListenerRegistration { a.remove(); b.remove() }
    }

    fun demandOf(d: DocumentSnapshot): Demand {
        val no = d.getLong("no") ?: 0L
        val test = d.getBoolean("test") == true
        val news = maps(d.get("news"))
        return Demand(no, d.getString("house").orEmpty(), d.getLong("needBy") ?: 0L, maps(d.get("parts")).mapIndexed { i, p ->
            Part("${d.id}.${i + 1}", str(p["sec"]), p["site"] == true, str(p["status"]), maps(p["lines"]).map(::lineOf),
                (p["held"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.toSet() ?: maps(p["lines"]).indices.toSet(),
                news.lastOrNull { (it["pi"] as? Number)?.toInt() == i }?.let { str(it["text"]).removePrefix("${str(p["sec"])}: ") }.orEmpty())
        }, d.id, test, d.getBoolean("refill") == true)
    }

    /** He changes or cancels (0) a line himself while the store hasn't marked it yet (L16); the cloud does it and says so. */
    fun change(d: Demand, part: Int, line: Int, to: Int, reason: String) {
        TeamRepo.teamRef()?.collection("demands")?.document(d.id)
            ?.update("chg", mapOf("at" to System.currentTimeMillis(), "pi" to part, "k" to line, "to" to to, "reason" to reason))
            ?.addOnFailureListener { CrashLog.record(TeamRepo.ctx(), it, "Demand change") }
    }

    /** A test demand goes with all its cards (the cloud removes them). */
    fun deleteTest(d: Demand) {
        if (d.test) TeamRepo.teamRef()?.collection("demands")?.document(d.id)?.delete()?.addOnFailureListener { CrashLog.record(TeamRepo.ctx(), it, "Test demand") }
    }

    // ---------------------------------------------------------------- news for the contractor ("ready, come and collect")
    fun listenNews(c: Context, team: DocumentReference, me: String): ListenerRegistration =
        team.collection("demands").whereEqualTo("con", me).healingListener { s, _ -> if (s != null && !s.metadata.isFromCache) tellNews(c, s.documents) }

    /** One notification for each new line, once (the listener and the 15-minute check share the mark). */
    @Synchronized
    fun tellNews(c: Context, docs: List<DocumentSnapshot>) {
        val p = prefs(c)
        val seen = p.getLong("news", 0L)
        val now = System.currentTimeMillis()
        val new = docs.filter { it.getBoolean("test") != true }.flatMap { d -> maps(d.get("news")).map { Triple(d, (it["at"] as? Number)?.toLong() ?: 0L, str(it["text"])) } }
            // A phone that just signed in hears only what is new from now on.
            .filter { it.second > if (seen == 0L) now - 60_000L else seen }.sortedBy { it.second }
        if (new.isEmpty()) { if (seen == 0L) p.edit().putLong("news", now).apply(); return }
        p.edit().putLong("news", new.last().second).apply()
        new.forEach { (d, at, text) ->
            TeamSync.notify(c, "demand:${d.id}:$at", "${d.getString("house").orEmpty()} · Demand ${d.id}", text, mine = null, open = TeamSync.Open.CARD, web = WebRules.N_NEW_TASK, style = WebRules.NORMAL, timed = true)
        }
    }
}
