package com.astrag.mobile.web.domain

/** A completed upload must not replace a newer photo, a deleted record or a paid receipt. */
fun canPublishQueuedPhoto(currentPath: String?, queuedPath: String, closed: Boolean = false): Boolean =
    !closed && queuedPath.isNotBlank() && currentPath == queuedPath

/** Older queued jobs lack a binding; Firestore/Storage permissions still apply to those. */
fun queuedPhotoAccountMatches(queuedUid: String?, currentUid: String?): Boolean =
    !currentUid.isNullOrBlank() && (queuedUid.isNullOrBlank() || queuedUid == currentUid)

/** Bound both axes before decoding, including very wide/tall camera images. */
fun photoDecodeSampleSize(width: Int, height: Int, maxDimension: Int = 1200): Int {
    require(maxDimension > 0)
    var sample = 1
    while ((width.toLong() + sample - 1) / sample > maxDimension ||
        (height.toLong() + sample - 1) / sample > maxDimension) {
        if (sample > Int.MAX_VALUE / 2) break
        sample *= 2
    }
    return sample
}
