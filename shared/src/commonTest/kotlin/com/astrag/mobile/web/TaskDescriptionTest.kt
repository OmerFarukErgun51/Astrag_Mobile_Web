package com.astrag.mobile.web

import com.astrag.mobile.web.domain.model.taskDescriptionFromStorage
import kotlin.test.Test
import kotlin.test.assertEquals

class TaskDescriptionTest {
    @Test fun ordinaryDescriptionsRemainUnchanged() {
        for (text in listOf("", "Kablo çekimi", "Task(id= açıklamalı iş", "Not: , location= metni korunur")) {
            assertEquals(text, taskDescriptionFromStorage(text))
        }
    }

    @Test fun legacySwiftObjectDescriptionIsRecoveredWithoutTheOtherTaskFields() {
        val legacy = "Task(id=t1, projectId=p1, categoryId=c1, description=Kablo çekimi\nikinci satır, location=İstasyon, assigneeEmail=engineer@example.invalid)"
        assertEquals("Kablo çekimi\nikinci satır", taskDescriptionFromStorage(legacy))
    }
}
