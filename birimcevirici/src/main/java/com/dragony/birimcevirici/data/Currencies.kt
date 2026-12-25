package com.dragony.birimcevirici.data

import android.content.Context

class CurrencyInfo(val code: String, val flag: String, val name: Txt, val symbol: String = "") {
    fun label(ctx: Context) = name.get(ctx)
}

/** Ekranda gösterilen para birimleri. Kur kaynağında olmayanlar listeden gizlenir. */
object Currencies {
    val ALL: List<CurrencyInfo> = listOf(
        CurrencyInfo("TRY", "🇹🇷", Txt("Türk lirası", "Turkish lira"), "₺"),
        CurrencyInfo("USD", "🇺🇸", Txt("ABD doları", "US dollar"), "$"),
        CurrencyInfo("EUR", "🇪🇺", Txt("Euro", "Euro"), "€"),
        CurrencyInfo("GBP", "🇬🇧", Txt("İngiliz sterlini", "British pound"), "£"),
        CurrencyInfo("CHF", "🇨🇭", Txt("İsviçre frangı", "Swiss franc")),
        CurrencyInfo("JPY", "🇯🇵", Txt("Japon yeni", "Japanese yen"), "¥"),
        CurrencyInfo("SAR", "🇸🇦", Txt("Suudi riyali", "Saudi riyal")),
        CurrencyInfo("AED", "🇦🇪", Txt("BAE dirhemi", "UAE dirham")),
        CurrencyInfo("QAR", "🇶🇦", Txt("Katar riyali", "Qatari riyal")),
        CurrencyInfo("KWD", "🇰🇼", Txt("Kuveyt dinarı", "Kuwaiti dinar")),
        CurrencyInfo("RUB", "🇷🇺", Txt("Rus rublesi", "Russian ruble"), "₽"),
        CurrencyInfo("CNY", "🇨🇳", Txt("Çin yuanı", "Chinese yuan")),
        CurrencyInfo("CAD", "🇨🇦", Txt("Kanada doları", "Canadian dollar")),
        CurrencyInfo("AUD", "🇦🇺", Txt("Avustralya doları", "Australian dollar")),
        CurrencyInfo("NZD", "🇳🇿", Txt("Yeni Zelanda doları", "New Zealand dollar")),
        CurrencyInfo("SEK", "🇸🇪", Txt("İsveç kronu", "Swedish krona")),
        CurrencyInfo("NOK", "🇳🇴", Txt("Norveç kronu", "Norwegian krone")),
        CurrencyInfo("DKK", "🇩🇰", Txt("Danimarka kronu", "Danish krone")),
        CurrencyInfo("PLN", "🇵🇱", Txt("Polonya zlotisi", "Polish złoty")),
        CurrencyInfo("CZK", "🇨🇿", Txt("Çek korunası", "Czech koruna")),
        CurrencyInfo("HUF", "🇭🇺", Txt("Macar forinti", "Hungarian forint")),
        CurrencyInfo("RON", "🇷🇴", Txt("Rumen leyi", "Romanian leu")),
        CurrencyInfo("BGN", "🇧🇬", Txt("Bulgar levası", "Bulgarian lev")),
        CurrencyInfo("RSD", "🇷🇸", Txt("Sırp dinarı", "Serbian dinar")),
        CurrencyInfo("GEL", "🇬🇪", Txt("Gürcü larisi", "Georgian lari")),
        CurrencyInfo("AZN", "🇦🇿", Txt("Azerbaycan manatı", "Azerbaijani manat")),
        CurrencyInfo("UAH", "🇺🇦", Txt("Ukrayna grivnası", "Ukrainian hryvnia")),
        CurrencyInfo("KZT", "🇰🇿", Txt("Kazak tengesi", "Kazakhstani tenge")),
        CurrencyInfo("IRR", "🇮🇷", Txt("İran riyali", "Iranian rial")),
        CurrencyInfo("IQD", "🇮🇶", Txt("Irak dinarı", "Iraqi dinar")),
        CurrencyInfo("EGP", "🇪🇬", Txt("Mısır lirası", "Egyptian pound")),
        CurrencyInfo("ILS", "🇮🇱", Txt("İsrail şekeli", "Israeli shekel")),
        CurrencyInfo("JOD", "🇯🇴", Txt("Ürdün dinarı", "Jordanian dinar")),
        CurrencyInfo("INR", "🇮🇳", Txt("Hindistan rupisi", "Indian rupee")),
        CurrencyInfo("PKR", "🇵🇰", Txt("Pakistan rupisi", "Pakistani rupee")),
        CurrencyInfo("KRW", "🇰🇷", Txt("Güney Kore wonu", "South Korean won")),
        CurrencyInfo("HKD", "🇭🇰", Txt("Hong Kong doları", "Hong Kong dollar")),
        CurrencyInfo("SGD", "🇸🇬", Txt("Singapur doları", "Singapore dollar")),
        CurrencyInfo("IDR", "🇮🇩", Txt("Endonezya rupisi", "Indonesian rupiah")),
        CurrencyInfo("MYR", "🇲🇾", Txt("Malezya ringgiti", "Malaysian ringgit")),
        CurrencyInfo("THB", "🇹🇭", Txt("Tayland bahtı", "Thai baht")),
        CurrencyInfo("BRL", "🇧🇷", Txt("Brezilya reali", "Brazilian real")),
        CurrencyInfo("MXN", "🇲🇽", Txt("Meksika pesosu", "Mexican peso")),
        CurrencyInfo("ARS", "🇦🇷", Txt("Arjantin pesosu", "Argentine peso")),
        CurrencyInfo("ZAR", "🇿🇦", Txt("Güney Afrika randı", "South African rand")),
        CurrencyInfo("MAD", "🇲🇦", Txt("Fas dirhemi", "Moroccan dirham")),
        CurrencyInfo("NGN", "🇳🇬", Txt("Nijerya nairası", "Nigerian naira")),
    )

    fun info(code: String): CurrencyInfo? = ALL.firstOrNull { it.code == code }

    /** Kurlarda olan para birimleri (kur yoksa hepsi). */
    fun available(rates: Map<String, Double>): List<CurrencyInfo> =
        if (rates.isEmpty()) ALL else ALL.filter { rates.containsKey(it.code) }
}
