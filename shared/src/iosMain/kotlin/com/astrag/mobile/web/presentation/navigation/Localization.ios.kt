package com.astrag.mobile.web.presentation.navigation

actual suspend fun translateText(text: String, targetLang: String): String {
    return "[EN] $text"
}
