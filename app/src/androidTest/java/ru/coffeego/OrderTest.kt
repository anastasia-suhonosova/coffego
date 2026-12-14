package ru.coffeego

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import ru.coffeego.data.*
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OrderTest {
    @Test fun orderLifecycleAndRefund() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val file=UUID.randomUUID().toString()
        try {
            CoffeeDb(ctx,file).use { db ->
                val recipe=Recipe(0,0,0,0)
                db.save(recipe); db.save(recipe)
                assertEquals(2,db.cart().single().qty)
                val first=db.checkout(true,"Капучино × 2")
                assertEquals(0,db.balance)
                assertTrue(db.transition(first,4))
                assertFalse(db.transition(first,4))
                assertEquals(340,db.balance)
                db.save(recipe)
                val id=db.checkout(false,"Капучино")
                assertFalse(db.transition(id,3))
                assertTrue(db.transition(id,1))
                assertFalse(db.transition(id,4))
                assertTrue(db.transition(id,2))
                assertTrue(db.transition(id,3))
                assertFalse(db.transition(id,3))
            }
            CoffeeDb(ctx,file).use { db ->
                assertEquals(349,db.balance)
                assertTrue(db.cart().isEmpty())
                assertEquals(3,db.orders().first().status)
            }
        } finally { ctx.deleteDatabase(file) }
    }
}
