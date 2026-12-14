package ru.coffeego.ui

import ru.coffeego.data.MenuDrink
/** Контроллер каталога: обрабатывает действия с меню и выбирает данные для представления */
class MenuController(private val load:()->List<MenuDrink>, private val toggle:(Int)->Unit) {
    var favorites=false
    var sorted=false
    var query=""
    // ищет напитки
    fun drinks():List<MenuDrink> {
        val search = query.trim()
        val matches = load().filter { drink ->
            drink.title.contains(search, ignoreCase = true) && (!favorites || drink.favorite)
        }
        return if(sorted) matches.sortedBy { it.price } else matches
    }
    // ставит или снимает сердечко у напитка
    fun toggleFavorite(id:Int) = toggle(id)
    // очистка
    fun reset() { favorites=false; sorted=false; query="" }
}
