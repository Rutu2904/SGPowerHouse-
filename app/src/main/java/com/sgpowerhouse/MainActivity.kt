package com.sgpowerhouse
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import java.time.LocalDate

val Gold = Color(0xFFD4AF37); val Bright = Color(0xFFF5D061); val Bg = Color(0xFF0B0B0D); val CardBg = Color(0xFF16161A)
fun color(s: Status) = when (s) { Status.ACTIVE -> Color(0xFF34D399); Status.EXPIRED -> Color(0xFFD9706C); else -> Color(0xFFF2B84B) }

class MainActivity : ComponentActivity() {
    private val store get() = (application as App).store
    private var today by mutableStateOf(LocalDate.now())
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContent {
            MaterialTheme(darkColorScheme(primary = Gold, onPrimary = Bg, background = Bg, surface = CardBg,
                surfaceContainerHigh = CardBg, secondaryContainer = Gold, onSecondaryContainer = Bg)) {
                Surface(Modifier.fillMaxSize(), color = Bg) { Home(store, today) }
            }
        }
    }
    override fun onResume() { super.onResume(); today = LocalDate.now() }
    override fun onStop() { super.onStop(); store.flush() }
}

@Composable fun Btn(text: String, onClick: () -> Unit) =
    Button(onClick, Modifier.heightIn(min = 52.dp)) { Text(text, fontSize = 16.sp) }

@Composable fun Field(label: String, v: String, number: Boolean = false, set: (String) -> Unit) =
    OutlinedTextField(v, set, Modifier.fillMaxWidth(), label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text))

@Composable fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, pick: (T) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        options.forEach { FilterChip(it == selected, { pick(it) }, { Text(label(it)) }) }
    }

@Composable fun Popup(title: String, close: () -> Unit, ok: String, onOk: () -> Unit, body: @Composable ColumnScope.() -> Unit) =
    AlertDialog(close, confirmButton = { TextButton(onOk) { Text(ok) } },
        dismissButton = { TextButton(close) { Text("Cancel") } }, title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), content = body) })

@Composable fun Home(store: Store, today: LocalDate) {
    val d by store.data.collectAsState()
    val message by store.message.collectAsState()
    var tab by remember { mutableStateOf("Members") }
    var filter by remember { mutableStateOf("All") }
    var search by remember { mutableStateOf("") }
    var window by remember { mutableIntStateOf(store.window) }
    var open by remember { mutableStateOf<Pair<String, Member?>?>(null) }
    val live = remember(d) { d.members.filter { !it.deleted } }
    fun matches(m: Member, f: String): Boolean {
        val s = status(m.expiry, today, window)
        return when (f) {
            "All" -> true
            "Active" -> s != Status.EXPIRED
            "Remaining Fee" -> m.pending > 0
            else -> s.label == f
        }
    }
    val kpis = remember(d, today, window) {
        listOf("Active", "Expiring Soon", "Expired").map { f -> f to "${live.count { matches(it, f) }}" } +
            ("All" to "${d.members.size}") +
            ("Expiring Today" to "${live.count { matches(it, "Expiring Today") }}") +
            ("Remaining Fee" to "Rs. ${totalPending(live)}")
    }
    val shown = remember(d, filter, search, today, window) {
        live.filter { matches(it, filter) && (it.name.contains(search, true) || it.phone.contains(search)) }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
        Text("SG Power House", color = Bright, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Karanjivane", color = Gold)
        kpis.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                row.forEach { (name, value) ->
                    Card(onClick = { filter = name; tab = "Members" }, modifier = Modifier.weight(1f).height(84.dp),
                        colors = CardDefaults.cardColors(CardBg)) {
                        Column(Modifier.padding(8.dp)) {
                            Text(value, color = Bright, fontSize = 20.sp, maxLines = 1)
                            Text(if (name == "All") "Total Admissions" else name, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Chips(listOf("Members", "Collection", "Backup"), tab, { it }) { tab = it }
        if (message.isNotEmpty()) TextButton({ store.message.value = "" }) { Text("$message (OK)") }
        if (!store.linked && tab != "Backup") TextButton({ tab = "Backup" }) { Text("Set up your backup file now") }
        when (tab) {
            "Members" -> {
                Field("Search name or phone", search) { search = it }
                Btn("+ Add Member") { open = "edit" to null }
                Text("Showing: $filter (${shown.size})", color = Gold)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown, key = { it.id }) { m ->
                        val s = status(m.expiry, today, window)
                        Card(onClick = { open = "view" to m }, colors = CardDefaults.cardColors(CardBg)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                Text(m.name, fontSize = 19.sp)
                                Text("${s.label} | ${m.expiry}", color = color(s))
                                if (m.pending > 0) Text("Remaining: Rs. ${m.pending}")
                            }
                        }
                    }
                }
            }
            "Collection" -> Report(d, today, live)
            else -> {
                Backup(store)
                Text("Expiring Soon means within:")
                Chips(listOf(3, 7, 15), window, { "$it days" }) { window = it; store.window = it }
            }
        }
    }
    open?.let { (kind, m) -> MemberDialog(store, today, kind, m, d, { open = it }) }
}

@Composable fun Report(d: Data, today: LocalDate, live: List<Member>) {
    val names = remember(d) { d.members.associate { it.id to it.name } }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Total paid: Rs. ${d.payments.sumOf { it.amount }}\nTotal pending: Rs. ${totalPending(live)}", color = Bright, fontSize = 20.sp) }
        item { Text("Collected in the last", color = Gold) }
        items(PLANS) { Text("$it Month${if (it > 1) "s" else ""}: Rs. ${collected(d.payments, today, it)}", fontSize = 18.sp) }
        item { Text("Month by month", color = Gold) }
        items(byMonth(d.payments).toList()) { Text("${it.first}: Rs. ${it.second}") }
        item { Text("All payments", color = Gold) }
        items(d.payments, key = { it.id }) {
            Text("${it.date} | ${names[it.memberId]} | Rs. ${it.amount} | ${it.mode} | " +
                (if (it.months > 0) "${it.months} month plan" else "Pending fee") + " ${it.notes}")
        }
    }
}

@Composable fun Backup(store: Store) {
    var confirm by remember { mutableStateOf<(() -> Unit)?>(null) }
    val create = rememberLauncherForActivityResult(CreateDocument("application/json")) { it?.let(store::linkNew) }
    val existing = rememberLauncherForActivityResult(OpenDocument()) { it?.let(store::openExisting) }
    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { it?.let(store::export) }
    val import = rememberLauncherForActivityResult(OpenDocument()) { it?.let(store::import) }
    Text(if (store.linked) "Backup file is linked." else "No backup file linked yet.")
    Btn("New gym: Create backup file") { create.launch("sg_power_house_data.json") }
    Btn("New phone: Link existing file") { confirm = { existing.launch(arrayOf("*/*")) } }
    Btn("Save a copy (Export)") { export.launch("sg_copy_${LocalDate.now()}.json") }
    Btn("Restore a copy (Import)") { confirm = { import.launch(arrayOf("*/*")) } }
    confirm?.let { go -> Popup("Replace data?", { confirm = null }, "Continue", { confirm = null; go() }) {
        Text("All data now in this app will be replaced by the file you choose.") } }
}

@Composable fun MemberDialog(store: Store, today: LocalDate, kind: String, m: Member?, d: Data,
    go: (Pair<String, Member?>?) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var name by remember(kind) { mutableStateOf(m?.name ?: "") }
    var phone by remember(kind) { mutableStateOf(m?.phone ?: "") }
    var batch by remember(kind) { mutableStateOf(m?.batch ?: "Morning") }
    var plan by remember(kind) { mutableIntStateOf(m?.plan ?: 1) }
    var joined by remember(kind) { mutableStateOf("${m?.joined ?: today}") }
    var expiry by remember(kind) { mutableStateOf("${m?.expiry ?: ""}") }
    var fee by remember(kind) { mutableStateOf("") }
    var paid by remember(kind) { mutableStateOf("") }
    var mode by remember(kind) { mutableStateOf("Cash") }
    var notes by remember(kind) { mutableStateOf("") }
    var error by remember(kind) { mutableStateOf("") }
    var text by remember(kind) { mutableStateOf(m?.let {
        val line = if (it.expiry < today) "expired on" else "expires on"
        "Hello ${it.name}, this is a reminder from SG Power House, Karanjivane. Your membership $line ${it.expiry}. " +
            "Please renew it on time. Remaining fee: Rs. ${it.pending}. Thank you!" } ?: "") }
    val close = { go(null) }
    val money = @Composable {
        Field("Amount paid now (Rs.)", paid, true) { paid = it }
        Chips(listOf("Cash", "UPI", "Card"), mode, { it }) { mode = it }
        Field("Notes", notes) { notes = it }
    }
    fun amount(s: String) = if (s.isBlank()) 0 else s.toIntOrNull()?.takeIf { it >= 0 }
    fun payment(months: Int, value: Int) = Payment(memberId = m?.id ?: 0, amount = value, months = months,
        date = today, mode = mode, notes = notes)

    when (kind) {
        "view" -> Popup(m!!.name, close, "Close", close) {
            Text("${m.phone}\nBatch: ${m.batch}\nPlan: ${m.plan} month(s)\nJoined: ${m.joined}\nExpiry: ${m.expiry}\nRemaining: Rs. ${m.pending}")
            if (m.id in d.present) Text("Present today", color = color(Status.ACTIVE))
            else Btn("Mark Attendance") { store.attend(m.id) }
            Btn("Renew") { go("renew" to m) }
            if (m.pending > 0) Btn("Collect Remaining Fee") { go("collect" to m) }
            Btn("WhatsApp Reminder") { go("whatsapp" to m) }
            Btn("Edit") { go("edit" to m) }
            Btn("Delete") { go("delete" to m) }
        }
        "delete" -> Popup("Delete ${m!!.name}?", close, "Delete", { store.save(m.copy(deleted = true)); close() }) {
            Text("Payment history is kept. Remaining fee of this member is removed from the total.")
        }
        "whatsapp" -> Popup("Check message", close, "Open WhatsApp", {
            val number = indianPhone(m!!.phone)
            if (number == null) error = "Phone number is not valid." else {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number?text=${Uri.encode(text)}"))
                val sent = listOf("com.whatsapp", "com.whatsapp.w4b").any {
                    runCatching { context.startActivity(Intent(i).setPackage(it)) }.isSuccess }
                if (!sent) runCatching { context.startActivity(Intent.createChooser(i, "Send reminder")) }
                close()
            }
        }) { Field("Message", text) { text = it }; Text(error) }
        "collect" -> Popup("Collect fee", close, "Save", {
            val v = amount(paid)
            if (v == null || v == 0 || v > m!!.pending) error = "Enter an amount up to Rs. ${m!!.pending}."
            else { store.save(m.copy(pending = m.pending - v), payment(0, v)); close() }
        }) { money(); Text(error) }
        else -> {
            val renew = kind == "renew"
            Popup(if (renew) "Renew" else if (m == null) "Add Member" else "Edit Member", close, "Save", {
                val f = amount(fee); val p = amount(paid)
                val j = runCatching { LocalDate.parse(joined) }.getOrNull()
                val e = if (m != null && !renew) runCatching { LocalDate.parse(expiry) }.getOrNull()
                    else j?.plusMonths(plan.toLong())
                if (name.isBlank() || indianPhone(phone) == null) error = "Enter name and 10 digit phone."
                else if (f == null || p == null || j == null || e == null) error = "Check amounts and dates (YYYY-MM-DD)."
                else if ((renew || m == null) && p > f + (m?.pending ?: 0)) error = "Paid amount is more than the fee."
                else {
                    val base = Member(m?.id ?: 0, name.trim(), phone, batch, plan, j, e, m?.pending ?: 0)
                    if (renew) store.save(base.copy(expiry = renewedExpiry(m!!.expiry, today, plan),
                        pending = newPending(m.pending, f, p)), payment(plan, p))
                    else if (m == null) store.save(base.copy(pending = newPending(0, f, p)), payment(plan, p))
                    else store.save(base)
                    close()
                }
            }) {
                if (!renew) {
                    Field("Name", name) { name = it }
                    Field("Phone", phone, true) { phone = it }
                    Chips(listOf("Morning", "Evening"), batch, { it }) { batch = it }
                    Field("Join date (YYYY-MM-DD)", joined) { joined = it }
                    if (m != null) Field("Expiry date (YYYY-MM-DD)", expiry) { expiry = it }
                }
                if (renew || m == null) {
                    Text("Plan (months)")
                    Chips(PLANS, plan, { "$it" }) { plan = it }
                    Field("Plan fee (Rs.)", fee, true) { fee = it }
                    money()
                }
                Text(error, color = color(Status.EXPIRED))
            }
        }
    }
}
