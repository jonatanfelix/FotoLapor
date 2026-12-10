package com.fotolapor.poc.report

enum class AppThemeMode(
    val preferenceValue: String,
    val title: String,
    val description: String,
) {
    SYSTEM("system", "Sesuai perangkat", "Mengikuti tema terang atau gelap perangkat."),
    LIGHT("light", "Terang", "Selalu gunakan tampilan terang."),
    DARK("dark", "Gelap", "Selalu gunakan tampilan gelap."),
    ;

    companion object {
        fun fromPreferenceValue(value: String?): AppThemeMode =
            values().firstOrNull { it.preferenceValue == value } ?: SYSTEM
    }
}
