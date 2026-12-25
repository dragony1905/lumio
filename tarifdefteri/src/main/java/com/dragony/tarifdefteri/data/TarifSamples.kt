package com.dragony.tarifdefteri.data

import android.content.Context

/**
 * A few classic Turkish home recipes the book starts with, in Turkish or English depending on
 * the app's language at the time. Ids are fixed, so "restore samples" never adds a copy twice.
 */
object TarifSamples {

    private class S(
        val id: String,
        val category: TarifCategory,
        val servings: Int,
        val prep: Int,
        val cook: Int,
        val trTitle: String,
        val enTitle: String,
        val trIng: List<String>,
        val enIng: List<String>,
        val trSteps: List<String>,
        val enSteps: List<String>,
        val trNotes: String = "",
        val enNotes: String = "",
    )

    private val list = listOf(
        S(
            "sample_mercimek", TarifCategory.SOUP, 4, 10, 30,
            "Mercimek Çorbası", "Red Lentil Soup",
            listOf(
                "1,5 su bardağı kırmızı mercimek", "1 adet kuru soğan", "1 adet havuç", "1 adet patates",
                "2 yemek kaşığı tereyağı", "1 yemek kaşığı un", "1 tatlı kaşığı salça", "7 su bardağı sıcak su",
                "1 çay kaşığı tuz", "1 çay kaşığı kimyon", "Servis için:", "1 tatlı kaşığı pul biber", "1 adet limon",
            ),
            listOf(
                "1 1/2 cups red lentils", "1 onion", "1 carrot", "1 potato",
                "2 tbsp butter", "1 tbsp flour", "1 tsp tomato paste", "7 cups hot water",
                "1 tsp salt", "1 tsp cumin", "To serve:", "1 tsp chili flakes", "1 lemon",
            ),
            listOf(
                "Mercimeği bol suda yıkayıp süzün. Soğan, havuç ve patatesi küçük doğrayın.",
                "Tereyağını tencerede eritin, soğanı 3 dakika kavurun. Unu ve salçayı ekleyip 1 dakika daha karıştırın.",
                "Havuç, patates ve mercimeği ekleyin, sıcak suyu dökün. Kapağı aralık, kısık ateşte 25 dakika pişirin.",
                "Tuz ve kimyonu ekleyip blenderdan geçirin. Kıvamı koyu gelirse biraz sıcak su ekleyin.",
                "Pul biberi az tereyağında kızdırıp üzerine gezdirin, limonla servis edin.",
            ),
            listOf(
                "Rinse the lentils well and drain. Finely dice the onion, carrot and potato.",
                "Melt the butter in a pot and cook the onion for 3 minutes. Stir in the flour and tomato paste for 1 more minute.",
                "Add the carrot, potato and lentils, then the hot water. Simmer half covered for 25 minutes.",
                "Add salt and cumin and blend until smooth. Add a little hot water if it is too thick.",
                "Sizzle the chili flakes in a little butter, drizzle on top and serve with lemon.",
            ),
            "Ertesi gün koyulaşır; ısıtırken biraz su ekleyin.", "It thickens overnight; add a splash of water when reheating.",
        ),
        S(
            "sample_menemen", TarifCategory.BREAKFAST, 2, 5, 10,
            "Menemen", "Menemen (Turkish Scrambled Eggs)",
            listOf("4 adet domates", "2 adet sivri biber", "3 adet yumurta", "2 yemek kaşığı zeytinyağı", "1 çay kaşığı tuz", "1 tutam pul biber"),
            listOf("4 tomatoes", "2 green peppers", "3 eggs", "2 tbsp olive oil", "1 tsp salt", "1 pinch chili flakes"),
            listOf(
                "Biberleri ince doğrayın, domatesleri rendeleyin ya da küçük küpler halinde kesin.",
                "Zeytinyağını tavada ısıtın, biberleri 3 dakika soteleyin.",
                "Domatesleri ekleyin, suyunu çekene kadar yaklaşık 5 dakika pişirin.",
                "Yumurtaları kırın, tuz ve pul biber serpin. Yavaşça karıştırarak 2 dakika pişirin, çok kurutmayın.",
            ),
            listOf(
                "Finely chop the peppers; grate or dice the tomatoes.",
                "Heat the olive oil in a pan and cook the peppers for 3 minutes.",
                "Add the tomatoes and cook for about 5 minutes until most of the juice is gone.",
                "Crack in the eggs, add salt and chili flakes. Stir gently for 2 minutes; keep it soft.",
            ),
        ),
        S(
            "sample_kurufasulye", TarifCategory.MAIN, 4, 15, 90,
            "Kuru Fasulye", "White Bean Stew",
            listOf(
                "2 su bardağı kuru fasulye", "250 g kuşbaşı dana eti", "1 adet kuru soğan", "2 yemek kaşığı domates salçası",
                "1 yemek kaşığı biber salçası", "3 yemek kaşığı zeytinyağı", "6 su bardağı sıcak su", "1 tatlı kaşığı tuz",
            ),
            listOf(
                "2 cups dried white beans", "250 g diced beef", "1 onion", "2 tbsp tomato paste",
                "1 tbsp pepper paste", "3 tbsp olive oil", "6 cups hot water", "1 tsp salt",
            ),
            listOf(
                "Fasulyeyi bir gece önceden bol suda ıslatın. Pişirmeden önce süzün.",
                "Fasulyeyi haşlayın: kaynayınca 10 dakika pişirip suyunu dökün.",
                "Yağda eti suyunu salıp çekene kadar kavurun, doğranmış soğanı ekleyip 5 dakika daha kavurun.",
                "Salçaları ekleyip kokusu çıkana kadar karıştırın. Fasulyeyi ve sıcak suyu ekleyin.",
                "Kısık ateşte 1 saat, fasulyeler yumuşayana kadar pişirin. Tuzu son 10 dakikada ekleyin.",
            ),
            listOf(
                "Soak the beans overnight in plenty of water. Drain before cooking.",
                "Parboil the beans: once boiling, cook for 10 minutes and drain.",
                "Brown the beef in the oil until its juices are gone, add the chopped onion and cook 5 more minutes.",
                "Stir in both pastes until fragrant. Add the beans and hot water.",
                "Simmer for 1 hour until the beans are tender. Add the salt in the last 10 minutes.",
            ),
            "Pilav ve turşuyla servis edin.", "Serve with rice pilaf and pickles.",
        ),
        S(
            "sample_bulgurpilavi", TarifCategory.RICE, 4, 5, 20,
            "Bulgur Pilavı", "Bulgur Pilaf",
            listOf(
                "2 su bardağı pilavlık bulgur", "1 adet kuru soğan", "2 adet sivri biber", "1 adet domates",
                "1 yemek kaşığı biber salçası", "2 yemek kaşığı tereyağı", "3,5 su bardağı sıcak su", "1 tatlı kaşığı tuz",
            ),
            listOf(
                "2 cups coarse bulgur", "1 onion", "2 green peppers", "1 tomato",
                "1 tbsp pepper paste", "2 tbsp butter", "3 1/2 cups hot water", "1 tsp salt",
            ),
            listOf(
                "Soğanı ve biberleri doğrayıp tereyağında 4 dakika kavurun.",
                "Rendelenmiş domatesi ve salçayı ekleyip 2 dakika pişirin.",
                "Bulguru ekleyip 1 dakika çevirin. Sıcak suyu ve tuzu ekleyin.",
                "Kaynayınca kısık ateşte suyunu çekene kadar 15 dakika pişirin.",
                "Altını kapatın, kapağın altına kağıt havlu koyup 10 dakika demlendirin.",
            ),
            listOf(
                "Chop the onion and peppers and cook them in the butter for 4 minutes.",
                "Add the grated tomato and pepper paste and cook for 2 minutes.",
                "Stir in the bulgur for 1 minute. Add the hot water and salt.",
                "Once boiling, simmer on low heat for 15 minutes until the water is absorbed.",
                "Turn off the heat, put a paper towel under the lid and let it rest for 10 minutes.",
            ),
        ),
        S(
            "sample_tavuksote", TarifCategory.CHICKEN, 4, 10, 25,
            "Tavuk Sote", "Chicken Sauté",
            listOf(
                "500 g tavuk göğsü", "1 adet kuru soğan", "2 adet sivri biber", "1 adet kırmızı biber", "2 adet domates",
                "2 diş sarımsak", "3 yemek kaşığı zeytinyağı", "1 tatlı kaşığı tuz", "1 çay kaşığı karabiber", "1 çay kaşığı kekik",
            ),
            listOf(
                "500 g chicken breast", "1 onion", "2 green peppers", "1 red pepper", "2 tomatoes",
                "2 cloves garlic", "3 tbsp olive oil", "1 tsp salt", "1 tsp black pepper", "1 tsp thyme",
            ),
            listOf(
                "Tavuğu kuşbaşı doğrayın. Sebzeleri şerit ya da küp doğrayın.",
                "Zeytinyağını geniş tavada iyice ısıtın, tavuğu suyunu salıp çekene kadar 8 dakika yüksek ateşte pişirin.",
                "Soğan, biberler ve sarımsağı ekleyip 5 dakika soteleyin.",
                "Domatesleri, tuzu, karabiberi ve kekiği ekleyin. Kısık ateşte 10 dakika pişirin.",
            ),
            listOf(
                "Cut the chicken into bite-sized pieces. Slice or dice the vegetables.",
                "Heat the oil well in a wide pan and cook the chicken on high heat for 8 minutes until its juices are gone.",
                "Add the onion, peppers and garlic and sauté for 5 minutes.",
                "Add the tomatoes, salt, pepper and thyme. Simmer for 10 minutes.",
            ),
        ),
        S(
            "sample_cobansalata", TarifCategory.SALAD, 4, 15, 0,
            "Çoban Salata", "Shepherd's Salad",
            listOf(
                "3 adet domates", "2 adet salatalık", "2 adet sivri biber", "1 adet kuru soğan", "Yarım demet maydanoz",
                "3 yemek kaşığı zeytinyağı", "1 adet limon", "1 çay kaşığı tuz", "1 tatlı kaşığı sumak",
            ),
            listOf(
                "3 tomatoes", "2 cucumbers", "2 green peppers", "1 onion", "1/2 bunch parsley",
                "3 tbsp olive oil", "1 lemon", "1 tsp salt", "1 tsp sumac",
            ),
            listOf(
                "Domates, salatalık ve biberleri küçük küpler halinde doğrayın.",
                "Soğanı ince doğrayıp sumak ve tuzla ovun, acısı gitsin.",
                "Hepsini kaseye alın, kıyılmış maydanozu ekleyin.",
                "Zeytinyağı ve limon suyunu gezdirip karıştırın, hemen servis edin.",
            ),
            listOf(
                "Dice the tomatoes, cucumbers and peppers small.",
                "Finely chop the onion and rub it with the sumac and salt to soften its bite.",
                "Put everything in a bowl and add the chopped parsley.",
                "Drizzle with olive oil and lemon juice, toss and serve right away.",
            ),
        ),
        S(
            "sample_kisir", TarifCategory.SALAD, 6, 20, 0,
            "Kısır", "Kısır (Bulgur Salad)",
            listOf(
                "2 su bardağı ince bulgur", "1,5 su bardağı sıcak su", "2 yemek kaşığı domates salçası", "1 yemek kaşığı biber salçası",
                "4 dal yeşil soğan", "1 demet maydanoz", "1 tutam taze nane", "4 yemek kaşığı zeytinyağı",
                "3 yemek kaşığı nar ekşisi", "1 adet limon", "1 tatlı kaşığı tuz", "1 tatlı kaşığı pul biber",
            ),
            listOf(
                "2 cups fine bulgur", "1 1/2 cups hot water", "2 tbsp tomato paste", "1 tbsp pepper paste",
                "4 sprigs spring onion", "1 bunch parsley", "1 pinch fresh mint", "4 tbsp olive oil",
                "3 tbsp pomegranate molasses", "1 lemon", "1 tsp salt", "1 tsp chili flakes",
            ),
            listOf(
                "Bulgurun üzerine sıcak suyu dökün, kapağını kapatıp 15 dakika bekletin.",
                "Salçaları ve zeytinyağını ekleyip elinizle iyice yoğurun.",
                "İnce kıyılmış yeşillikleri ekleyin.",
                "Nar ekşisi, limon suyu, tuz ve pul biberle tatlandırın. Marul yaprağıyla servis edin.",
            ),
            listOf(
                "Pour the hot water over the bulgur, cover and leave for 15 minutes.",
                "Add the pastes and olive oil and knead well with your hands.",
                "Add the finely chopped greens.",
                "Season with pomegranate molasses, lemon juice, salt and chili flakes. Serve with lettuce leaves.",
            ),
        ),
        S(
            "sample_sutlac", TarifCategory.DESSERT, 6, 10, 40,
            "Fırın Sütlaç", "Baked Rice Pudding",
            listOf(
                "1 litre süt", "1 çay bardağı pirinç", "1 su bardağı su", "1 su bardağı toz şeker",
                "2 yemek kaşığı pirinç unu", "1 paket vanilin", "Üzeri için:", "1 tatlı kaşığı tarçın",
            ),
            listOf(
                "1 l milk", "1/2 cup rice", "1 cup water", "1 cup sugar",
                "2 tbsp rice flour", "1 pack vanilla sugar", "To top:", "1 tsp cinnamon",
            ),
            listOf(
                "Pirinci yıkayın, suyla birlikte tencereye alıp suyunu çekene kadar 10 dakika pişirin.",
                "Sütü ekleyin, kaynayınca kısık ateşte 15 dakika karıştırarak pişirin.",
                "Pirinç ununu yarım çay bardağı soğuk sütle açıp tencereye ekleyin, şekeri ekleyip 5 dakika daha pişirin.",
                "Vanilini ekleyip ocaktan alın, fırın kaplarına paylaştırın.",
                "Kapları içi yarıya kadar su dolu tepsiye dizin, 200 derece fırının üst rafında üzeri kızarana kadar 20 dakika pişirin.",
                "Soğuyunca buzdolabında 2 saat dinlendirin, tarçınla servis edin.",
            ),
            listOf(
                "Rinse the rice, cook it in the water for 10 minutes until absorbed.",
                "Add the milk; once boiling, simmer for 15 minutes, stirring.",
                "Mix the rice flour with a little cold milk, stir it in with the sugar and cook 5 more minutes.",
                "Add the vanilla, take off the heat and pour into oven-safe bowls.",
                "Set the bowls in a tray half full of water and bake on the top rack at 200°C for 20 minutes until browned.",
                "Let it cool, chill for 2 hours and serve with cinnamon.",
            ),
        ),
    )

    fun all(ctx: Context): List<TarifRecipe> {
        val tr = ctx.resources.configuration.locales[0]?.language == "tr"
        val base = 1_700_000_000_000L // fixed old times: user recipes always come first
        return list.mapIndexed { i, s ->
            TarifRecipe(
                id = s.id,
                title = if (tr) s.trTitle else s.enTitle,
                category = s.category.key,
                servings = s.servings,
                prepMinutes = s.prep,
                cookMinutes = s.cook,
                ingredients = if (tr) s.trIng else s.enIng,
                steps = if (tr) s.trSteps else s.enSteps,
                notes = if (tr) s.trNotes else s.enNotes,
                sample = true,
                createdAt = base - i * 60_000L,
                updatedAt = base - i * 60_000L,
            )
        }
    }
}
