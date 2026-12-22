package com.set.app.ui.session

data class DraftSet(
    var reps: Int,
    var weight: Double,
    var done: Boolean
)

data class DraftExercise(
    val name: String,
    val position: Int,
    val sets: MutableList<DraftSet>,
    val lastInfo: String?
)
