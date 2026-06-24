package com.example.numisedge

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Main : NavKey
@Serializable data object Scanner : NavKey
@Serializable data object Inventory : NavKey
@Serializable data object Warning : NavKey
