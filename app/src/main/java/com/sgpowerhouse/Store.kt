package com.sgpowerhouse
import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

class App : Application() { val store by lazy { Store(this) } }
data class Data(val members: List<Member> = emptyList(), val payments: List<Payment> = emptyList(),
    val present: Set<Long> = emptySet())

class Db(c: Context) : SQLiteOpenHelper(c, "gym.db", null, 1) {
    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE m(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT,phone TEXT,batch TEXT,plan INT,joined TEXT,expiry TEXT,pending INT,deleted INT)")
        d.execSQL("CREATE TABLE p(id INTEGER PRIMARY KEY AUTOINCREMENT,memberId INT,amount INT,months INT,date TEXT,mode TEXT,notes TEXT)")
        d.execSQL("CREATE TABLE a(memberId INT,date TEXT,UNIQUE(memberId,date))")
        d.execSQL("CREATE TRIGGER fixed_payment BEFORE UPDATE ON p BEGIN SELECT RAISE(ABORT,'locked'); END")
    }
    override fun onUpgrade(d: SQLiteDatabase, a: Int, b: Int) {}
}

@OptIn(ExperimentalCoroutinesApi::class)
class Store(private val app: Context) {
    private val db by lazy { Db(app).writableDatabase }
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val prefs = app.getSharedPreferences("s", 0)
    private var job: Job? = null
    val data = MutableStateFlow(Data())
    val message = MutableStateFlow("")
    val linked get() = prefs.getString("uri", null) != null
    var window: Int get() = prefs.getInt("window", 7); set(v) { prefs.edit().putInt("window", v).apply() }

    init { run(false) {} }

    private fun run(save: Boolean = true, block: () -> Unit) = io.launch {
        try {
            block()
            data.value = load()
            if (save) { prefs.edit().putBoolean("dirty", true).apply(); schedule(700) }
            else if (prefs.getBoolean("dirty", false)) schedule(0)
        } catch (e: Exception) { message.value = "Could not complete. Your old data is safe." }
    }
    private fun schedule(wait: Long) { job?.cancel(); job = io.launch { delay(wait); sync() } }
    fun flush() { if (prefs.getBoolean("dirty", false)) schedule(0) }

    private fun load(): Data {
        val m = mutableListOf<Member>(); val p = mutableListOf<Payment>(); val a = mutableSetOf<Long>()
        db.rawQuery("SELECT * FROM m ORDER BY name COLLATE NOCASE", null).use { c -> while (c.moveToNext())
            m += Member(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4),
                LocalDate.parse(c.getString(5)), LocalDate.parse(c.getString(6)), c.getInt(7), c.getInt(8) == 1) }
        db.rawQuery("SELECT * FROM p ORDER BY id DESC", null).use { c -> while (c.moveToNext())
            p += Payment(c.getLong(0), c.getLong(1), c.getInt(2), c.getInt(3),
                LocalDate.parse(c.getString(4)), c.getString(5), c.getString(6)) }
        db.rawQuery("SELECT memberId FROM a WHERE date=?", arrayOf(LocalDate.now().toString()))
            .use { c -> while (c.moveToNext()) a += c.getLong(0) }
        return Data(m, p, a)
    }
    private fun values(m: Member) = ContentValues().apply {
        if (m.id > 0) put("id", m.id)
        put("name", m.name); put("phone", m.phone); put("batch", m.batch); put("plan", m.plan)
        put("joined", m.joined.toString()); put("expiry", m.expiry.toString())
        put("pending", m.pending); put("deleted", if (m.deleted) 1 else 0)
    }
    private fun values(p: Payment) = ContentValues().apply {
        if (p.id > 0) put("id", p.id)
        put("memberId", p.memberId); put("amount", p.amount); put("months", p.months)
        put("date", p.date.toString()); put("mode", p.mode); put("notes", p.notes)
    }
    private fun tx(block: () -> Unit) {
        db.beginTransaction()
        try { block(); db.setTransactionSuccessful() } finally { db.endTransaction() }
    }
    /** Saves a member and, if money was received, a payment, in one transaction. */
    fun save(m: Member, pay: Payment? = null) = run { tx {
        val id = if (m.id == 0L) db.insertOrThrow("m", null, values(m))
            else m.id.also { db.update("m", values(m), "id=?", arrayOf("$it")) }
        if (pay != null && pay.amount > 0) db.insertOrThrow("p", null, values(pay.copy(memberId = id)))
    } }
    fun attend(id: Long) = run {
        db.execSQL("INSERT OR IGNORE INTO a VALUES(?,?)", arrayOf<Any>(id, LocalDate.now().toString()))
    }

    private fun json(): String {
        val d = load(); val att = JSONArray()
        db.rawQuery("SELECT * FROM a", null).use { c -> while (c.moveToNext())
            att.put(JSONArray().put(c.getLong(0)).put(c.getString(1))) }
        fun obj(v: ContentValues) = JSONObject().also { o -> v.keySet().forEach { o.put(it, v.get(it)) } }
        return JSONObject().put("app", "SGPowerHouse").put("version", 1)
            .put("members", JSONArray(d.members.map { obj(values(it)) }))
            .put("payments", JSONArray(d.payments.map { obj(values(it)) }))
            .put("attendance", att).toString()
    }
    private fun restore(text: String) {
        val root = JSONObject(text)
        require(root.getString("app") == "SGPowerHouse")
        fun rows(key: String) = root.getJSONArray(key).let { a -> (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            ContentValues().apply { o.keys().forEach { put(it, o.getString(it)) } }
        } }
        tx {
            listOf("m", "p", "a").forEach { db.delete(it, null, null) }
            rows("members").forEach { db.insertOrThrow("m", null, it) }
            rows("payments").forEach { db.insertOrThrow("p", null, it) }
            val a = root.getJSONArray("attendance")
            for (i in 0 until a.length()) a.getJSONArray(i).let {
                db.execSQL("INSERT INTO a VALUES(?,?)", arrayOf<Any>(it.getLong(0), it.getString(1))) }
            load() // any bad date throws here and rolls everything back
        }
    }
    private fun write(uri: Uri, text: String) {
        app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
        check(read(uri) == text)
    }
    private fun read(uri: Uri) = app.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
    private fun sync() {
        val uri = prefs.getString("uri", null) ?: return
        try {
            val text = json()
            val tmp = File(app.filesDir, "backup.tmp").apply { writeText(text) }
            check(tmp.renameTo(File(app.filesDir, "backup.json")))
            write(Uri.parse(uri), text)
            prefs.edit().putBoolean("dirty", false).apply()
        } catch (e: Exception) { message.value = "Backup file not saved. Tap Backup and link a file again." }
    }
    private fun keep(uri: Uri) {
        app.contentResolver.takePersistableUriPermission(uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        prefs.edit().putString("uri", uri.toString()).apply()
    }
    fun linkNew(uri: Uri) = run { keep(uri); message.value = "Backup file linked." }
    fun openExisting(uri: Uri) = run { restore(read(uri)); keep(uri); message.value = "Data restored and file linked." }
    fun import(uri: Uri) = run { restore(read(uri)); message.value = "Data imported." }
    fun export(uri: Uri) = run(false) { write(uri, json()); message.value = "Copy saved." }
}
