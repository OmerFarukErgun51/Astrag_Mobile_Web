package com.astrag.mobile.web.domain

/** An acknowledgement belongs to the submitted draft, not text typed while it was sending. */
fun messageDraftAfterSend(currentDraft: String, submittedDraft: String, succeeded: Boolean): String =
    if (succeeded && currentDraft == submittedDraft) "" else currentDraft
