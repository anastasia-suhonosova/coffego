package ru.coffeego.ui

import android.app.*
import android.content.*
import android.content.res.Configuration
import android.os.Bundle
import android.widget.*
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import ru.coffeego.R
import ru.coffeego.data.*
import ru.coffeego.domain.Receipt
import ru.coffeego.databinding.ActivityMainBinding
import java.util.concurrent.Executors

class MainActivity : CoffeeActivity() {
    private var _binding: ActivityMainBinding? = null
    private val binding get() = requireNotNull(_binding)
    private lateinit var db: CoffeeDb
    private var partition = Accounts.GUEST
    private fun login() = startActivity(Intent(this, AccountActivity::class.java))

    override fun onStart() {
        super.onStart()
        val next = Accounts.current(this)
        if (next != partition) {
            db.close()
            partition = next
            db = CoffeeDb(this, Accounts.database(next))
            active = 0
            editing = 0
            redeem = false
            catalogController.reset()
            val landing = if (page == "welcome") "welcome" else "menu"
            pages.clear()
            pages.add(landing)
        }
        draw()
    }
    private val ui by lazy { Widgets(this) }
    private val prefs by lazy { getSharedPreferences("settings",MODE_PRIVATE) }
    private val content get() = binding.content
    private val pages = arrayListOf<String>()
    private val page get() = pages.last()
    private var recipe = Recipe(0,0,0,0)
    private var editing = 0L
    private var active = 0L
    private val catalogController by lazy { MenuController({ db.menu(names) },{ db.star(it) }) }
    private var redeem = false
    private val names get() = resources.getStringArray(R.array.names)
    private fun arr(key: Int) = resources.getStringArray(key)
    private fun s(key: Int,vararg args: Any) = if(args.isEmpty()) getString(key) else getString(key,*args)
    private fun note(key: Int) = Toast.makeText(this,key,Toast.LENGTH_SHORT).show()
    private fun title(key: Int) = ui.text(content,s(key),heading=true)
    private fun action(key: Int,primary: Boolean=false,work: ()->Unit) = ui.action(content,s(key),primary,work)
    private fun tier() = arr(R.array.tiers)[when(Receipt.rate(db.earned)){ 10->2; 5->1; else->0 }]
    private val statusTitles = intArrayOf(R.string.accepted,R.string.making,R.string.ready,R.string.picked,R.string.cancelled)
    private val statusHints = intArrayOf(R.string.accepted_hint,R.string.making_hint,R.string.ready_hint,R.string.picked_hint,R.string.cancelled_hint)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        _binding=ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        partition=Accounts.current(this)
        db=CoffeeDb(this,Accounts.database(partition))
        val restore=savedInstanceState?.takeIf { it.getString("partition")==partition }
        pages.addAll(restore?.getStringArrayList("pages")?.filter { it!="queue" } ?: arrayListOf("welcome"))
        restore?.let {
            val r=it.getIntArray("recipe")!!
            recipe=Recipe(r[0],r[1],r[2],r[3])
            active=it.getLong("active"); editing=it.getLong("editing")
            catalogController.favorites=it.getBoolean("favorites"); catalogController.sorted=it.getBoolean("sorted"); catalogController.query=it.getString("query",""); redeem=it.getBoolean("redeem")
        }
        binding.about.setOnClickListener { startActivity(Intent(this,AuthorActivity::class.java)) }
        binding.back.setOnClickListener { back() }
        draw()
    }
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("partition",partition)
        out.putStringArrayList("pages",ArrayList(pages))
        out.putIntArray("recipe",intArrayOf(recipe.drink,recipe.size,recipe.milk,recipe.syrup))
        out.putLong("active",active); out.putLong("editing",editing)
        out.putBoolean("favorites",catalogController.favorites); out.putBoolean("sorted",catalogController.sorted); out.putString("query",catalogController.query); out.putBoolean("redeem",redeem)
    }
    private fun go(target: String) {
        if(page!=target) pages.add(target)
        draw()
    }
    private fun tab(target: String) {
        pages.clear(); pages.add("menu")
        if(target!="menu") pages.add(target)
        draw()
    }
    private fun back() {
        if(pages.size==1 && page=="menu") { pages.clear(); pages.add("welcome"); draw() } else if(pages.size==1) finish() else { pages.removeAt(pages.lastIndex); draw() }
    }
    @Deprecated("Поддержка системной кнопки Назад") override fun onBackPressed() = back()
    private fun draw() {
        content.removeAllViews()
        binding.checkout.isVisible = false
        binding.back.setText(if(page=="drink") R.string.drink_back else R.string.back)
        binding.back.isVisible=pages.size>1
        binding.nav.removeAllViews()
        binding.nav.isVisible=page!="welcome"
        if(binding.nav.isVisible) {
            val count=db.cart().sumOf { it.qty }
            listOf("menu" to s(R.string.menu),"cart" to s(R.string.cart_count,count),"profile" to s(R.string.profile)).forEach { (target,label) ->
                ui.action(binding.nav,label,page==target) { tab(target) }
            }
        }
        when(page) {
            "welcome" -> {
                ui.art(content,0,220)
                title(R.string.welcome)
                ui.text(content,s(R.string.intro))
                ui.action(content,getString(R.string.buyer),true) { tab("menu") }
                ui.action(content,getString(R.string.staff)) { startActivity(Intent(this,StaffActivity::class.java)) }
            }
            "menu" -> catalog()
            "drink" -> drink()
            "cart" -> cart()
            "card" -> card()
            "profile" -> profile()
            "history" -> orders()
            "status" -> status()
        }
        binding.scroll.scrollTo(0,0)
    }
    private fun wideScreen(): Boolean {
        val config = resources.configuration
        return config.screenWidthDp >= 480 * config.fontScale.coerceAtLeast(1f)
    }

    private fun catalog() {
        title(R.string.menu_title)
        db.latestActive()?.let { order ->
            ui.action(content,s(R.string.active_order,order.id,s(statusTitles[order.status]))) {
                active=order.id; go("status")
            }
        }
        ui.action(content,s(R.string.card_line,tier(),db.balance),true) { go("card") }
        val input=EditText(this).apply {
            hint=s(R.string.search); setSingleLine(); setText(catalogController.query); setSelection(text.length)
            setTextColor(getColor(R.color.ink)); setHintTextColor(getColor(R.color.muted))
        }
        ui.append(content,input)
        val filters = ui.group(content, horizontal = wideScreen())
        ui.action(filters,s(R.string.all),!catalogController.favorites) { catalogController.favorites=false; draw() }
        ui.action(filters,s(R.string.favs),catalogController.favorites) { catalogController.favorites=true; draw() }
        ui.action(filters,s(if(catalogController.sorted) R.string.sort else R.string.ordinary),catalogController.sorted) { catalogController.sorted=!catalogController.sorted; draw() }
        val grid=ui.group(content)
        fun cards() {
            grid.removeAllViews()
            val list=catalogController.drinks()
            if(list.isEmpty()) {
                ui.text(grid,s(R.string.no_drinks))
                ui.action(grid,s(R.string.reset)) { catalogController.reset(); draw() }
            }
            val width=resources.configuration.screenWidthDp
            val cols=if(width>=640) 3 else if(width>=340 && resources.configuration.fontScale<=1.35) 2 else 1
            list.chunked(cols).forEach { chunk ->
                val row=ui.group(grid,horizontal=true)
                chunk.forEach { item ->
                    val id=item.id
                    val tile=ui.group(row,card=true)
                    ui.favoriteArt(tile,id,item.favorite) {
                        catalogController.toggleFavorite(id); cards()
                    }
                    ui.text(tile,item.title,bold=true)
                    ui.action(tile,s(R.string.from_price,item.price)) { openDrink(Recipe(id,0,0,0)) }
                    tile.setOnClickListener { openDrink(Recipe(id,0,0,0)) }
                }
            }
        }
        cards()
        input.doAfterTextChanged { catalogController.query=it.toString(); cards() }
    }
    private fun openDrink(value: Recipe,line: Long=0) { recipe=value; editing=line; go("drink") }
    private fun description(r: Recipe) = s(R.string.line_detail,arr(R.array.sizes)[r.size],arr(R.array.milks)[r.milk],arr(R.array.syrups)[r.syrup])
    private fun drink() {
        ui.text(content,names[recipe.drink],heading=true)
        ui.art(content,recipe.drink,125)
        ui.text(content,arr(R.array.descriptions)[recipe.drink])
        val star=if(db.favorite(recipe.drink)) R.string.unfavorite else R.string.favorite
        action(star) { db.star(recipe.drink); redrawAtPosition() }
        fun options(label: Int, options: Int, selected: Int, choose: (Int)->Unit) {
            val hint=when(label) {
                R.string.size -> R.string.size_prices
                R.string.milk -> R.string.milk_prices
                else -> R.string.syrup_prices
            }
            ui.text(content,s(hint),bold=true)
            val choices = ui.group(content, horizontal = wideScreen())
            arr(options).forEachIndexed { index, text ->
                ui.action(choices,text,index==selected) { choose(index); redrawAtPosition() }
            }
        }
        options(R.string.size,R.array.sizes,recipe.size) { recipe=recipe.copy(size=it) }
        options(R.string.milk,R.array.milks,recipe.milk) { recipe=recipe.copy(milk=it) }
        options(R.string.syrup,R.array.syrups,recipe.syrup) { recipe=recipe.copy(syrup=it) }
        val price=Receipt.price(db.price(recipe.drink),recipe.size,recipe.milk,recipe.syrup)
        if(partition==Accounts.GUEST) ui.action(content,getString(R.string.login_to_cart),true) { login() }
        else ui.action(content,s(if(editing==0L) R.string.add else R.string.save,price),true) { db.save(recipe,editing); tab("cart") }
        action(R.string.save_recipe) {
            startActivityForResult(Intent(this,AccountActivity::class.java).putExtra("recipe",
                intArrayOf(recipe.drink,recipe.size,recipe.milk,recipe.syrup)),REQUEST_RECIPE)
        }
    }
    private fun redrawAtPosition() {
        val y=binding.scroll.scrollY
        draw()
        binding.scroll.post { _binding?.scroll?.scrollTo(0,y) }
    }
    private fun cart() {
        title(R.string.cart)
        val lines=db.cart()
        if(lines.isEmpty()) {
            ui.art(content,1,145); ui.text(content,s(R.string.empty_cart),bold=true); ui.text(content,s(R.string.empty_hint))
            action(R.string.start,true) { tab("menu") }; return
        }
        lines.forEach { l ->
            val box=ui.group(content,card=true)
            ui.text(box,names[l.recipe.drink],bold=true); ui.text(box,description(l.recipe))
            ui.text(box,s(R.string.price,l.qty*l.price),bold=true)
            val controls=ui.group(box,horizontal=true)
            ui.action(controls,s(R.string.minus)) { db.quantity(l,-1); redrawAtPosition() }
            ui.text(controls,s(R.string.qty,l.qty))
            ui.action(controls,s(R.string.plus)) { db.quantity(l,1); redrawAtPosition() }.isEnabled=l.qty<99
            ui.action(box,s(R.string.edit)) { openDrink(l.recipe,l.id) }
        }
        val total=lines.sumOf { it.qty*it.price }
        val used=Receipt.used(total,db.balance,redeem)
        toggle(R.string.use_points,redeem) { redeem=it; redrawAtPosition() }
        ui.text(content,s(R.string.total,total))
        ui.text(content,s(R.string.spent,used))
        ui.text(content,s(R.string.gain,Receipt.reward(total-used,db.earned)))
        ui.text(content,s(R.string.pay,total-used),bold=true)
        binding.checkout.isVisible = true
        binding.checkout.setOnClickListener { placeOrder() }
    }

    private fun placeOrder() {
        if (partition == Accounts.GUEST) {
            login()
            return
        }

        val ticket = db.cart().joinToString("\n") { drink ->
            getString(
                R.string.ticket_priced,
                names[drink.recipe.drink],
                description(drink.recipe),
                drink.qty,
                drink.price,
                drink.qty * drink.price
            )
        }

        active = db.checkout(redeem, ticket)
        redeem = false
        tab("status")
    }
    // добавляет переключатель с подписью
    private fun toggle(label: Int, checked: Boolean, change:(Boolean)->Unit) {
        val control=Switch(this)
        control.text=s(label); control.setTextColor(getColor(R.color.ink)); control.minHeight=ui.dp(48)
        control.isChecked=checked
        control.setOnCheckedChangeListener { _,value->change(value) }
        ui.append(content,control)
    }
    private fun card() {
        title(R.string.card)
        val box=ui.group(content,card=true)
        ui.text(box,s(R.string.tier,tier(),Receipt.rate(db.earned)),bold=true)
        ui.text(box,s(R.string.wallet,db.balance),heading=true)
        val next=if(db.earned<200) 200 else 500
        val progress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal)
        progress.max=next; progress.progress=db.earned.coerceAtMost(next); ui.append(box,progress)
        ui.text(box,if(db.earned<500) s(R.string.tier_left,next-db.earned) else s(R.string.top_tier))
        ui.text(content,s(R.string.levels),bold=true); ui.text(content,s(R.string.rules)); ui.text(content,s(R.string.seed))
    }
    private fun profile() {
        title(R.string.profile)
        val photo=android.widget.ImageView(this)
        val saved=ProfilePhoto.file(this)
        if(saved.isFile) photo.setImageBitmap(android.graphics.BitmapFactory.decodeFile(saved.path))
        else photo.setImageResource(R.drawable.person)
        photo.scaleType=android.widget.ImageView.ScaleType.CENTER_CROP
        photo.background=android.graphics.drawable.GradientDrawable().apply { shape=android.graphics.drawable.GradientDrawable.OVAL; setColor(getColor(R.color.tint)) }
        photo.clipToOutline=true
        photo.contentDescription=s(R.string.profile_photo)
        content.addView(photo,android.widget.LinearLayout.LayoutParams(ui.dp(70),ui.dp(70)).apply {
            gravity=android.view.Gravity.CENTER_HORIZONTAL; bottomMargin=ui.dp(8)
        })
        action(R.string.photo_choose) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),REQUEST_PHOTO)
        }
        action(R.string.history,true) { go("history") }
        action(R.string.card) { go("card") }
        action(R.string.cloud_title) { startActivityForResult(Intent(this,AccountActivity::class.java),REQUEST_RECIPE) }
        ui.text(content,s(R.string.account),bold=true)
        val dark=resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        toggle(R.string.theme,dark) { prefs.edit().putBoolean("dark",it).apply(); recreate() }
    }

    private fun orders() {
        title(R.string.history)
        val list=db.orders()
        if(list.isEmpty()) ui.text(content,s(R.string.nothing))
        list.forEach { o ->
            val box=ui.group(content,card=true)
            ui.text(box,s(R.string.order,o.id),bold=true)
            ui.text(box,s(R.string.status_line,s(statusTitles[o.status]),o.paid))
            ui.text(box,o.ticket)
            ui.action(box,s(R.string.progress)) { active=o.id; go("status") }
            if(o.status>=3 && db.canRepeat(o.id)) ui.action(box,s(R.string.repeat_order),true) {
                db.repeatOrder(o.id); tab("cart")
            }
        }
    }
    // готовит строки чека с суммами и баллами
    /** Одна и та же расшифровка на экране заказа и в экспортированном чеке **/
    private fun receiptLines(order:Order):List<String> = buildList {
        add(s(R.string.total,order.paid+order.spent))
        if(order.status==4) {
            add(s(R.string.refunded,order.spent))
            add(s(R.string.pay,0))
        } else {
            add(s(R.string.spent,order.spent))
            add(s(if(order.status==3) R.string.earned_note else R.string.gain,order.bonus))
            add(s(if(order.status==3) R.string.paid else R.string.pay,order.paid))
        }
    }
    private fun status() {
        val o=db.orders().firstOrNull { it.id==active } ?: return
        ui.text(content,s(R.string.order,o.id),heading=true)
        ui.art(content,if(o.status>=2) 2 else 0,150)
        ui.text(content,getString(R.string.pickup_code,o.token.take(8)))
        ui.text(content,s(statusTitles[o.status]),bold=true)
        ui.text(content,s(statusHints[o.status]))
        if(o.status<=2) {
            val bar=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal)
            bar.max=3; bar.progress=o.status+1; ui.append(content,bar)
        }
        val box=ui.group(content,card=true)
        ui.text(box,o.ticket)
        val amounts=receiptLines(o)
        amounts.forEachIndexed { index,line -> ui.text(box,line,bold=index==amounts.lastIndex) }
        if(o.status==0) action(R.string.cancel) {
            AlertDialog.Builder(this).setMessage(R.string.confirm_cancel).setNegativeButton(R.string.keep,null)
                .setPositiveButton(R.string.cancel) { _,_ -> db.transition(o.id,4); draw() }.show()
        }
        if(o.status==2) action(R.string.receive,true) { db.transition(o.id,3); draw() }
        if(o.status>=3 && db.canRepeat(o.id)) action(R.string.repeat_order,true) {
            db.repeatOrder(o.id); tab("cart")
        }
        if(o.status>=3) action(R.string.continue_shop) { tab("menu") }
        action(R.string.export_ticket) {
            val intent=Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"CoffeeGo-${o.id}.txt")
            startActivityForResult(intent,REQUEST_EXPORT)
        }
    }
    // ставит напоминание забрать заказ
    @Deprecated("Системный диалог сохранения файла")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode!=RESULT_OK) return
        if(requestCode==REQUEST_PHOTO) {
            val uri=data?.data ?: return
            val app=applicationContext
            worker.execute {
                val ok=runCatching { ProfilePhoto.save(app,uri) }.isSuccess
                runOnUiThread { if(_binding!=null) {
                    if(!ok) note(R.string.photo_error)
                    if(page=="profile") draw()
                } }
            }
        }
        if(requestCode==REQUEST_RECIPE) {
            val r=data?.getIntArrayExtra("recipe") ?: return
            openDrink(Recipe(r[0],r[1],r[2],r[3]))
        }
        if(requestCode==REQUEST_EXPORT) {
            val uri=data?.data ?: return
            val order=db.orders().firstOrNull { it.id==active } ?: return
            val text=(listOf(s(R.string.app_name),s(R.string.order,order.id),s(statusTitles[order.status]),order.ticket)+receiptLines(order)).joinToString("\n")
            runCatching { requireNotNull(contentResolver.openOutputStream(uri,"wt")).bufferedWriter(Charsets.UTF_8).use { it.write(text) } }
                .onSuccess { note(R.string.export_done) }.onFailure { note(R.string.export_failed) }
        }
    }
    override fun onDestroy() { db.close(); _binding=null; super.onDestroy() }
    companion object { private const val REQUEST_PHOTO=43; private const val REQUEST_EXPORT=41; private const val REQUEST_RECIPE=42; private val worker=Executors.newSingleThreadExecutor() }
}