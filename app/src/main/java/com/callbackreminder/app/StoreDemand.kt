package com.callbackreminder.app

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.firebase.firestore.Blob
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
 * Store demands (construction material): a contractor fills a cart like an online shop and sends it for one house.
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

    data class Part(val no: String, val section: String, val site: Boolean, val status: String, val lines: List<Line>)
    data class Demand(val no: Long, val house: String, val needBy: Long, val parts: List<Part>)

    const val MAX_QTY = 99_999
    const val OTHER = "Other items"
    val SITE_STEPS = listOf("sent" to "Sent", "ordered" to "Ordered", "atsite" to "At your site", "received" to "Received")
    val STORE_STEPS = listOf("sent" to "Sent", "checking" to "Checking", "ready" to "Come and collect", "collected" to "Collected")

    fun canOpen(me: TeamMember?): Boolean = me != null && me.active && me.can("storeDemand", false)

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
                else -> c.assets.open("$key.webp").use { it.readBytes() }
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap().also { pics.put(key, it) }
        }.getOrNull()
    }

    // ---------------------------------------------------------------- the cart (kept when the app closes)
    data class Cart(val lines: List<Line> = emptyList(), val house: String = "", val note: String = "", val notePhotos: List<String> = emptyList())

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
            _cart.value = Cart(maps(o["lines"]).map(::lineOf), str(o["house"]), str(o["note"]), strs(o["photos"]))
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
            .put("house", new.house).put("note", new.note).put("photos", JSONArray(new.notePhotos)).toString()).apply()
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

    fun addOther(c: Context, name: String, qty: Int, photo: String) =
        setQty(c, Line("other-${UUID.randomUUID()}", "", name.trim().ifEmpty { "Item in the photo" }, "", "pieces", OTHER, false, photo, 0, photo), qty)

    // ---------------------------------------------------------------- sending and his own demands
    /** 1000.1, 1000.2…: one part for each section, apart when some of it goes to the site and some comes from the store. */
    fun partsOf(lines: List<Line>): List<List<Line>> = lines.groupBy { it.section to it.site }.values.toList()

    /** Saves the cart as one demand and empties it. Needs internet, because the number is the next one of the whole office. */
    suspend fun send(c: Context, needBy: Long): Long {
        val team = TeamRepo.teamRef() ?: error("Sign in to the team first.")
        val me = TeamRepo.me.value ?: error("Sign in to the team first.")
        val cart = _cart.value
        val photos = mutableListOf<ByteArray>()
        fun add(name: String): Int? = name.takeIf { it.isNotEmpty() }?.let { runCatching { file(c, it).readBytes() }.getOrNull() }?.let { photos += it; photos.size - 1 }
        val (parts, note) = withContext(Dispatchers.IO) {
            partsOf(cart.lines).map { ls ->
                mapOf("sec" to ls[0].section, "site" to ls[0].site, "status" to "sent", "lines" to ls.map { l ->
                    val p = add(l.photo)
                    (if (l.photo.isEmpty()) saved(l) else saved(l) + ("pic" to "")) + (if (p == null) emptyMap<String, Any>() else mapOf<String, Any>("photo" to p))
                })
            } to cart.notePhotos.mapNotNull { add(it) }
        }
        val counter = team.collection("demandNo").document("n")
        val no = FirebaseFirestore.getInstance().runTransaction { t ->
            val n = (t.get(counter).getLong("n") ?: 999L) + 1
            val ref = team.collection("demands").document(n.toString())
            t.set(counter, mapOf("n" to n))
            t.set(ref, mapOf(
                "no" to n, "house" to cart.house, "by" to me.uid, "byName" to me.name, "at" to System.currentTimeMillis(),
                "needBy" to needBy, "note" to cart.note.trim(), "notePhotos" to note, "parts" to parts,
            ))
            photos.forEachIndexed { i, b -> t.set(ref.collection("photos").document(i.toString()), mapOf("b" to Blob.fromBytes(b))) }
            n
        }.await()
        edit(c) { Cart(house = it.house) }
        (cart.lines.map { it.photo } + cart.notePhotos).filter { it.isNotEmpty() }.forEach { file(c, it).delete() }
        return no
    }

    val mine = MutableStateFlow<List<Demand>>(emptyList())

    fun listenMine(): ListenerRegistration? {
        val me = TeamRepo.me.value?.uid ?: return null
        return TeamRepo.teamRef()?.collection("demands")?.whereEqualTo("by", me)?.healingListener { s, _ ->
            s ?: return@healingListener
            mine.value = s.documents.map { d ->
                val no = d.getLong("no") ?: 0L
                Demand(no, d.getString("house").orEmpty(), d.getLong("needBy") ?: 0L, maps(d.get("parts")).mapIndexed { i, p ->
                    Part("$no.${i + 1}", str(p["sec"]), p["site"] == true, str(p["status"]), maps(p["lines"]).map(::lineOf))
                })
            }.sortedByDescending { it.no }
        }
    }
}
