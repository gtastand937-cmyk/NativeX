package com.example.ui

import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable data object Home : AppRoute
    @Serializable data object Projects : AppRoute
    @Serializable data object FileManager : AppRoute
    @Serializable data object Convert : AppRoute
    @Serializable data object Build : AppRoute
    @Serializable data object ApkManager : AppRoute
    @Serializable data object Settings : AppRoute
}
