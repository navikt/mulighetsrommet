package no.nav.mulighetsrommet.maam.dto

import kotlinx.serialization.Serializable

@Serializable
data class ScheduleTaskResponse(
    val id: String,
)

@Serializable
data class ExecutedTaskResponse(
    val message: String,
)
