package ru.coffeego

import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import ru.coffeego.data.*
import java.util.UUID

class UpgradeTest {
    @Test fun archivedRecipesSurviveUpgradeAndUseCurrentPrices() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val name=UUID.randomUUID().toString()
        try {
            // реальный формат базы и чека, который создавало приложение 1.1.
            ctx.openOrCreateDatabase(name,0,null).use { db ->
                db.execSQL("CREATE TABLE menu(id INTEGER PRIMARY KEY, price INTEGER, favorite INTEGER)")
                db.execSQL("INSERT INTO menu VALUES(0,200,1)")
                db.execSQL("CREATE TABLE cart(id INTEGER PRIMARY KEY, drink INTEGER,size INTEGER,milk INTEGER,syrup INTEGER,qty INTEGER,price INTEGER)")
                db.execSQL("CREATE TABLE orders(id INTEGER PRIMARY KEY, status INTEGER, paid INTEGER, spent INTEGER, bonus INTEGER, ticket TEXT, token TEXT, synced INTEGER)")
                db.execSQL("INSERT INTO orders VALUES(1,3,190,340,9,?, 'old',1)",arrayOf("Капучино · M · 350 мл · Овсяное · Без сиропа · 2 шт."))
                db.execSQL("CREATE TABLE wallet(balance INTEGER, earned INTEGER)")
                db.execSQL("INSERT INTO wallet VALUES(9,349)")
                db.version=1
            }
            CoffeeDb(ctx,name).use { db ->
                db.save(Recipe(0,0,0,0))
                assertTrue(db.canRepeat(1)); db.repeatOrder(1)
                val lines=db.cart()
                assertEquals(2,lines.size); assertEquals(200,lines.first().price)
                assertEquals(2,lines.last().qty); assertEquals(275,lines.last().price)
                assertEquals(9,db.balance); assertEquals(190,db.orders().single().paid)
            }
        } finally { ctx.deleteDatabase(name) }
    }
}
