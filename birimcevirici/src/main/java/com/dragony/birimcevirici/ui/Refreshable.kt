package com.dragony.birimcevirici.ui

/** Fragments in MainActivity implement this; MainActivity calls it in onResume and after data changes. */
interface Refreshable {
    fun refresh()
}
