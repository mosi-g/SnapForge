package com.mosi.snapforge.data

enum class AppLanguage(val key: String) {
    FA("fa"),
    EN("en");

    companion object {
        fun fromKey(key: String?): AppLanguage =
            entries.firstOrNull { it.key == key } ?: FA
    }
}
