package com.astrag.mobile.web

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform