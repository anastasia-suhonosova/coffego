package ru.coffeego

import org.junit.Assert.*
import org.junit.Test
import ru.coffeego.data.MenuDrink
import ru.coffeego.ui.MenuController

class MenuControllerTest {
    @Test fun filtersAndSortingCanBeCombinedAndReset() {
        val rows=mutableListOf(MenuDrink(0,"Раф",240,true),MenuDrink(1,"Раф ванильный",210,true),MenuDrink(2,"Латте",190,false))
        val menu=MenuController({rows}) { id -> rows[id]=rows[id].copy(favorite=!rows[id].favorite) }
        menu.query=" РАФ "; menu.sorted=true; menu.favorites=true
        assertEquals(listOf(1,0),menu.drinks().map { it.id })
        menu.toggleFavorite(1)
        assertEquals(listOf(0),menu.drinks().map { it.id })
        menu.reset()
        assertEquals(listOf(0,1,2),menu.drinks().map { it.id })
    }
}
