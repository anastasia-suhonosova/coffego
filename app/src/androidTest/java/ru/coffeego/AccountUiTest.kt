package ru.coffeego

import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import ru.coffeego.data.Accounts
import ru.coffeego.ui.AccountActivity
import java.util.UUID

class AccountUiTest {
    @Test fun registerAndRecoverOffline() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val name="buyer-"+UUID.randomUUID().toString().take(8)
        Accounts.select(ctx,Accounts.GUEST)
        val scenario=ActivityScenario.launch(AccountActivity::class.java)
        try {
            onView(withText("Создать аккаунт")).perform(click())
            onView(withHint("Логин")).perform(replaceText(name))
            onView(withHint("Пароль")).perform(replaceText("coffee123"),closeSoftKeyboard())
            onView(withId(android.R.id.button1)).perform(click())
            var recovery=""
            onView(withId(android.R.id.message)).check { view,_ ->
                recovery=(view as TextView).text.toString().substringAfterLast("\n").trim()
            }
            onView(withText("Готово")).perform(click())
            onView(withText(name)).check(matches(isDisplayed()))
            onView(withText("Выйти из аккаунта")).perform(click())
            onView(withText("Забыли пароль?")).perform(click())
            onView(withHint("Логин")).perform(replaceText(name))
            onView(withHint("Код восстановления")).perform(replaceText(recovery))
            onView(withHint("Новый пароль")).perform(replaceText("newCoffee456"),closeSoftKeyboard())
            onView(withId(android.R.id.button1)).perform(click())
            Accounts(ctx).use { accounts ->
                assertNull(accounts.authenticate(name,"coffee123"))
                assertNotNull(accounts.authenticate(name,"newCoffee456"))
            }
        } finally { scenario.close(); Accounts.select(ctx,Accounts.GUEST) }
    }
}
