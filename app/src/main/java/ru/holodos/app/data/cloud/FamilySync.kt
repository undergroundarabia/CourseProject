package ru.holodos.app.data.cloud

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import ru.holodos.app.HolodOSApplication
import ru.holodos.app.data.HolodRepository
import ru.holodos.app.data.local.*
import ru.holodos.app.domain.*
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class FamilyApi(private val app: HolodOSApplication, private val cloud: Boolean) {
    private val config = app.supabaseConfig
    val host = if (cloud) config.normalizedUrl else "http://127.0.0.1:8765"
    private var token = ""

    suspend fun login(email: String, password: String, name: String, register: Boolean) {
        val fields = JSONObject().put("email", email.trim()).put("password", password)
        token = if (cloud) {
            if (register) {
                val response = post("/auth/v1/signup", fields.put("data", JSONObject().put("display_name", name)))
                check(response.has("access_token")) { "Подтвердите почту и войдите в аккаунт" }
                response.getString("access_token")
            } else app.supabaseAuth.signIn(email, password).accessToken
        } else post(if (register) "/signup" else "/login", fields.put("name", name)).getString("token")
    }

    suspend fun call(op: String, p: JSONObject = JSONObject()): JSONObject =
        if (cloud && op == "logout") post("/auth/v1/logout", JSONObject())
        else if (cloud) post("/rest/v1/rpc/holodos_sync", JSONObject().put("op",op).put("p",p))
        else post("/$op",p)

    private suspend fun post(path: String, body: JSONObject) = withContext(Dispatchers.IO) {
        val conn = URL(host + path).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 5000
            conn.readTimeout = 10000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type","application/json")
            if (cloud) conn.setRequestProperty("apikey", config.publishableKey)
            if (token.isNotEmpty()) conn.setRequestProperty("Authorization","Bearer $token")
            conn.outputStream.bufferedWriter().use { it.write(body.toString()) }
            val ok = conn.responseCode in 200..299
            val stream = if (ok) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = JSONObject(text.ifBlank { "{}" })
            check(ok) { json.optString("error",json.optString("message",json.optString("msg","Ошибка входа"))) }
            json
        } finally { conn.disconnect() }
    }
}

private fun hash(text: String) = MessageDigest.getInstance("SHA-256")
    .digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

class FamilySync(app: HolodOSApplication, val api: FamilyApi, initial: JSONObject) {
    val name = initial.getString("name")
    private val uid = initial.getString("uid")
    private val family = initial.getString("family")
    val key = "family-" + hash(api.host + family + uid)
    val db = Room.databaseBuilder(app, HolodDatabase::class.java, "$key.db").build()
    private val meta = app.getSharedPreferences(key, Context.MODE_PRIVATE)
    val repo = HolodRepository(db, app.provider(), sync = this)
    val status = MutableStateFlow("Подключение…")
    val conflict = MutableStateFlow(false)
    private val lock = Mutex()
    private var members = ""
    lateinit var profile: DemoUser
    private val projections = mapOf(
        "pantry" to "SELECT id,productId,quantity,expiresEpochDay,addedBy,createdAt FROM pantry_batches ORDER BY id",
        "shopping" to "SELECT productId,quantity,checked FROM shopping_items ORDER BY productId",
        "history" to "SELECT actor,action,details,createdAt FROM history ORDER BY id"
    )

    private fun snapshot(): JSONObject {
        val data = JSONObject()
        for ((key, sql) in projections) {
            val rows = JSONArray()
            db.openHelper.writableDatabase.query(sql).use { cur ->
                while (cur.moveToNext()) {
                    val row = JSONArray()
                    for (i in 0 until cur.columnCount) when (cur.getType(i)) {
                        1 -> row.put(cur.getLong(i))
                        2 -> row.put(cur.getDouble(i))
                        else -> row.put(cur.getString(i))
                    }
                    rows.put(row)
                }
            }
            data.put(key, rows)
        }
        return data
    }

    private suspend fun updateMembers(r: JSONObject) {
        val rows = r.getJSONArray("members")
        if (members == rows.toString()) return
        val dao = db.holodDao()
        db.withTransaction {
            db.openHelper.writableDatabase.execSQL("DELETE FROM family_members")
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val id = row.getString("id")
                val role = FamilyRole.valueOf(row.getString("role").uppercase())
                val user = DemoUser(id,row.getString("name"),AppRole.USER,role,if (role==FamilyRole.OWNER) "👑" else "🙂")
                dao.ensureUsers(listOf(UserEntity(id,user.name,"USER",user.emoji)))
                dao.upsertFamilyMember(FamilyMemberEntity(userId=id,familyRole=role.name,joinedAt=i.toLong()))
                if (id == uid) profile = user
            }
        }
        members = rows.toString()
    }

    private suspend fun restore(data: JSONObject): String {
        val dao = db.holodDao()
        for (table in listOf("pantry_batches","shopping_items","history"))
            db.openHelper.writableDatabase.execSQL("DELETE FROM $table")
        for (k in projections.keys) {
            val rows = data.getJSONArray(k)
            for (i in 0 until rows.length()) {
                val a = rows.getJSONArray(i)
                when (k) {
                    "pantry" -> dao.upsertBatch(PantryBatchEntity(a.getString(0),a.getLong(1),a.getDouble(2),
                        a.getLong(3),a.getString(4),createdAt=a.getLong(5)))
                    "shopping" -> dao.upsertShopping(ShoppingItemEntity(productId=a.getLong(0),
                        quantity=a.getDouble(1),checked=a.getInt(2)!=0))
                    "history" -> dao.insertHistory(HistoryEntity(actor=a.getString(0),action=a.getString(1),
                        details=a.getString(2),createdAt=a.getLong(3)))
                }
            }
        }
        return hash(snapshot().toString())
    }

    suspend fun connect(initial: JSONObject) {
        repo.seedIfNeeded()
        updateMembers(initial)
        sync(initial=initial)
    }

    // A competing edit must never silently replace the other device's data.
    suspend fun sync(discard: Boolean = false, initial: JSONObject? = null) = lock.withLock {
        val local = db.withTransaction { snapshot() }
        val stamp = hash(local.toString())
        val rev = meta.getLong("rev",-1)
        val changed = rev >= 0 && stamp != meta.getString("stamp",null)
        val push = changed && !discard
        val result = if (push) api.call("save", JSONObject().put("data",local).put("rev",rev))
            else initial ?: api.call("load")
        if (result.optBoolean("conflict")) {
            conflict.value = true
            status.value = "Конфликт версий"
            return@withLock
        }
        check(result.getString("family") == family && result.getString("uid")==uid)
        updateMembers(result)
        val remote = result.getLong("rev")
        val saved = if (!push && (discard || rev != remote)) {
            db.withTransaction {
                if (hash(snapshot().toString()) != stamp) null else restore(result.getJSONObject("data"))
            } ?: return@withLock
        } else stamp
        if (rev != remote || discard) {
            check(withContext(Dispatchers.IO) { meta.edit().putString("stamp",saved).putLong("rev",remote).commit() })
        }
        conflict.value = false
        status.value = "Синхронизировано"
    }
}
