package ru.coffeego.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import ru.coffeego.domain.Receipt
import java.util.UUID
import ru.coffeego.R

data class MenuDrink(val id:Int,val title:String,val price:Int,val favorite:Boolean)
data class Recipe(val drink: Int, val size: Int, val milk: Int, val syrup: Int)
data class Line(val id: Long, val recipe: Recipe, val qty: Int, val price: Int)
data class Order(val id: Long, val status: Int, val paid: Int, val spent: Int, val bonus: Int, val ticket: String,val token:String="")
class CoffeeDb(private val context: Context, name: String = "coffee.db") : SQLiteOpenHelper(context, name, null, 2), java.io.Closeable {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE menu(id INTEGER PRIMARY KEY, price INTEGER, favorite INTEGER DEFAULT 0)")
        listOf(190,210,240,160).forEachIndexed { id, price -> db.execSQL("INSERT INTO menu(id,price) VALUES(?,?)", arrayOf(id,price)) }
        db.execSQL("CREATE TABLE cart(id INTEGER PRIMARY KEY, drink INTEGER,size INTEGER,milk INTEGER,syrup INTEGER,qty INTEGER,price INTEGER)")
        db.execSQL("CREATE TABLE wallet(balance INTEGER, earned INTEGER)")
        db.execSQL("INSERT INTO wallet VALUES(340,340)")
        db.execSQL("CREATE TABLE orders(id INTEGER PRIMARY KEY AUTOINCREMENT, status INTEGER, paid INTEGER, spent INTEGER, bonus INTEGER, ticket TEXT, token TEXT UNIQUE)")
        createOrderLines(db)
    }
    private fun createOrderLines(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE order_lines(id INTEGER PRIMARY KEY, orderId INTEGER, drink INTEGER, size INTEGER, milk INTEGER, syrup INTEGER, qty INTEGER, price INTEGER)")
        db.execSQL("CREATE INDEX lines_of_order ON order_lines(orderId)")
    }
    //восстановление состава из старых чеков
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if(oldVersion < 2) {
            createOrderLines(db)
            val resources=context.resources
            val lookup=mutableMapOf<String,Recipe>()
            val names=resources.getStringArray(R.array.names)
            val sizes=resources.getStringArray(R.array.sizes)
            val milks=resources.getStringArray(R.array.milks)
            val syrups=resources.getStringArray(R.array.syrups)
            for(d in names.indices) for(s in sizes.indices) for(m in milks.indices) for(y in syrups.indices)
                lookup[listOf(names[d],sizes[s],milks[m],syrups[y]).joinToString(" · ")]=Recipe(d,s,m,y)
            db.rawQuery("SELECT id,ticket FROM orders",null).use { c ->
                while(c.moveToNext()) {
                    val lines=c.getString(1).lines()
                    val decoded=lines.mapNotNull { line ->
                        val r=lookup[line.substringBeforeLast(" · ")] ?: return@mapNotNull null
                        val qty=line.substringAfterLast(" · ").removeSuffix(" шт.").toIntOrNull() ?: return@mapNotNull null
                        if(qty in 1..99) r to qty else null
                    }
                    if(decoded.size==lines.size) for((r,qty) in decoded)
                        db.execSQL("INSERT INTO order_lines(orderId,drink,size,milk,syrup,qty) VALUES(?,?,?,?,?,?)",
                            arrayOf(c.getLong(0),r.drink,r.size,r.milk,r.syrup,qty))
                }
            }
        }
    }
    //можно ли повторить заказ
    fun canRepeat(id:Long) = number("SELECT EXISTS(SELECT 1 FROM order_lines WHERE orderId=$id)")!=0
    // добавляет прошлые в корзину
    fun repeatOrder(id:Long) = writableDatabase.transaction {
        // цены из текущего меню. содержимое открытой корзины сохраняется
        rawQuery("SELECT drink,size,milk,syrup,qty FROM order_lines WHERE orderId=? ORDER BY id",arrayOf(id.toString())).use { c ->
            while(c.moveToNext()) {
                val r=Recipe(c.getInt(0),c.getInt(1),c.getInt(2),c.getInt(3))
                execSQL("INSERT INTO cart(drink,size,milk,syrup,qty,price) VALUES(?,?,?,?,?,?)",
                    arrayOf(r.drink,r.size,r.milk,r.syrup,c.getInt(4),Receipt.price(price(r.drink),r.size,r.milk,r.syrup)))
            }
        }
    }
    private fun number(sql: String): Int = readableDatabase.rawQuery(sql,null).use { it.moveToFirst(); it.getInt(0) }
    val balance get() = number("SELECT balance FROM wallet")
    val earned get() = number("SELECT earned FROM wallet")
    fun menu(names:Array<String>):List<MenuDrink> = readableDatabase.rawQuery("SELECT id,price,favorite FROM menu ORDER BY id",null).use { c ->
        buildList { while(c.moveToNext()) {
            val id=c.getInt(0)
            add(MenuDrink(id,names[id],c.getInt(1),c.getInt(2)==1))
        } }
    }
    fun price(id: Int) = number("SELECT price FROM menu WHERE id=${id.toInt()}")
    fun favorite(id: Int) = number("SELECT favorite FROM menu WHERE id=$id") == 1
    //ставит или снимет сердечко
    fun star(id: Int) = writableDatabase.execSQL("UPDATE menu SET favorite=1-favorite WHERE id=?",arrayOf(id))
    fun cart(): List<Line> = readableDatabase.rawQuery("SELECT * FROM cart ORDER BY id",null).use { c ->
        buildList { while(c.moveToNext()) add(Line(c.getLong(0),Recipe(c.getInt(1),c.getInt(2),c.getInt(3),c.getInt(4)),c.getInt(5),c.getInt(6))) }
    }
    fun save(recipe: Recipe, editing: Long = 0) = writableDatabase.transaction {
        val unit = Receipt.price(price(recipe.drink),recipe.size,recipe.milk,recipe.syrup)
        val fields = ContentValues().apply {
            put("drink",recipe.drink); put("size",recipe.size); put("milk",recipe.milk); put("syrup",recipe.syrup); put("price",unit)
        }
        if (editing != 0L) update("cart",fields,"id=?",arrayOf(editing.toString()))
        else {
            val same = cart().firstOrNull { it.recipe == recipe && it.price == unit && it.qty < 99 }
            if (same == null) { fields.put("qty",1); insertOrThrow("cart",null,fields) }
            else execSQL("UPDATE cart SET qty=qty+1 WHERE id=?",arrayOf(same.id))
        }
        Unit
    }
    fun quantity(line: Line, delta: Int) {
        val qty = (line.qty + delta).coerceIn(0,99)
        if(qty == 0) writableDatabase.delete("cart","id=?",arrayOf(line.id.toString()))
        else writableDatabase.execSQL("UPDATE cart SET qty=? WHERE id=?",arrayOf(qty,line.id))
    }
    //поиск активного заказа
    fun latestActive(): Order? = readableDatabase.rawQuery("SELECT id,status,paid,spent,bonus,ticket,token FROM orders WHERE status IN (0,1,2) ORDER BY (status=2) DESC,id DESC LIMIT 1",null).use { c ->
        if(c.moveToFirst()) readOrder(c) else null
    }
    private fun readOrder(c:android.database.Cursor) = Order(c.getLong(0),c.getInt(1),c.getInt(2),c.getInt(3),c.getInt(4),c.getString(5),c.getString(6))
    fun orders(): List<Order> = readableDatabase.rawQuery("SELECT id,status,paid,spent,bonus,ticket,token FROM orders ORDER BY id DESC",null).use { c ->
        buildList { while(c.moveToNext()) add(readOrder(c)) }
    }
    fun checkout(redeem: Boolean, ticket: String): Long = writableDatabase.transaction {
        val lines = cart()
        require(lines.isNotEmpty())
        val total = lines.sumOf { it.qty * it.price }
        val spent = Receipt.used(total,balance,redeem)
        val paid = total-spent
        val values = ContentValues().apply {
            put("status",0); put("paid",paid); put("spent",spent); put("bonus",Receipt.reward(paid,earned))
            put("ticket",ticket); put("token",UUID.randomUUID().toString())
        }
        val id = insertOrThrow("orders",null,values)
        execSQL("INSERT INTO order_lines(orderId,drink,size,milk,syrup,qty,price) SELECT ?,drink,size,milk,syrup,qty,price FROM cart ORDER BY id",arrayOf(id))
        execSQL("UPDATE wallet SET balance=balance-?",arrayOf(spent))
        delete("cart",null,null)
        id
    }
    //меняет статус
    fun transition(id: Long, target: Int): Boolean = writableDatabase.transaction {
        val order = orders().firstOrNull { it.id == id } ?: return@transaction false
        if (!(order.status in 0..2 && target == order.status+1 || order.status == 0 && target == 4)) return@transaction false
        execSQL("UPDATE orders SET status=? WHERE id=?",arrayOf(target,id))
        if(target==3) execSQL("UPDATE wallet SET balance=balance+?,earned=earned+?",arrayOf(order.bonus,order.bonus))
        if(target==4) execSQL("UPDATE wallet SET balance=balance+?",arrayOf(order.spent))
        true
    }
}
