package com.example.ui.model

import android.content.Context

enum class VehicleType {
    CAR,
    MOTORCYCLE,
    BOTH;

    val includesCar: Boolean
        get() = this == CAR || this == BOTH

    val includesMotorcycle: Boolean
        get() = this == MOTORCYCLE || this == BOTH

    val isMotorcycleOnly: Boolean
        get() = this == MOTORCYCLE

    companion object {
        fun fromSelection(carSelected: Boolean, motorcycleSelected: Boolean): VehicleType = when {
            carSelected && motorcycleSelected -> BOTH
            motorcycleSelected -> MOTORCYCLE
            else -> CAR
        }

        fun fromStorageKey(raw: String?): VehicleType = when (raw?.uppercase()) {
            "MOTORCYCLE" -> MOTORCYCLE
            "BOTH" -> BOTH
            else -> CAR
        }
    }
}

object VehicleTypePrefs {
    private const val PREFS_NAME = "pixel_parking_prefs"
    private const val KEY_VEHICLE_TYPE = "selected_vehicle_type"
    private const val KEY_VEHICLE_PROMPT_SHOWN_V1 = "vehicle_selection_prompt_shown_v1"

    fun getVehicleType(context: Context): VehicleType {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return VehicleType.fromStorageKey(prefs.getString(KEY_VEHICLE_TYPE, VehicleType.CAR.name))
    }

    fun saveVehicleType(context: Context, type: VehicleType) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VEHICLE_TYPE, type.name)
            .putBoolean(KEY_VEHICLE_PROMPT_SHOWN_V1, true)
            .apply()
    }

    fun hasShownInitialPrompt(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_VEHICLE_PROMPT_SHOWN_V1, false)
    }

    fun markInitialPromptShown(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_VEHICLE_PROMPT_SHOWN_V1, true)
            .apply()
    }
}
