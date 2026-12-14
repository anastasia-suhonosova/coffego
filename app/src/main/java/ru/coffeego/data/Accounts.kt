package ru.coffeego.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class Accounts(context: Context) : SQLiteOpenHelper(context, "local-accounts.db", null, 1), java.io.Closeable {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE buyers(id TEXT PRIMARY KEY, login TEXT UNIQUE, salt TEXT, password TEXT, recovery TEXT)")
        db.execSQL("CREATE TABLE recipes(owner TEXT, drink INTEGER, size INTEGER, milk INTEGER, syrup INTEGER, PRIMARY KEY(owner,drink,size,milk,syrup))")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    // убирает пробелы по краям и приводит логин к нижнему регистру
    private fun loginKey(login: String) = login.trim().lowercase(Locale.ROOT)
    // создаёт случайную добавку для хеширования пароля
    private fun salt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
    // вычисляет хеш пароля или кода восстановления
    private fun hash(secret: String, salt: String): String {
        val key = PBEKeySpec(secret.toCharArray(), Base64.decode(salt, Base64.NO_WRAP), 120000, 256)
        return try {
            Base64.encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).encoded, Base64.NO_WRAP)
        } finally { key.clearPassword() }
    }
    // сравнивает вычисленный хеш с сохранённым
    private fun matches(secret: String, salt: String, expected: String) =
        MessageDigest.isEqual(hash(secret, salt).toByteArray(), expected.toByteArray())

    //создаёт покупателя и выдаёт код восстановления
    fun register(login: String, password: String): Pair<String,String> {
        val id = UUID.randomUUID().toString()
        val recovery = UUID.randomUUID().toString().replace("-", "").take(16)
        val salt = salt()
        writableDatabase.execSQL("INSERT INTO buyers VALUES(?,?,?,?,?)",
            arrayOf(id, loginKey(login), salt, hash(password,salt), hash(recovery,salt)))
        return id to recovery
    }
    fun authenticate(login: String, password: String): String? =
        readableDatabase.rawQuery("SELECT id,salt,password FROM buyers WHERE login=?",arrayOf(loginKey(login))).use {
            if (it.moveToFirst() && matches(password,it.getString(1),it.getString(2))) it.getString(0) else null
        }
    // меняет пароль по коду восстановления
    fun reset(login: String, code: String, password: String): Boolean {
        return readableDatabase.rawQuery("SELECT id,salt,recovery FROM buyers WHERE login=?",arrayOf(loginKey(login))).use {
            if (!it.moveToFirst() || !matches(code.trim(),it.getString(1),it.getString(2))) return false
            writableDatabase.execSQL("UPDATE buyers SET password=? WHERE id=?",arrayOf(hash(password,it.getString(1)),it.getString(0)))
            true
        }
    }
    // проверяет логин и пароль баристы
    fun staff(login: String, password: String) = loginKey(login) == "barista" && matches(password, "cHJDs4lbl0HgREUFNvCRMg==", "pxWB+mdl/prRpu0WhEwe9uMhIpRplsy38k43SozZ9Mw=")
    fun ids(): List<String> = readableDatabase.rawQuery("SELECT id FROM buyers",null).use {
        buildList { while (it.moveToNext()) add(it.getString(0)) }
    }
    fun name(id: String): String = readableDatabase.rawQuery("SELECT login FROM buyers WHERE id=?",arrayOf(id)).use {
        if (it.moveToFirst()) it.getString(0) else ""
    }
    fun recipes(id: String): List<Recipe> = readableDatabase.rawQuery("SELECT drink,size,milk,syrup FROM recipes WHERE owner=? ORDER BY rowid",arrayOf(id)).use {
        buildList { while (it.moveToNext()) add(Recipe(it.getInt(0),it.getInt(1),it.getInt(2),it.getInt(3))) }
    }
    // сохраняет рецепт в аккаунте
    fun save(id: String, r: Recipe) = writableDatabase.execSQL("INSERT OR IGNORE INTO recipes VALUES(?,?,?,?,?)",arrayOf(id,r.drink,r.size,r.milk,r.syrup))
    fun remove(id: String, r: Recipe) = writableDatabase.execSQL("DELETE FROM recipes WHERE owner=? AND drink=? AND size=? AND milk=? AND syrup=?",arrayOf(id,r.drink,r.size,r.milk,r.syrup))

    companion object {
        const val GUEST = "guest"
        // возвращает текущего покупателя
        fun current(ctx: Context) = ctx.getSharedPreferences("offline-login",0).getString("buyer",GUEST) ?: GUEST
        // запоминает, какой аккаунт выбран
        fun select(ctx: Context, id: String) = ctx.getSharedPreferences("offline-login",0).edit().putString("buyer",id).apply()
        // возвращает имя файла базы этого покупателя
        fun database(id: String) = "local-coffee-$id.db"
    }
}
