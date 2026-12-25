package com.dragony.birimcevirici.ui

import com.dragony.birimcevirici.data.Saved

/** Sekmeler arası istekler (sık kullanılandan açma, hesap sonucunu gönderme). Hedef sekme açılınca okur ve siler. */
object Nav {
    var unitPair: Saved.Pair? = null
    var unitValue: Double? = null
    var currencyPair: Saved.Pair? = null
    var currencyValue: Double? = null
}
