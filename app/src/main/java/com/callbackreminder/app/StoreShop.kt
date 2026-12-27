package com.callbackreminder.app

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callbackreminder.app.StoreDemand.Dept
import com.callbackreminder.app.StoreDemand.Item
import com.callbackreminder.app.StoreDemand.Line
import com.callbackreminder.app.StoreDemand.Section
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// The contractor's store screens (27 Dec, design option 2): shop, inside a department, sizes, search, cart, My demands.

private val Nastaliq = FontFamily(Font(R.font.noto_nastaliq_urdu))
private val InCart = Color(0xFF0DA086)
private val Card16 = RoundedCornerShape(16.dp)

@Composable
private fun T(
    text: String, size: TextUnit, weight: FontWeight = FontWeight.Normal, color: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier, maxLines: Int = 1, align: TextAlign? = null,
) = Text(text, fontSize = size, lineHeight = size * 1.2f, fontWeight = weight, color = color, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align)

@Composable
private fun Ur(text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    if (text.isNotBlank()) Text(text, fontFamily = Nastaliq, fontSize = size, lineHeight = size * 2f, color = color, modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The picture of an item, a section or a department (nothing while it loads or when there is none). */
@Composable
private fun Pic(key: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val b by produceState(StoreDemand.picNow(key), key) { value = StoreDemand.pic(ctx, key) }
    b?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier) } ?: Box(modifier)
}

@Composable
private fun PicBox(key: String, w: Dp, h: Dp) = Box(Modifier.size(w, h).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
    Pic(key, Modifier.fillMaxSize())
}

/** A small phone or a big display size: less room, so the unit goes under the number. */
@Composable
private fun narrow(): Boolean = LocalContext.current.resources.displayMetrics.widthPixels / LocalDensity.current.density < 380f

private fun num(n: Int) = "%,d".format(Locale.US, n)
private fun kinds(n: Int, one: String) = if (n == 1) "1 $one" else "$n ${one}s"

/** "Add", then − 12 pieces +. Tap the number to type it (4,000 bricks). */
@Composable
private fun QtyControl(l: Line, qty: Int, wide: Boolean = false) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var typing by remember { mutableStateOf(false) }
    val small = narrow()
    val width = if (wide && !small) 170.dp else if (small) 128.dp else 150.dp
    if (qty == 0) {
        Row(
            Modifier.width(if (wide) width else 84.dp).height(40.dp).clip(RoundedCornerShape(12.dp)).background(cs.primaryContainer)
                .clickable { StoreDemand.setQty(ctx, l, 1) }.semantics { contentDescription = "Add ${l.name} ${l.size}" },
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            T("Add", 14.sp, FontWeight.Bold, cs.onPrimaryContainer)
        }
    } else {
        Row(Modifier.width(width).height(40.dp).clip(RoundedCornerShape(12.dp)).background(cs.surfaceVariant).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
            Step(Icons.Rounded.Remove, "One less") { StoreDemand.setQty(ctx, l, qty - 1) }
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "Type the number") { typing = true },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                if (small || l.unit.length > 6 || qty > 999) {
                    T(num(qty), 14.sp, FontWeight.ExtraBold)
                    T(l.unit, 9.sp, FontWeight.SemiBold, cs.onSurfaceVariant)
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                    T(num(qty), 15.sp, FontWeight.ExtraBold)
                    Spacer(Modifier.width(3.dp))
                    T(l.unit, 11.sp, FontWeight.SemiBold, cs.onSurfaceVariant)
                }
            }
            Step(Icons.Rounded.Add, "One more") { StoreDemand.setQty(ctx, l, qty + 1) }
        }
    }
    if (typing) QtyDialog(l, qty) { typing = false }
}

@Composable
private fun Step(icon: androidx.compose.ui.graphics.vector.ImageVector, what: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(cs.primary).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = what, tint = cs.onPrimary, modifier = Modifier.size(20.dp))
    }
}

private fun digits(s: String) = s.filter { it in '0'..'9' }.take(5)

@Composable
private fun QtyDialog(l: Line, qty: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var v by remember { mutableStateOf(TextFieldValue("$qty", TextRange(0, "$qty".length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(listOf(l.name, l.size).filter { it.isNotBlank() }.joinToString(" · ")) },
        text = {
            OutlinedTextField(
                v, { v = it.copy(text = digits(it.text)) }, singleLine = true, suffix = { Text(l.unit) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(enabled = v.text.isNotEmpty(), onClick = { StoreDemand.setQty(ctx, l, v.text.toInt()); onDone() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

/** The location on top of every shop screen. Tap to pick another. */
@Composable
private fun RowScope.HouseBar(house: String, end: @Composable () -> Unit, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(cs.primaryContainer).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Place, contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            T("Demand for", 10.sp, FontWeight.SemiBold, cs.onSurfaceVariant)
            T(house.ifEmpty { "Pick a location" }, 15.sp, FontWeight.ExtraBold, cs.onPrimaryContainer)
        }
        end()
    }
}

@Composable
private fun HousePicker(all: List<String>, now: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val me by TeamRepo.me.collectAsState()
    val locs by StoreDemand.myLocs.collectAsState()
    val houses = (locs?.let { l -> all.filter { it in l } } ?: all) + listOfNotNull(StoreDemand.REFILL.takeIf { StoreDemand.canRefill(me) })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Demand for which location?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (houses.isEmpty()) Text(if (me?.contractor == true) "No location is set for you yet. Please call the office." else "No locations yet. The office adds them on the website, in Settings › Material.")
                houses.forEach { h ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).selectable(h == now) { StoreDemand.edit(ctx) { it.copy(house = h) }; onDismiss() }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(h, fontWeight = if (h == now) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                        if (h == now) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreShopScreen(onBack: () -> Unit, onMyDemands: () -> Unit, onSent: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    DisposableEffect(Unit) {
        StoreDemand.loadCart(ctx)
        val regs = listOfNotNull(StoreDemand.listenCatalogue(ctx), StoreDemand.listenMine(), StoreDemand.listenLocs())
        onDispose { regs.forEach { it.remove() } }
    }
    val cat = StoreDemand.catalogue.collectAsState().value ?: return
    val cart by StoreDemand.cart.collectAsState()
    val mine by StoreDemand.mine.collectAsState()
    var deptId by rememberSaveable { mutableStateOf("") }
    var secId by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var inCart by rememberSaveable { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<Pair<Section, Item>?>(null) }
    var picking by remember { mutableStateOf(false) }
    var other by remember { mutableStateOf(false) }

    val dept = cat.depts.firstOrNull { it.id == deptId }
    fun up() { if (inCart) inCart = false else if (query.isNotEmpty()) query = "" else if (dept != null) deptId = "" else onBack() }
    BackHandler(enabled = inCart || query.isNotEmpty() || dept != null) { up() }

    if (inCart) CartPage(cart, onBack = { up() }, onAddMore = { inCart = false }, onHouse = { picking = true }, onSent = onSent)
    else Scaffold(
        containerColor = cs.background,
        bottomBar = { if (cart.lines.isNotEmpty()) CartBar(cart.lines) { inCart = true } },
    ) { pad ->
        val bottom = pad.calculateBottomPadding() + 16.dp
        Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
            Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { up() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                HouseBar(cart.house, { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = cs.onPrimaryContainer) }) { picking = true }
                IconButton(onClick = onMyDemands) { Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = "My demands") }
            }
            SearchBox(query) { query = it }
            when {
                query.isNotBlank() -> Results(cat, query, cart.lines, bottom) { other = true }
                dept != null -> InsideDept(dept, dept.sections.firstOrNull { it.id == secId } ?: dept.sections[0], cart.lines, bottom, { secId = it }) { s, i -> sheet = s to i }
                else -> FrontPage(StoreDemand.often(cat, mine), cat.depts, cart.lines, bottom, { deptId = it.id; secId = "" }) { s, i -> sheet = s to i }
            }
        }
    }

    sheet?.let { (s, i) -> SizesSheet(s, i, cart.lines) { sheet = null } }
    if (picking) HousePicker(cat.houses, cart.house) { picking = false }
    if (other) OtherItem(query) { added -> other = false; if (added) query = "" }
}

@Composable
private fun SearchBox(q: String, onChange: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    OutlinedTextField(
        q, onChange, singleLine = true, shape = RoundedCornerShape(27.dp),
        placeholder = { Text("Search or say an item", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            Row(Modifier.padding(end = 4.dp)) {
                if (q.isNotEmpty()) IconButton(onClick = { onChange("") }, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.Close, contentDescription = "Clear") }
                voiceMic(q, small = true, onText = onChange)?.invoke()
            }
        },
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = cs.surface, unfocusedContainerColor = cs.surface, unfocusedBorderColor = cs.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** The floating bar: pictures of the last items, how many, See cart. */
@Composable
private fun CartBar(lines: List<Line>, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, shape = RoundedCornerShape(18.dp), color = cs.primary, shadowElevation = 6.dp,
        modifier = Modifier.safeBottomPadding().padding(horizontal = 12.dp).fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 10.dp, end = 12.dp).height(58.dp), verticalAlignment = Alignment.CenterVertically) {
            lines.map { it.pic }.distinct().takeLast(3).forEachIndexed { i, p ->
                Box(Modifier.offset(x = (-12 * i).dp).size(40.dp).clip(RoundedCornerShape(12.dp)).background(cs.surface).border(2.dp, cs.primary, RoundedCornerShape(12.dp))) { Pic(p, Modifier.fillMaxSize()) }
            }
            T(kinds(lines.size, "item"), 15.sp, FontWeight.ExtraBold, cs.onPrimary, Modifier.weight(1f))
            T("See cart", 15.sp, FontWeight.ExtraBold, cs.onPrimary)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = cs.onPrimary)
        }
    }
}

/** ＋ at the picture's corner, or how many of it are in the cart. */
@Composable
private fun Corner(n: Int, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.widthIn(min = 36.dp).height(36.dp).clip(RoundedCornerShape(12.dp)).background(cs.surface).padding(3.dp)
            .clip(RoundedCornerShape(9.dp)).background(if (n > 0) InCart else cs.primary),
        contentAlignment = Alignment.Center,
    ) {
        if (n > 0) T(num(n), 13.sp, FontWeight.ExtraBold, Color.White, Modifier.padding(horizontal = 6.dp))
        else Icon(Icons.Rounded.Add, contentDescription = "Add", tint = cs.onPrimary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ItemCard(name: String, ur: String, sub: String, pic: String, n: Int, picH: Dp, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = Card16, color = cs.surface, shadowElevation = 1.dp, modifier = modifier) {
        Column(Modifier.padding(7.dp)) {
            Box(Modifier.fillMaxWidth()) {
                Pic(pic, Modifier.padding(bottom = 10.dp).fillMaxWidth().height(picH).clip(RoundedCornerShape(12.dp)).background(cs.surfaceVariant))
                Corner(n, Modifier.align(Alignment.BottomEnd).padding(end = 4.dp))
            }
            T(name, 14.sp, FontWeight.Bold, modifier = Modifier.padding(horizontal = 3.dp), maxLines = 2)
            Ur(ur, 11.sp, Modifier.padding(horizontal = 3.dp))
            T(sub, 11.sp, FontWeight.SemiBold, cs.onSurfaceVariant, Modifier.padding(start = 3.dp, end = 3.dp, bottom = 2.dp))
        }
    }
}

private fun inCart(lines: List<Line>, i: Item) = lines.filter { it.id == i.id }.sumOf { it.qty }
private fun sub(i: Item) = if (i.sizes.isEmpty()) i.unit else kinds(i.sizes.size, "size")

@Composable
private fun FrontPage(often: List<Pair<Section, Item>>, depts: List<Dept>, lines: List<Line>, bottom: Dp, onDept: (Dept) -> Unit, onItem: (Section, Item) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = bottom), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        if (often.isNotEmpty()) {
            item { ChipHeading("YOU ORDER THESE OFTEN", modifier = Modifier.padding(start = 2.dp, top = 2.dp)) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(often, key = { it.second.id }) { (s, i) -> ItemCard(i.name, "", sub(i), i.pic, inCart(lines, i), 64.dp, Modifier.width(112.dp)) { onItem(s, i) } }
                }
            }
        }
        item { ChipHeading("ALL ITEMS", modifier = Modifier.padding(start = 2.dp, top = 7.dp)) }
        items(depts.chunked(2)) { two ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                two.forEach { DeptTile(it, Modifier.weight(1f)) { onDept(it) } }
                if (two.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DeptTile(d: Dept, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val own = runCatching { Color(android.graphics.Color.parseColor(d.colour)) }.getOrDefault(cs.surfaceVariant)
    Box(modifier.height(112.dp).clip(RoundedCornerShape(18.dp)).background(if (LocalDarkTheme.current) own.copy(alpha = 0.2f) else own).clickable(onClick = onClick)) {
        Pic(d.pic, Modifier.align(Alignment.BottomEnd).padding(8.dp).size(74.dp, 56.dp).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 9.dp)) {
            T(d.name, 15.sp, FontWeight.ExtraBold)
            Ur(d.ur, 11.5.sp, Modifier.padding(end = 60.dp))
            Spacer(Modifier.weight(1f))
            T(kinds(d.sections.sumOf { it.items.size }, "item"), 11.sp, FontWeight.SemiBold, cs.onSurfaceVariant)
        }
    }
}

/** Sections stay on the left with their pictures; the items of the picked one on the right. */
@Composable
private fun InsideDept(d: Dept, on: Section, lines: List<Line>, bottom: Dp, onSection: (String) -> Unit, onItem: (Section, Item) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.width(if (narrow()) 74.dp else 88.dp).fillMaxHeight().background(cs.surface), contentPadding = PaddingValues(bottom = bottom)) {
            items(d.sections, key = { it.id }) { s ->
                val sel = s.id == on.id
                Box(Modifier.fillMaxWidth().background(if (sel) cs.background else cs.surface).selectable(sel) { onSection(s.id) }) {
                    if (sel) Box(Modifier.align(Alignment.CenterStart).size(4.dp, 50.dp).background(cs.primary, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
                    Column(Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Pic(s.pic, Modifier.size(50.dp, 46.dp).clip(RoundedCornerShape(14.dp)).background(if (sel) cs.primaryContainer else cs.surfaceVariant))
                        Spacer(Modifier.height(4.dp))
                        T(s.name, 11.5.sp, if (sel) FontWeight.ExtraBold else FontWeight.SemiBold, if (sel) cs.primary else cs.onSurfaceVariant, maxLines = 2, align = TextAlign.Center)
                    }
                }
            }
        }
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.weight(1f), contentPadding = PaddingValues(start = 9.dp, end = 12.dp, top = 2.dp, bottom = bottom),
            horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            items(on.items, key = { it.id }) { i ->
                ItemCard(StoreDemand.shortName(on.name, i.name), StoreDemand.shortName(on.ur, i.ur), sub(i), i.pic, inCart(lines, i), 84.dp, Modifier.fillMaxWidth()) { onItem(on, i) }
            }
        }
    }
}

/** All sizes of one item, each with its own number. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SizesSheet(s: Section, i: Item, lines: List<Line>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.background) {
        KeepAppScale { SizesContent(s, i, lines, onDismiss) }
    }
}

@Composable
internal fun SizesContent(s: Section, i: Item, lines: List<Line>, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val total = inCart(lines, i)
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp + navBarMissing())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PicBox(i.pic, 108.dp, 81.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                T(i.name, 19.sp, FontWeight.ExtraBold, maxLines = 2)
                Ur(i.ur, 14.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            i.sizes.ifEmpty { listOf("") }.forEach { z ->
                val l = StoreDemand.line(s, i, z)
                val q = lines.firstOrNull { it.key == l.key }?.qty ?: 0
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (q > 0) cs.primaryContainer else cs.surface).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T(z.ifEmpty { "How many ${i.unit}?" }, 16.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 2)
                    QtyControl(l, q, wide = true)
                }
            }
        }
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(50.dp), shape = RoundedCornerShape(14.dp)) {
            Text(if (total > 0) "Done · ${num(total)} ${i.unit}" else "Done", fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
        }
    }
}

@Composable
private fun Results(cat: StoreDemand.Catalogue, q: String, lines: List<Line>, bottom: Dp, onOther: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val hits = remember(cat, q) { StoreDemand.search(cat, q) }
    LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = bottom), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { ChipHeading(if (hits.isEmpty()) "NOTHING FOUND" else "${hits.size} FOUND", modifier = Modifier.padding(start = 2.dp)) }
        items(hits, key = { "${it.item.id}|${it.size}" }) { h ->
            val l = StoreDemand.line(h.section, h.item, h.size)
            Surface(shape = Card16, color = cs.surface, shadowElevation = 1.dp) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PicBox(h.item.pic, 54.dp, 50.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                        T(h.item.name, 14.5.sp, FontWeight.Bold, maxLines = 2)
                        T(h.size.ifEmpty { h.item.unit }, 12.sp, FontWeight.SemiBold, cs.onSurfaceVariant)
                    }
                    QtyControl(l, lines.firstOrNull { it.key == l.key }?.qty ?: 0)
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(Card16).border(1.5.dp, cs.outlineVariant, Card16).clickable(onClick = onOther).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(54.dp, 50.dp).clip(RoundedCornerShape(11.dp)).background(Tones.amber.bg), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = Tones.amber.fg)
                }
                Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                    T("Not here?", 14.5.sp, FontWeight.Bold)
                    T("Add it by name, voice or photo", 12.sp, FontWeight.SemiBold, cs.onSurfaceVariant, maxLines = 2)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = cs.onSurfaceVariant)
            }
        }
    }
}

/** An item the list doesn't have: its name (typed or spoken) or a photo, and how many. */
@Composable
private fun OtherItem(start: String, onDone: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(start) }
    var qty by remember { mutableStateOf("1") }
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    val pick = rememberTeamPhotoPicker { photo = it }
    val n = qty.toIntOrNull() ?: 0
    AlertDialog(
        onDismissRequest = { onDone(false) },
        title = { Text("Add another item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Item and size") }, trailingIcon = voiceMic(name) { name = it }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    qty, { qty = digits(it) }, label = { Text("How many") }, singleLine = true, isError = n == 0,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = pick) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (photo == null) "Add a photo" else "Photo added ✓ Change")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = n > 0 && (name.isNotBlank() || photo != null), onClick = {
                StoreDemand.addOther(ctx, name, n, photo?.let { StoreDemand.keepPhoto(ctx, it) }.orEmpty())
                onDone(true)
            }) { Text("Add to cart") }
        },
        dismissButton = { TextButton(onClick = { onDone(false) }) { Text("Cancel") } },
    )
}

private val ShortDay = DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH)

/** A yes/no row of the cart, tinted while it is on. */
@Composable
private fun CartSwitch(title: String, sub: String, on: Boolean, tint: Color, onChange: (Boolean) -> Unit) = Surface(shape = Card16, color = if (on) tint else MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            T(title, 14.sp, FontWeight.Bold)
            T(sub, 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
}

/** Cart, date and Send on one screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CartPage(cart: StoreDemand.Cart, onBack: () -> Unit, onAddMore: () -> Unit, onHouse: () -> Unit, onSent: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()
    var day by remember { mutableStateOf(today.plusDays(1)) }
    var pickDay by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val me by TeamRepo.me.collectAsState()
    // L32 The owner tries the whole flow alone: every card comes to his own phone and nobody else sees anything.
    var test by rememberSaveable { mutableStateOf(false) }
    var urgent by rememberSaveable { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    val pick = rememberTeamPhotoPicker(multi = true) { b -> StoreDemand.edit(ctx) { it.copy(notePhotos = it.notePhotos + StoreDemand.keepPhoto(ctx, b)) } }

    fun send() {
        busy = true
        problem = null
        scope.launch {
            val r = runCatching { StoreDemand.send(ctx, day.atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), test, urgent) }
            busy = false
            r.onSuccess {
                Toast.makeText(ctx, "Demand $it sent", Toast.LENGTH_SHORT).show()
                onSent()
            }.onFailure {
                problem = if ((it as? com.google.firebase.firestore.FirebaseFirestoreException)?.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE)
                    "No internet. Your cart is kept, send it when you are online." else "Couldn't send: ${it.message}. Your cart is kept."
            }
        }
    }

    Scaffold(
        containerColor = cs.background,
        bottomBar = {
            Column(Modifier.background(cs.background).safeBottomPadding()) {
                HorizontalDivider(color = cs.surfaceVariant)
                problem?.let { Text(it, color = cs.error, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp)) }
                Button(
                    onClick = { if (cart.house.isEmpty()) onHouse() else send() }, enabled = !busy && cart.lines.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 9.dp).height(50.dp), shape = RoundedCornerShape(14.dp),
                ) {
                    if (cart.house.isNotEmpty() && !busy) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(if (busy) "Sending…" else if (cart.house.isEmpty()) "Pick a location to send" else (if (test) "Send test demand · " else "Send demand · ") + cart.house, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = pad.calculateTopPadding() + 6.dp, bottom = pad.calculateBottomPadding() + 16.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                    T("Your demand", 20.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onAddMore) { Text("+ Add more", fontWeight = FontWeight.Bold) }
                }
            }
            item { Row { HouseBar(cart.house, { T("Change", 13.sp, FontWeight.Bold, cs.onPrimaryContainer) }, onHouse) } }
            if (cart.lines.isEmpty()) item { Text("Your cart is empty.", color = cs.onSurfaceVariant, modifier = Modifier.padding(12.dp)) }
            else item {
                Surface(shape = Card16, color = cs.surface, shadowElevation = 1.dp) {
                    Column(Modifier.padding(horizontal = 9.dp)) {
                        val refill = cart.house == StoreDemand.REFILL
                        cart.lines.forEachIndexed { i, l ->
                            if (i > 0) HorizontalDivider(color = cs.surfaceVariant)
                            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                PicBox(l.pic, 48.dp, 44.dp)
                                Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                                    T(l.name, 14.sp, FontWeight.Bold, maxLines = 2)
                                    T(listOf(l.size, if (refill) "to the store" else if (l.site) "to your site" else "from store").filter { it.isNotEmpty() }.joinToString(" · "), 11.5.sp, FontWeight.SemiBold, cs.onSurfaceVariant, maxLines = 2)
                                }
                                QtyControl(l, l.qty)
                            }
                        }
                    }
                }
            }
            item { ChipHeading("WHEN DO YOU NEED IT?", modifier = Modifier.padding(start = 2.dp, top = 6.dp)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TwoLineChip("Today", today.format(ShortDay), day == today) { day = today }
                    TwoLineChip("Tomorrow", today.plusDays(1).format(ShortDay), day == today.plusDays(1)) { day = today.plusDays(1) }
                    val far = day > today.plusDays(1)
                    TwoLineChip("Other", if (far) day.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)) else "📅 Pick", far) { pickDay = true }
                }
            }
            item {
                OutlinedTextField(
                    cart.note, { v -> StoreDemand.edit(ctx) { it.copy(note = v) } }, placeholder = { Text("Note (optional)") }, shape = RoundedCornerShape(14.dp),
                    trailingIcon = {
                        Row(Modifier.padding(end = 4.dp)) {
                            IconButton(onClick = pick, enabled = cart.notePhotos.size < 5, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.PhotoCamera, contentDescription = "Add a photo") }
                            voiceMic(cart.note, small = true) { v -> StoreDemand.edit(ctx) { it.copy(note = v) } }?.invoke()
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = cs.surface, unfocusedContainerColor = cs.surface, unfocusedBorderColor = cs.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cart.voice.isEmpty()) {
                        TeamHoldToRecord(onState = { recording = it }, onRecorded = { b, ms -> StoreDemand.setVoice(ctx, b, ms) }, size = 38.dp)
                        T(if (recording) "Recording…" else "Add a voice note (optional)", 13.sp, color = if (recording) cs.error else cs.onSurfaceVariant, maxLines = 2)
                    } else {
                        val b = remember(cart.voice) { StoreDemand.voice(ctx) }
                        VoicePlayer("cart-${cart.voice}", b, cart.voiceMs, TeamMedia.waveFor(cart.voiceMs), cs.onSurface, Modifier.weight(1f))
                        IconButton(onClick = { TeamMedia.stopPlaying(); StoreDemand.setVoice(ctx, null) }) { Icon(Icons.Rounded.Close, contentDescription = "Remove voice note") }
                    }
                }
            }
            item { CartSwitch("🔴 Urgent", "Only when work is waiting for this material. The office sees it marked urgent.", urgent, Tones.late.bg) { urgent = it } }
            if (me?.role == Team.OWNER && me?.active == true)
                item { CartSwitch("Test demand", "Every card comes only to your phone. Nobody in the team sees it.", test, Tones.amber.bg) { test = it } }
            if (cart.notePhotos.isNotEmpty()) item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(cart.notePhotos, key = { it }) { p ->
                        Box {
                            PicBox(p, 84.dp, 70.dp)
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(3.dp).size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).clickable { StoreDemand.dropPhoto(ctx, p) },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (pickDay) {
        val first = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= first },
        )
        DatePickerDialog(
            onDismissRequest = { pickDay = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDay = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDay = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

/** His own demands, newest first, each part with its four steps. A contractor's whole app: his cards are on top (L14). */
@Composable
fun MyDemandsScreen(onBack: (() -> Unit)?, onNew: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    DisposableEffect(Unit) {
        val reg = StoreDemand.listenMine()
        onDispose { reg?.remove() }
    }
    val me by TeamRepo.me.collectAsState()
    val mine by StoreDemand.mine.collectAsState()
    val tasks by TeamRepo.tasks.collectAsState()
    val now = System.currentTimeMillis()
    val cards = if (me?.contractor == true) tasks.filter { it.toUid == me?.uid && it.open }.sortedBy { it.due.takeIf { d -> d > 0L } ?: Long.MAX_VALUE } else emptyList()
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = cs.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNew, containerColor = cs.primary, contentColor = cs.onPrimary,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) }, text = { Text("New demand", fontWeight = FontWeight.Bold) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = pad.calculateTopPadding() + 6.dp, bottom = pad.calculateBottomPadding() + 88.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                    T("My demands", 22.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                    if (onBack == null) IconButton(onClick = { leaving = true }) { Icon(Icons.Rounded.Settings, contentDescription = "Your account") }
                }
            }
            if (cards.isNotEmpty()) item {
                Row(Modifier.padding(horizontal = 3.dp)) {
                    ChipHeading("NEEDS YOU", modifier = Modifier.weight(1f))
                    T("${cards.size}", 11.5.sp, FontWeight.Bold, cs.onSurfaceVariant)
                }
            }
            items(cards, key = { "t${it.id}" }) { t ->
                ContractorCard(t, now, opened == t.id) { opened = if (opened == t.id) null else t.id }
            }
            if (mine.isEmpty()) item { Text("No demands yet. Tap New demand to order material for a location.", color = cs.onSurfaceVariant, modifier = Modifier.padding(12.dp)) }
            mine.forEach { d ->
                item(key = "h${d.id}") {
                    Row(Modifier.padding(start = 3.dp, end = 3.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("${if (d.refill) "Store" else d.house} · ${d.id}", 14.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (d.test) T("Delete test demand", 12.5.sp, FontWeight.Bold, cs.error, Modifier.clickable { StoreDemand.deleteTest(d) }.padding(vertical = 4.dp))
                        else T("needed ${MatFlow.day(d.needBy)}", 11.5.sp, FontWeight.SemiBold, cs.onSurfaceVariant)
                    }
                }
                items(d.parts, key = { it.no }) { PartCard(d, it) }
            }
        }
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(me?.name.orEmpty()) },
        text = { Text("Signed in with ${PhoneNo.show(me?.phone.orEmpty())}. If you sign out, the office must allow you again.") },
        confirmButton = { TextButton(onClick = { leaving = false }) { Text("Stay") } },
        dismissButton = { TextButton(onClick = { leaving = false; TeamRepo.signOut() }) { Text("Sign out", color = cs.error) } },
    )
}

/** A card on the contractor's screen: "Receive at site", or a task somebody in the office gave him (L34). */
@Composable
private fun ContractorCard(t: TeamTask, now: Long, open: Boolean, onToggle: () -> Unit) {
    if (t.mat != null) return MatTaskCard(t, now, false, 0L, false, RowPos.SINGLE, open, onToggle, { TeamRepo.markDone(t) })
    // Photo proof: Done asks for the photo inside the opened card.
    val done = { if (t.photoProof && t.proofAt == 0L) { if (!open) onToggle() } else TeamRepo.markDone(t) }
    TaskCard(
        title = t.title, done = false, onTick = done, time = t.due.takeIf { it > 0L }?.let { Fmt.dueLabel(it) }, late = t.due in 1..now, person = t.fromFirst,
        chips = TeamUi.receiverChips(t), noTimeChip = false, urgent = t.urgent, banner = TeamUi.banner(LocalContext.current, t, TeamRepo.uid),
        expanded = open, onClick = onToggle, pos = RowPos.SINGLE,
    ) { TeamReceiverPanel(t, null, onDone = done, onReminder = null, onMove = null) }
}

@Composable
private fun PartCard(d: StoreDemand.Demand, p: StoreDemand.Part) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val one = p.lines.singleOrNull()
    var open by rememberSaveable(p.no) { mutableStateOf(false) }
    var change by remember { mutableStateOf<Int?>(null) }
    val free = p.lines.indices.any { it !in p.held && p.lines[it].qty > 0 }
    Surface(shape = Card16, color = cs.surface, shadowElevation = 1.dp, onClick = { open = !open }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PicBox(picOf(d, p.lines.firstOrNull()), 54.dp, 46.dp)
                Column(Modifier.weight(1f).padding(start = 11.dp)) {
                    T(if (one != null) "${one.name} · ${num(one.qty)} ${one.unit}" else "${p.section} · ${p.lines.size} items", 15.sp, FontWeight.Bold, maxLines = 2)
                    T("${p.no} · " + if (d.refill) "for the store" else if (p.site) "goes to your site" else "from the store", 11.5.sp, color = cs.onSurfaceVariant)
                }
                Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, contentDescription = if (open) "Close" else "Open", tint = cs.onSurfaceVariant)
            }
            Spacer(Modifier.height(9.dp))
            if (p.status == "cancelled") T("Cancelled", 13.sp, FontWeight.Bold, cs.error)
            else StoreDemand.steps(p, d.refill).let { (labels, at) -> Steps(labels, at) }
            if (p.news.isNotBlank()) T(p.news.replaceFirstChar { it.uppercase() }, 12.sp, FontWeight.SemiBold, cs.onSurfaceVariant, Modifier.padding(top = 7.dp), maxLines = if (open) 6 else 2)
            if (open) {
                Spacer(Modifier.height(6.dp))
                p.lines.forEachIndexed { i, l ->
                    HorizontalDivider(color = cs.surfaceVariant)
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                        PicBox(picOf(d, l), 36.dp, 34.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                            T(listOf(l.name, l.size).filter { it.isNotBlank() }.joinToString(" "), 13.sp, FontWeight.SemiBold, maxLines = 2)
                            T(if (l.qty == 0) "cancelled" else "${num(l.qty)} ${l.unit}", 12.sp, color = if (l.qty == 0) cs.error else cs.onSurfaceVariant)
                        }
                        if (i !in p.held && l.qty > 0) T("Change", 13.sp, FontWeight.Bold, cs.primary, Modifier.clickable { change = i }.padding(8.dp))
                    }
                }
                if (!free && p.status !in setOf("cancelled", "collected", "received")) T("To change this now, call the store manager.", 11.5.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp), maxLines = 2)
            }
        }
    }
    change?.let { i ->
        val l = p.lines[i]
        var n by remember { mutableStateOf(l.qty) }
        TeamReasonDialog(
            "Change or cancel", "${listOf(l.name, l.size).filter { it.isNotBlank() }.joinToString(" ")}, asked ${num(l.qty)} ${l.unit}. 0 means cancel.",
            listOf("Not needed", "Wrong quantity", "Wrong size"), if (n == 0) "Cancel item" else "Change", { change = null },
            top = { QtyStepper(n, l.unit) { n = it } }, ready = n != l.qty, extrasOn = false,
        ) { r, _ ->
            change = null
            StoreDemand.change(d, d.parts.indexOf(p), i, n, r.trim())
            Toast.makeText(ctx, "Sent to the store", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun picOf(d: StoreDemand.Demand, l: Line?): String = l?.pic.orEmpty().ifEmpty { l?.photo?.takeIf { it.isNotEmpty() }?.let { "d_${d.id}_$it" }.orEmpty() }

@Composable
private fun Steps(steps: List<String>, at: Int) {
    val cs = MaterialTheme.colorScheme
    // The first step is done the moment it is sent, the last one once he has the goods; the one between is where it is now.
    fun done(i: Int) = i < at || (i == at && (at == 0 || at == steps.lastIndex))
    Row {
        steps.forEachIndexed { i, label ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    fun bar(on: Boolean, show: Boolean) = if (!show) Color.Transparent else if (on) InCart else cs.surfaceVariant
                    Box(Modifier.weight(1f).height(3.dp).background(bar(i <= at, i > 0)))
                    Box(Modifier.size(22.dp).clip(CircleShape).background(if (done(i)) InCart else if (i == at) cs.primary else cs.surfaceVariant), contentAlignment = Alignment.Center) {
                        if (done(i)) Icon(Icons.Rounded.Check, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                    Box(Modifier.weight(1f).height(3.dp).background(bar(i < at, i < steps.lastIndex)))
                }
                Spacer(Modifier.height(4.dp))
                T(label, 10.5.sp, if (i == at) FontWeight.ExtraBold else FontWeight.SemiBold, if (i == at && !done(i)) cs.primary else if (done(i)) InCart else cs.onSurfaceVariant, maxLines = 2, align = TextAlign.Center)
            }
        }
    }
}
