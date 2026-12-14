package ru.coffeego.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.view.isVisible
import ru.coffeego.R
import ru.coffeego.data.Accounts
import ru.coffeego.data.Recipe
import ru.coffeego.databinding.ActivityMainBinding

class AccountActivity : CoffeeActivity() {
    private lateinit var binding: ActivityMainBinding
    private val ui by lazy { Widgets(this) }
    private val accounts by lazy { Accounts(this) }
    private val box get() = binding.content
    private val staff get() = intent.getBooleanExtra("staffLogin",false)
    private enum class Form(val label:Int) { LOGIN(R.string.login), REGISTER(R.string.register), RESET(R.string.reset_password) }

    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        binding=ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.nav.isVisible=false
        binding.about.isVisible=false
        binding.back.setOnClickListener { finish() }
        draw()
    }
    private fun draw() {
        box.removeAllViews()
        ui.text(box,if(staff) getString(R.string.staff_login_title) else getString(R.string.cloud_title),heading=true)
        val id=Accounts.current(this)
        if(staff || id==Accounts.GUEST) {
            ui.action(box,getString(R.string.login),true) { form(Form.LOGIN) }
            if(!staff) {
                ui.action(box,getString(R.string.register)) { form(Form.REGISTER) }
                ui.action(box,getString(R.string.forgot)) { form(Form.RESET) }
            }
            return
        }
        ui.text(box,accounts.name(id),bold=true)
        intent.getIntArrayExtra("recipe")?.let { values ->
            ui.action(box,getString(R.string.save_this_recipe),true) {
                accounts.save(id,Recipe(values[0],values[1],values[2],values[3]))
                intent.removeExtra("recipe"); draw()
            }
        }
        val recipes=accounts.recipes(id)
        if(recipes.isEmpty()) ui.text(box,getString(R.string.recipe_hint))
        for(r in recipes) {
            val card=ui.group(box,card=true)
            val parts=listOf(R.array.names to r.drink,R.array.sizes to r.size,R.array.milks to r.milk,R.array.syrups to r.syrup)
            ui.text(card,parts.joinToString(" · ") { (key,i)->resources.getStringArray(key)[i] },bold=true)
            ui.action(card,getString(R.string.use_recipe)) {
                setResult(RESULT_OK,Intent().putExtra("recipe",intArrayOf(r.drink,r.size,r.milk,r.syrup))); finish()
            }
            ui.action(card,getString(R.string.delete_recipe)) { accounts.remove(id,r); draw() }
        }
        ui.action(box,getString(R.string.logout)) { Accounts.select(this,Accounts.GUEST); draw() }
    }
    // открывает форму входа, регистрации или сброса пароля
    private fun form(mode:Form) {
        val dialogTheme = if (resources.getBoolean(R.bool.light_bars)) {
            android.R.style.Theme_Material_Light_Dialog_Alert
        } else {
            android.R.style.Theme_Material_Dialog_Alert
        }
        val builder = AlertDialog.Builder(this, dialogTheme)
        val fields = LinearLayout(builder.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0)
            setBackgroundColor(getColor(R.color.surface))
        }
        // создаёт одно поле ввода внутри формы
        fun field(label: String, variation: Int) = EditText(builder.context).apply {
            hint = label
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or variation
            setTextColor(getColor(R.color.ink))
            setHintTextColor(getColor(R.color.muted))
            fields.addView(this)
        }
        val login=field(getString(R.string.username),InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        val code=if(mode==Form.RESET) field(getString(R.string.recovery_code),0) else null
        val password=field(if(mode==Form.RESET) getString(R.string.new_password) else getString(R.string.password),InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val dialog=builder.setTitle(mode.label).setView(fields).setNegativeButton(getString(R.string.dismiss),null)
            .setPositiveButton(mode.label,null).create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name=login.text.toString().trim()
            val secret=password.text.toString()
            if(name.isBlank() || name.length>64) { login.error=getString(R.string.invalid_login); return@setOnClickListener }
            if(secret.isBlank() || (mode!=Form.LOGIN && secret.length<6)) {
                password.error=getString(R.string.invalid_password); return@setOnClickListener
            }
            when {
                staff -> {
                    if(!accounts.staff(name,secret)) { password.error=getString(R.string.wrong_staff); return@setOnClickListener }
                    setResult(RESULT_OK); dialog.dismiss(); finish(); return@setOnClickListener
                }
                mode==Form.REGISTER -> {
                    if(name.equals("barista",true)) { login.error=getString(R.string.login_taken); return@setOnClickListener }
                    val result=try { accounts.register(name,secret) } catch(e:android.database.sqlite.SQLiteConstraintException) {
                        login.error=getString(R.string.login_taken); return@setOnClickListener
                    }
                    Accounts.select(this,result.first)
                    AlertDialog.Builder(this, dialogTheme).setTitle(getString(R.string.recovery_code)).setMessage(getString(R.string.save_code,result.second))
                        .setPositiveButton(getString(R.string.done),null).show()
                }
                mode==Form.RESET -> {
                    if(!accounts.reset(name,code?.text.toString(),secret)) { code?.error=getString(R.string.wrong_code); return@setOnClickListener }
                    Toast.makeText(this,getString(R.string.password_changed),Toast.LENGTH_SHORT).show()
                }
                else -> {
                    val id=accounts.authenticate(name,secret)
                    if(id==null) { password.error=getString(R.string.wrong_credentials); return@setOnClickListener }
                    Accounts.select(this,id)
                }
            }
            dialog.dismiss(); draw()
        }
    }
    // закрывает базу аккаунтов при выходе с экрана
    override fun onDestroy() { accounts.close(); super.onDestroy() }
}
