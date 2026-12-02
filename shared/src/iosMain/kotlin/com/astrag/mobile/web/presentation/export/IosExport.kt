package com.astrag.mobile.web.presentation.export

import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.domain.model.Task

object IosExport {
    var tasks: ((List<Task>, (Boolean, String) -> Unit) -> Unit)? = null
    var leaves: ((List<LeaveRequest>, (Boolean, String) -> Unit) -> Unit)? = null
    var receipts: ((List<Receipt>, String, String, (Boolean, String) -> Unit) -> Unit)? = null
}
