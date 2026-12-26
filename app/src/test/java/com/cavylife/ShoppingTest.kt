package com.cavylife

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.ZoneId

class ShoppingTest {
    private val zone = ZoneId.of("UTC")
    private fun it(key: String, aisle: String = "fruit", store: String = "", price: Double? = null, cart: Boolean = false, qty: Double = 1.0, unit: String = "u", id: Long = key.hashCode().toLong()) =
        ShopItem(id, key, key, aisle, store, qty, unit, price = price, cart = cart)
    private fun state(goal: Goal, shop: ShopState = ShopState()) = AppState(profile = Profile(goal, emptySet(), 175, 72.0, Experience.SOME, 1200, "B", Fur.GINGER), shop = shop)

    @Test fun pricesCountByUnitAndMissingOnesAreLeftOut() {
        assertEquals(3.0, lineTotal(it("a", price = 1.5, qty = 2.0))!!, 1e-9)
        assertEquals(1.0, lineTotal(it("a", price = 4.0, qty = 250.0, unit = "g"))!!, 1e-9) // 4 €/kg
        assertEquals(3.0, total(listOf(it("a", price = 3.0), it("b"))), 1e-9)
    }

    @Test fun shopShowsItsItemsAndThoseForAnyShop() {
        val l = listOf(it("a", store = "l"), it("b"), it("c", store = "c"))
        assertEquals(listOf("a", "b"), inStore(l, "l").map { it.key }); assertEquals(3, inStore(l, null).size)
    }

    @Test fun finishingKeepsWhatWasNotBoughtAndRemembersPrices() {
        var st = ShopState(items = listOf(it("a", price = 2.0, cart = true), it("b"), it("c", store = "c", cart = true)), at = "l", begun = 5)
        st = finishShop(st, 100)
        assertEquals(listOf("b", "c"), st.items.map { it.key }) // c is in the cart of another shop
        assertEquals(0, st.begun); assertEquals(listOf("a"), st.trips.single().items.map { it.key }); assertEquals("l", st.trips.single().store)
        assertEquals(2.0, lastPrice(st, "a", "u", "l")!!, 0.0); assertNull(lastPrice(st, "a", "u", "c")); assertEquals(2.0, lastPrice(st, "a", "u", "")!!, 0.0)
        st = addShop(st, it("a", store = "l")); st = addShop(st, it("a", store = "l"))
        assertEquals(1, st.items.count { it.key == "a" }); assertEquals(2.0, st.items.last().price!!, 0.0)
        assertEquals(st.items.size, st.items.map { it.id }.toSet().size)
        val empty = ShopState(items = listOf(it("b")), begun = 5); assertEquals(empty.copy(begun = 0), finishShop(empty, 9))
    }

    @Test fun yourPricesComeFirstThenOpenOnes() {
        assertEquals("5601234567890", priceKey("o5601234567890")); assertEquals("u173944", priceKey("u173944")); assertEquals("xlixivia", priceKey("xlixivia"))
        val open = listOf(Price("5601234567890", "l", "u", 0.89, 50, false), Price("5601234567890", "c", "u", 1.5, 60, false), Price("5601234567890", "a", "kg", 0.1, 60, false))
        var st = ShopState(items = listOf(it("o5601234567890", store = "c"), it("u1", store = "l")), trips = listOf(ShopTrip(10, "c", listOf(it("b5601234567890", price = 1.2)))))
        var l = priceBook(st, open)["5601234567890"]!!
        assertEquals(1.2, shownPrice(l, "c")!!.price, 0.0) // paid, though the open one is newer
        assertEquals(1.2, shownPrice(l, "p")!!.price, 0.0); assertNull(shownPrice(null, "c"))
        assertEquals("l", cheaper(l, shownPrice(l, "c"))!!.store); assertNull(cheaper(l, shownPrice(l, "l"))) // the kilo price is not compared
        st = setPrice(st, "o5601234567890", "c", "u", 1.1, 70); st = setPrice(st, "o5601234567890", "c", "u", 1.0, 80); st = setPrice(st, "u1", "l", "g", 2.0, 80)
        l = priceBook(st, open)["5601234567890"]!!
        assertEquals(1.0, shownPrice(l, "c")!!.price, 0.0); assertEquals(2, st.prices.size)
        assertEquals(listOf(1.0 to "u", 2.0 to "kg"), st.items.map { it.price to it.unit })
        assertEquals(1.0, addShop(st.copy(items = emptyList()), it("o5601234567890", store = "c")).items.single().price!!, 0.0)
    }

    @Test fun openPricesAreReadAndCleaned() {
        fun rec(vararg x: Pair<String, Any>, shop: String = "Continente Bom Dia") = org.json.JSONObject("""{"type":"PRODUCT","product_code":"560","price":2.5,"currency":"EUR","date":"2026-12-01"}""")
            .put("location", org.json.JSONObject().put("osm_name", shop)).apply { for ((k, v) in x) put(k, v) }
        val l = openPrices(JSONArray(listOf(rec(), rec("price_is_discounted" to true, "price_without_discount" to 3.0), rec("price_is_discounted" to true), rec("date" to "2023-01-01"),
            rec("currency" to "ADP"), rec(shop = "Baleia"), rec("type" to "CATEGORY", "category_tag" to "en:bananas", "price_per" to "KILOGRAM", shop = "Pingo Doce S. Gens"))), java.time.LocalDate.of(2026, 12, 26))
        assertEquals(listOf(Triple("560", "c", 2.5), Triple("560", "c", 3.0), Triple("u173944", "p", 2.5)), l.map { Triple(it.key, it.store, it.price) })
        assertEquals("kg", l.last().unit); assertFalse(l[0].mine)
        val file = openPrices(JSONArray(File("src/main/assets/open_prices.json").readText()), java.time.LocalDate.of(2026, 12, 26))
        assertTrue("${file.size}", file.size > 250)
    }

    @Test fun usualAndForgottenNeedRepeats() {
        fun trip(at: Long, vararg k: String) = ShopTrip(at, "l", k.map { it(it) })
        assertEquals(listOf("a", "b"), usual(ShopState(trips = listOf(trip(1, "a", "b")))).map { it.key })
        val st = ShopState(trips = listOf(trip(3, "a", "b"), trip(2, "a"), trip(1, "a", "c")))
        assertEquals(listOf("a"), usual(st).map { it.key }); assertEquals(listOf("a"), forgotten(st).map { it.key })
        assertTrue(forgotten(st.copy(items = listOf(it("a")))).isEmpty())
        assertEquals(listOf("o1"), boughtFoods(ShopState(trips = listOf(trip(1000, "o1", "x2", "s:pão"))), 2000))
    }

    @Test fun tipsFollowTheListAndTheGoal() {
        fun ids(s: AppState, l: List<ShopItem>, left: Double? = null) = shopTips(s, l, { null }, left, 0, zone).map { it.id }
        val sweets = listOf("Gomas", "Bolachas", "Bombons").map { it(it, "sweet", price = 2.0) }
        assertEquals(listOf("sweets_lose"), ids(state(Goal.LOSE_WEIGHT), sweets)); assertTrue(ids(state(Goal.HEALTH), sweets).isEmpty())
        assertFalse(treat(it("Açúcar", "sweet"))); assertTrue(treat(it("Batatas fritas de pacote", "fast")))
        assertEquals(listOf("noveg", "noprotein"), ids(state(Goal.HEALTH), (1..6).map { it("Massa $it", "grain") }))
        assertEquals(listOf("drinks"), ids(state(Goal.HEALTH), listOf(it("Vinho tinto", "drink", qty = 3.0)))) // 3 x 750 ml x 80 kcal
        assertTrue(ids(state(Goal.HEALTH), listOf(it("Cola zero", "drink", qty = 9.0), it("Leite meio-gordo", "dairy", qty = 9.0))).isEmpty())
        val over = shopTips(state(Goal.HEALTH), sweets, { null }, 3.0, 0, zone).first()
        assertEquals("over_drop", over.id); assertEquals(3.0, over.args[0] as Double, 1e-9); assertEquals("Gomas, Bolachas", over.args[1]) // two of them cover it
        assertTrue(ids(state(Goal.HEALTH), sweets, 6.0).isEmpty())
        val past = ShopState(trips = (1L..3).map { t -> ShopTrip(t, "", listOf(it("z$t", price = 10.0))) })
        assertEquals(listOf("money"), ids(state(Goal.HEALTH, past), listOf(it("a", price = 14.0))))
        assertEquals("b", shopPopup(listOf(ShopTip("a"), ShopTip("b")), "a")!!.id); assertEquals("over", shopPopup(listOf(ShopTip("over"), ShopTip("b")), "over")!!.id)
    }

    @Test fun stateSurvivesSaving() {
        val sh = ShopState(listOf(it("a", store = "Talho", price = 1.25, cart = true).copy(note = "grande")), listOf(ShopTrip(7, "l", listOf(it("b")))), listOf("Talho"),
            listOf(Food("s:x", "X", "X", "home", 0.0, 0.0, 0.0, 0.0)), "Talho", 9, "sweets", "left",
            listOf(Price("560", "l", "kg", 1.99, 5)), setOf("o560"))
        assertEquals(sh, parseState(AppState(shop = sh).toJson()).shop); assertEquals(ShopState(), parseShop(null))
    }

    @Test fun typedTextHasAQuantity() {
        assertEquals(Typed("leites", 2.0), typedItem(" 2 leites ")); assertEquals(Typed("Pão de forma"), typedItem("Pão de forma"))
        assertEquals(Typed("batatas", 1.5, "kg"), typedItem("1,5 kg de batatas")); assertEquals(Typed("fiambre", 200.0, "g"), typedItem("200g fiambre"))
        assertEquals(Typed("água", 6.0, "L"), typedItem("6 l água")); assertEquals(Typed("ovos", 12.0), typedItem("12x ovos")); assertEquals(Typed("limões", 3.0), typedItem("3 limões"))
        for (x in listOf("7up", "0% leite", "0 leite", "", "2", "12 ")) assertEquals(Typed(x.trim()), typedItem(x))
    }

    @Test fun typingAgainMeansMore() {
        val i = ShopItem(0, "u1", "Leite", "dairy", qty = 2.0)
        val st = addMore(addMore(ShopState(), i), i.copy(qty = 1.0))
        assertEquals(listOf(3.0), st.items.map { it.qty })
        assertEquals(2, addMore(st, i.copy(unit = "L", store = "l")).items.size) // another shop: its own line
        assertEquals(2, addMore(st.copy(items = st.items.map { it.copy(cart = true) }), i).items.size) // the one in the cart stays as it is
    }

    @Test fun recentLeavesOutWhatIsOnTheList() {
        fun i(k: String) = ShopItem(1, k, k, "dairy")
        val st = ShopState(listOf(i("a")), listOf(ShopTrip(2, "l", listOf(i("a"), i("b"))), ShopTrip(1, "p", listOf(i("b"), i("c")))))
        assertEquals(listOf("b", "c"), recent(st).map { it.key }); assertEquals(emptyList<ShopItem>(), recent(ShopState()))
    }

    @Test fun productsHaveTheirPicture() {
        for ((n, e) in listOf("Bananas" to "🍌", "Pão de leite" to "🍞", "Leite meio-gordo" to "🥛", "Limões" to "🍋", "Bolachas Maria" to "🍪", "Red wine" to "🍷", "Grão-de-bico" to null, "Detergente da loiça" to null)) assertEquals(n, e, pictureOf(n))
        assertEquals("🧽", aisleEmoji("clean")); assertEquals("🛒", aisleEmoji("?"))
    }

    @Test fun totalStaysWhenSomethingHasNoPrice() {
        val milk = ShopItem(1, "m", "Leite", "dairy", "l", price = 1.5); val gum = ShopItem(0, "g", "Gomas", "sweet", "p")
        val st = addMore(ShopState(listOf(milk)), gum)
        for (store in listOf(null, "p", "l")) assertEquals(1.5, total(counted(st, store)), 0.0) // whichever shop is chosen on the add page
        assertEquals(1.5, total(st.items.map { if (it.key == "g") it.copy(cart = true) else it }), 0.0)
        assertEquals(listOf("m"), counted(st.copy(at = "l"), "l").map { it.key })
    }

    @Test fun budgetGoesDownWithTheList() {
        fun i(id: Long, p: Double?, q: Double = 1.0, u: String = "u", cart: Boolean = false) = ShopItem(id, "k$id", "n", "dairy", qty = q, unit = u, price = p, cart = cart)
        val b = PocketBudget("1", "Comida", 20.0, "EUR", 0)
        assertEquals(20.0, leftAfter(b, emptyList())!!, 0.0)
        assertEquals(15.5, leftAfter(b, listOf(i(1, 1.5, 2.0), i(2, 3.0, 500.0, "g", cart = true), i(3, null)))!!, 0.0)
        assertEquals(0.0, leftAfter(b.copy(left = 0.3), listOf(i(1, 0.1), i(2, 0.2)))!!, 0.0) // no stray cent
        assertEquals(-5.0, leftAfter(b, listOf(i(1, 25.0)))!!, 0.0)
        assertEquals(null, leftAfter(b.copy(currency = "USD"), listOf(i(1, 1.0))))
    }

    @Test fun shopProductsComeFirstWhenSearching() {
        fun f(id: String, n: String, st: String = "") = Food(id, n, n, "dairy", 1.0, 0.0, 0.0, 0.0, stores = st)
        val all = listOf(f("u1", "Leite"), f("o1", "Leite Mimosa"), f("o2", "Leite Milbona magro", "l"), f("o3", "Leite Continente", "c"))
        assertEquals("o2", ShopDb.search("leite", all, foodKeys(all), "l").first().id); assertEquals("u1", ShopDb.search("leite", all, foodKeys(all), null).first().id)
    }

    @Test fun shopListFileIsSane() {
        fun read(n: String) = JSONArray(File("src/main/assets/$n").readText()).let { a -> (0 until a.length()).map { foodFrom(a.getJSONObject(it)) } }
        val shop = read("shop.json"); val foods = read("foods_pt.json")
        assertTrue(shop.size > 2000); assertEquals(shop.size, shop.map { it.id }.toSet().size)
        for (f in shop + foods) { assertTrue(f.id + f.group, f.group in AISLES); assertTrue(f.id, f.stores.all { it.toString() in STORES }); assertTrue(f.id, f.en.isNotBlank() && f.pt.isNotBlank()) }
        for (a in AISLES - "mine") assertTrue(a, (shop + foods).any { it.group == a })
        for (s in STORES.keys) assertTrue(s, foods.count { s in it.stores } > 100)
        assertTrue(foods.none { it.pt == "Leite Evaporado (Pingo Doce)" && it.group == "sweet" })
    }

    @Test fun planBecomesPiecesOrGrams() {
        val foods = listOf(Food("e", "Egg", "Ovo", "egg", 1.0, 0.0, 0.0, 0.0, unit = "u", unitG = 50.0), Food("r", "Rice", "Arroz", "grain", 1.0, 0.0, 0.0, 0.0)).associateBy { it.id }
        val l = planItems(mapOf("e" to 210.0, "r" to 130.0, "gone" to 5.0), foods) { it.pt }
        assertEquals(listOf(4.0 to "u", 150.0 to "g"), l.map { it.qty to it.unit })
    }
}
