package com.astrag.uygulama

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform