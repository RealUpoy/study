package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Biotech
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Science
import androidx.compose.ui.graphics.vector.ImageVector

data class SubjectIconOption(val key: String, val icon: ImageVector)

val SubjectIconOptions = listOf(
    SubjectIconOption("menu_book", Icons.Outlined.MenuBook),
    SubjectIconOption("calculate", Icons.Outlined.Calculate),
    SubjectIconOption("functions", Icons.Outlined.Functions),
    SubjectIconOption("science", Icons.Outlined.Science),
    SubjectIconOption("biotech", Icons.Outlined.Biotech),
    SubjectIconOption("code", Icons.Outlined.Code),
    SubjectIconOption("history_edu", Icons.Outlined.HistoryEdu),
    SubjectIconOption("language", Icons.Outlined.Language),
    SubjectIconOption("psychology", Icons.Outlined.Psychology),
    SubjectIconOption("public", Icons.Outlined.Public),
    SubjectIconOption("account_balance", Icons.Outlined.AccountBalance),
    SubjectIconOption("draw", Icons.Outlined.Draw),
)

fun resolveSubjectIcon(key: String?): ImageVector =
    SubjectIconOptions.firstOrNull { it.key == key }?.icon ?: Icons.Outlined.MenuBook
