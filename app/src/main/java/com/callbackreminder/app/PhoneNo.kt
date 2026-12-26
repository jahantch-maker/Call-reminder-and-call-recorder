package com.callbackreminder.app

import android.telephony.PhoneNumberUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.Locale

/**
 * 10 Dec (WEB23) Mobile numbers of any country, the same as the website. A box has a country chip (🇵🇰 +92 first;
 * overseas plot owners' countries next, then all, with search); the number is typed without 0. Saved: a Pakistani
 * mobile as before (03001234567), any other as +971501234567. Shown everywhere: 0300 1234567, or +971 50 123 4567
 * (never +92: it confuses people). Matching already uses the last 10 digits, so 0300… and +92300… are one number.
 */
object PhoneNo {
    /** Country → calling code (from Google's libphonenumber, the same list as the website). */
    private const val TABLE = "AC247 AD376 AE971 AF93 AG1 AI1 AL355 AM374 AO244 AR54 AS1 AT43 AU61 AW297 AX358 AZ994 BA387 BB1 BD880 BE32 BF226 BG359 BH973 BI257 BJ229 BL590 BM1 BN673 BO591 BQ599 BR55 BS1 BT975 BW267 BY375 BZ501 CA1 CC61 CD243 CF236 CG242 CH41 CI225 CK682 CL56 CM237 CN86 CO57 CR506 CU53 CV238 CW599 CX61 CY357 CZ420 DE49 DJ253 DK45 DM1 DO1 DZ213 EC593 EE372 EG20 EH212 ER291 ES34 ET251 FI358 FJ679 FK500 FM691 FO298 FR33 GA241 GB44 GD1 GE995 GF594 GG44 GH233 GI350 GL299 GM220 GN224 GP590 GQ240 GR30 GT502 GU1 GW245 GY592 HK852 HN504 HR385 HT509 HU36 ID62 IE353 IL972 IM44 IN91 IO246 IQ964 IR98 IS354 IT39 JE44 JM1 JO962 JP81 KE254 KG996 KH855 KI686 KM269 KN1 KP850 KR82 KW965 KY1 KZ7 LA856 LB961 LC1 LI423 LK94 LR231 LS266 LT370 LU352 LV371 LY218 MA212 MC377 MD373 ME382 MF590 MG261 MH692 MK389 ML223 MM95 MN976 MO853 MP1 MQ596 MR222 MS1 MT356 MU230 MV960 MW265 MX52 MY60 MZ258 NA264 NC687 NE227 NF672 NG234 NI505 NL31 NO47 NP977 NR674 NU683 NZ64 OM968 PA507 PE51 PF689 PG675 PH63 PK92 PL48 PM508 PR1 PS970 PT351 PW680 PY595 QA974 RE262 RO40 RS381 RU7 RW250 SA966 SB677 SC248 SD249 SE46 SG65 SH290 SI386 SJ47 SK421 SL232 SM378 SN221 SO252 SR597 SS211 ST239 SV503 SX1 SY963 SZ268 TA290 TC1 TD235 TG228 TH66 TJ992 TK690 TL670 TM993 TN216 TO676 TR90 TT1 TV688 TW886 TZ255 UA380 UG256 US1 UY598 UZ998 VA39 VC1 VE58 VG1 VI1 VN84 VU678 WF681 WS685 XK383 YE967 YT262 ZA27 ZM260 ZW263"
    val codes: Map<String, String> by lazy { TABLE.split(' ').associate { it.take(2) to it.drop(2) } }
    val TOP = listOf("PK", "AE", "SA", "GB", "OM", "QA", "US", "CA")
    val all: List<String> by lazy { TOP + codes.keys.filter { it !in TOP }.sortedBy { name(it) } }

    fun name(iso: String): String = Locale("", iso).getDisplayCountry(Locale.ENGLISH).ifBlank { iso }
    fun flag(iso: String): String = iso.uppercase(Locale.ROOT).map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    fun code(iso: String): String = codes[iso].orEmpty()

    private fun pk(d: String) = (d.length == 11 && d.startsWith("03")) || (d.length == 12 && d.startsWith("923"))

    /** How a number is shown: 0300 1234567, or +971 50 123 4567 for another country; anything else as it was. */
    fun show(v: String): String {
        val d = v.filter(Char::isDigit)
        if (d.isEmpty()) return v
        if (pk(d)) return "0" + d.takeLast(10).let { it.take(3) + " " + it.drop(3) }
        if (!v.trim().startsWith("+") && !d.startsWith("00")) return v.trim()
        val e = "+" + d.removePrefix("00")
        return runCatching { PhoneNumberUtils.formatNumber(e, "PK") }.getOrNull()?.takeIf { it.isNotBlank() } ?: e
    }

    /** A saved number → its country and the digits after the code (old 03xx numbers are Pakistan). */
    fun split(v: String): Pair<String, String> {
        val d = v.filter(Char::isDigit)
        if (d.isEmpty()) return "PK" to ""
        if (pk(d)) return "PK" to d.takeLast(10)
        if (!v.trim().startsWith("+")) return "PK" to d
        val iso = TOP.firstOrNull { d.startsWith(code(it)) }
            ?: codes.entries.filter { d.startsWith(it.value) }.maxByOrNull { it.value.length }?.key ?: return "PK" to d
        return iso to d.drop(code(iso).length)
    }

    /** What is typed in the box for [iso]: a pasted 0 or +code is cleaned off; Pakistan takes 10 digits. */
    fun clean(iso: String, typed: String): String {
        var d = typed.filter(Char::isDigit)
        val cc = code(iso)
        if (cc.isNotEmpty() && d.startsWith("00$cc")) d = d.drop(2 + cc.length)
        else if (cc.isNotEmpty() && (typed.trim().startsWith("+") || (iso == "PK" && d.length == 12)) && d.startsWith(cc)) d = d.drop(cc.length)
        return d.trimStart('0').take(if (iso == "PK") 10 else 15)
    }

    /** What the box saves: "" (empty), the number, or null (not a mobile number of that country). */
    fun save(iso: String, nat: String): String? {
        val d = nat.filter(Char::isDigit)
        if (d.isEmpty()) return ""
        if (iso == "PK") return if (d.length == 10 && d.startsWith("3")) "0$d" else null
        val e = runCatching { PhoneNumberUtils.formatNumberToE164(d, iso) }.getOrNull() ?: return null
        return e.takeIf { it.startsWith("+" + code(iso)) }
    }

    /** The words under a wrong box. */
    fun problem(iso: String): String =
        if (iso == "PK") "A Pakistani mobile: 10 digits starting 3, e.g. 300 1234567" else "Not a mobile number of ${name(iso)}. Type it without 0."
}

/** Shows digits with a separator before the given positions (CNIC 35202-1234567-1, phone 300 1234567).
 * Only drawn, never typed in, so the cursor stays right after the last digit (27 Dec: a typed space left it before the 4th). */
class Grouped(private val cuts: List<Int>, private val sep: Char) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        val out = buildString { s.forEachIndexed { i, ch -> if (i in cuts) append(sep); append(ch) } }
        return TransformedText(AnnotatedString(out), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset + cuts.count { it < offset }
            override fun transformedToOriginal(offset: Int): Int {
                var o = offset
                cuts.filter { it < s.length }.forEachIndexed { k, cut -> if (cut + k < offset) o-- }
                return o.coerceIn(0, s.length)
            }
        })
    }
}

private val PkCuts = Grouped(listOf(3), ' ')

/** The phone box: [🇵🇰 +92 ▾][300 1234567]. The parent keeps [iso] and [nat]; [PhoneNo.save] gives the number. */
@Composable
fun PhoneBox(
    label: String, iso: String, nat: String, onIso: (String) -> Unit, onNat: (String) -> Unit,
    modifier: Modifier = Modifier, optional: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    var picking by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val bad = nat.isNotEmpty() && PhoneNo.save(iso, nat) == null && (!focused || (iso == "PK" && !nat.startsWith("3")))
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
        // The code is fixed by the chip: tap it to pick another country.
        Surface(
            shape = RoundedCornerShape(14.dp), color = cs.surfaceVariant,
            modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = "Pick country") { picking = true },
        ) {
            Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${PhoneNo.flag(iso)} +${PhoneNo.code(iso)} ▾", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
        OutlinedTextField(
            value = nat,
            visualTransformation = if (iso == "PK") PkCuts else VisualTransformation.None,
            onValueChange = { onNat(PhoneNo.clean(iso, it)) },
            label = { Text(if (optional) label else "$label *", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            placeholder = { Text(if (iso == "PK") "300 1234567" else "Number without 0", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            isError = bad,
            supportingText = if (bad) { { Text(PhoneNo.problem(iso)) } } else null,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
        )
    }
    if (picking) CountryPicker(iso, onClose = { picking = false }) { onIso(it); onNat(PhoneNo.clean(it, nat)); picking = false }
}

/** The country list: search at the top, the usual countries first, then a line, then all A-Z. */
@Composable
private fun CountryPicker(current: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var q by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(20.dp), color = cs.surface, modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Country", fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Search country or code") },
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                val s = q.trim().removePrefix("+").lowercase(Locale.ROOT)
                val list = PhoneNo.all.filter {
                    s.isEmpty() || PhoneNo.name(it).lowercase(Locale.ROOT).contains(s) || PhoneNo.code(it).startsWith(s) || it.lowercase(Locale.ROOT) == s
                }
                if (list.isEmpty()) Text("No country found", color = cs.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                LazyColumn {
                    items(list, key = { it }) { iso ->
                        if (s.isEmpty() && iso == PhoneNo.all[PhoneNo.TOP.size]) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(iso) }.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(PhoneNo.flag(iso))
                            Text(PhoneNo.name(iso), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (iso == current) FontWeight.Bold else FontWeight.Normal)
                            Text("+${PhoneNo.code(iso)}", color = cs.onSurfaceVariant, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
