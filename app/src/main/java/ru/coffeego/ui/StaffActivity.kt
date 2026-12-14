package ru.coffeego.ui

import android.content.Intent
import android.os.Bundle
import androidx.core.view.isVisible
import ru.coffeego.R
import ru.coffeego.data.Accounts
import ru.coffeego.data.CoffeeDb
import ru.coffeego.databinding.ActivityMainBinding

class StaffActivity : CoffeeActivity() {
    private lateinit var binding: ActivityMainBinding
    private val ui by lazy { Widgets(this) }
    private var signedIn=false

    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        binding=ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.nav.isVisible=false
        binding.about.isVisible=false
        binding.back.setOnClickListener { finish() }
        draw()
    }
    override fun onActivityResult(code:Int,result:Int,data:Intent?) {
        super.onActivityResult(code,result,data)
        if(code==1) { signedIn=result==RESULT_OK; draw() }
    }
    private fun draw() {
        val box=binding.content
        box.removeAllViews()
        ui.text(box,getString(R.string.staff_title),heading=true)
        if(!signedIn) {
            ui.action(box,getString(R.string.staff_enter),true) {
                startActivityForResult(Intent(this,AccountActivity::class.java).putExtra("staffLogin",true),1)
            }
            return
        }
        ui.action(box,getString(R.string.end_shift)) { signedIn=false; finish() }
        val owners=Accounts(this).use { it.ids() }
        var count=0
        for(owner in owners) {
            val file=Accounts.database(owner)
            if(!getDatabasePath(file).exists()) continue
            val orders=CoffeeDb(this,file).use { db -> db.orders().filter { it.status in 0..2 } }
            for(order in orders) {
                count++
                val card=ui.group(box,card=true)
                ui.text(card,getString(R.string.queue_number,order.id,order.token.take(8)),bold=true)
                ui.text(card,order.ticket)
                ui.text(card,getString(listOf(R.string.accepted,R.string.making,R.string.ready)[order.status]))
                if(order.status<2) ui.action(card,getString(if(order.status==0) R.string.prepare else R.string.finish_order),true) {
                    if(signedIn) {
                        CoffeeDb(this,file).use { it.transition(order.id,order.status+1) }
                        draw()
                    }
                }
            }
        }
        if(count==0) ui.text(box,getString(R.string.queue_empty))
    }
}