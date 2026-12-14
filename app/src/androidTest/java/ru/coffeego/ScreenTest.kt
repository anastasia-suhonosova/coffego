package ru.coffeego

import ru.coffeego.data.Accounts


import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import ru.coffeego.ui.MainActivity
import java.io.File

/** Проверяет переходы по настоящим кнопкам и сохраняет экраны в кэш тестового устройства. */
@RunWith(AndroidJUnit4::class)
class ScreenTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun descendants(v: View): Sequence<View> = sequence {
        yield(v)
        if(v is ViewGroup) for(i in 0 until v.childCount) yieldAll(descendants(v.getChildAt(i)))
    }
    @Test fun orderFromMenuToPickup() {
        val ctx=instrumentation.targetContext
        val args=InstrumentationRegistry.getArguments()
        val buyer="test-"+java.util.UUID.randomUUID().toString().take(8)
        val password="coffee123"
        val staffPassword=args.getString("staffPassword") ?: org.junit.Assume.assumeTrue(false).let { return }
        Accounts(ctx).use { accounts ->
            val account=accounts.register(buyer,password)
            assertEquals(account.first,accounts.authenticate(buyer,password))
            assertFalse(accounts.staff(buyer,password))
            Accounts.select(ctx,account.first)
        }
        ctx.getSharedPreferences("settings",0).edit().clear().commit()
        var scenario=ActivityScenario.launch(MainActivity::class.java)
        fun foreground(work:(android.app.Activity)->Unit) {
            instrumentation.runOnMainSync {
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).lastOrNull()?.let(work)
            }
        }
        fun visible(label:String):Boolean {
            var found=false
            foreground { a -> found=descendants(a.window.decorView).filterIsInstance<TextView>().any { it.isShown && it.text.toString()==label } }
            return found
        }
        fun waitFor(label:String) {
            val end=android.os.SystemClock.elapsedRealtime()+30000
            while(!visible(label) && android.os.SystemClock.elapsedRealtime()<end) android.os.SystemClock.sleep(120)
            assertTrue("На экране ожидается: $label",visible(label))
        }
        fun tap(label: String) {
            waitFor(label)
            foreground { activity ->
                val views=descendants(activity.window.decorView)
                val target=views.filterIsInstance<TextView>().first { it.text.toString()==label && it.isClickable && it.isShown }
                target.performClick()
            }
            instrumentation.waitForIdleSync()
        }
        fun shot(name: String) {
            instrumentation.waitForIdleSync()
            android.os.SystemClock.sleep(350)
            val dir=File(ctx.cacheDir,"screens").apply { mkdirs() }
            lateinit var bitmap: Bitmap
            foreground { activity ->
                val root = activity.findViewById<View>(android.R.id.content)
                bitmap = Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
                root.draw(android.graphics.Canvas(bitmap))
            }
            File(dir,"$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            bitmap.recycle()
        }
        try {
            shot("welcome")
            tap("Покупатель"); shot("menu")
            tap("от 190 ₽"); tap("M · 350 мл"); tap("Овсяное"); tap("Добавить в избранное"); shot("drink")
            tap("В корзину · 265 ₽"); tap("+")
            tap("Списать баллы"); shot("cart"); tap("Оформить заказ"); waitFor("Отменить заказ"); shot("accepted")
            // Подменяем только системный выбор пути. Чек записывает настоящий обработчик приложения.
            val output = File(ctx.cacheDir,"exported-receipt.txt")
            val result = android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_OK,
                android.content.Intent().setData(android.net.Uri.fromFile(output)))
            val picker = instrumentation.addMonitor(android.content.IntentFilter(android.content.Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(android.content.Intent.CATEGORY_OPENABLE); addDataType("text/plain")
            },result,true)
            try {
                tap("Сохранить чек в файл")
                instrumentation.waitForIdleSync()
                assertEquals(1,picker.hits)
                val receipt = output.readText()
                assertTrue(receipt.contains("Капучино"))
                assertTrue(receipt.contains("К оплате · 190 ₽"))
            } finally { instrumentation.removeMonitor(picker); output.delete() }
            assertFalse(visible("Режим бариста"))
            tap("Профиль"); assertFalse(visible("Режим бариста"))
            scenario.close(); scenario=ActivityScenario.launch(MainActivity::class.java)
            tap("Сотрудник кофейни")
            tap("Войти как сотрудник"); tap("Войти")
            onView(withHint("Логин")).perform(replaceText(buyer))
            onView(withHint("Пароль")).perform(replaceText(password),closeSoftKeyboard())
            onView(withId(android.R.id.button1)).perform(click())
            onView(withHint("Пароль")).check(androidx.test.espresso.assertion.ViewAssertions.matches(hasErrorText("Неверный логин или пароль сотрудника")))
            onView(withHint("Логин")).perform(replaceText("barista"))
            onView(withHint("Пароль")).perform(replaceText(staffPassword),closeSoftKeyboard())
            onView(withId(android.R.id.button1)).perform(click())
            tap("Начать готовить"); waitFor("Отметить готовым"); shot("queue")
            tap("Отметить готовым"); waitFor(ctx.getString(R.string.ready))
            tap("Завершить смену"); tap("Покупатель")
            tap("Профиль"); tap("Мои заказы"); tap("Статус заказа"); waitFor("Я забрала заказ"); shot("ready")
            tap("Я забрала заказ"); waitFor("Заказ получен"); tap("Профиль"); tap("Бонусная карта"); shot("card")
            scenario.onActivity { a ->
                assertTrue(descendants(a.window.decorView).filterIsInstance<TextView>().any { it.text.toString()=="9 баллов" })
            }
            tap("Профиль"); tap("Мои заказы"); tap("Повторить в корзину")
            scenario.onActivity { a ->
                val labels=descendants(a.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }.toList()
                assertTrue(labels.contains("К оплате · 530 ₽"))
                assertTrue(labels.contains("2 шт."))
            }
            tap("Профиль")
            tap("Тёмная тема")
            instrumentation.waitForIdleSync()
            tap("Меню")
            shot("night")
            scenario.onActivity { a ->
                val mask=android.content.res.Configuration.UI_MODE_NIGHT_MASK
                assertEquals(android.content.res.Configuration.UI_MODE_NIGHT_YES,a.resources.configuration.uiMode and mask)
                a.requestedOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            instrumentation.waitForIdleSync()
            android.os.SystemClock.sleep(900)
            scenario.onActivity { a ->
                assertTrue(a.resources.configuration.screenWidthDp > a.resources.configuration.screenHeightDp)
                assertTrue(descendants(a.window.decorView).filterIsInstance<TextView>().any { it.text.toString()=="Что приготовим?" })
            }
        } finally { scenario.close(); Accounts.select(ctx,Accounts.GUEST) }
    }
}