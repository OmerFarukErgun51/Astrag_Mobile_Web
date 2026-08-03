package com.astrag.mobile.web.presentation.dashboard.components

/** Cihazın bugünkü yerel tarihi: (yıl, ay [1-12], gün). */
expect fun currentDate(): Triple<Int, Int, Int>
