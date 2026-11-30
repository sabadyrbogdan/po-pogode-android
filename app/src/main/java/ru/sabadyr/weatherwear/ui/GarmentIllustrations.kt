package ru.sabadyr.weatherwear.ui

import ru.sabadyr.weatherwear.R

internal fun garmentPhoto(itemId: String): Int? = when (itemId) {
    "casual_tee", "sport_tee" -> R.drawable.garment_tee
    "shirt" -> R.drawable.garment_shirt
    "sport_long" -> R.drawable.garment_sport_long
    "thermal_top_light", "thermal_top_warm" -> R.drawable.garment_baselayer
    "thin_mid" -> R.drawable.garment_thin_mid
    "fleece_light", "fleece_warm" -> R.drawable.garment_fleece
    "wool_mid" -> R.drawable.garment_wool_mid
    "vest" -> R.drawable.garment_vest
    "insulated_mid" -> R.drawable.garment_insulated_mid
    "spare_jacket", "insulated_outer" -> R.drawable.garment_insulated_outer
    "wind_shell", "sport_wind" -> R.drawable.garment_wind_shell
    "training_insulated_shell", "training_wet_shell" -> R.drawable.garment_training_insulated_shell
    "softshell" -> R.drawable.garment_softshell
    "rain_shell" -> R.drawable.garment_shell
    "poncho" -> R.drawable.garment_poncho
    "demi", "rain_demi" -> R.drawable.garment_demi
    "parka", "rain_parka" -> R.drawable.garment_parka
    "rain_insulated_outer" -> R.drawable.garment_rain_insulated_outer
    "light_pants" -> R.drawable.garment_light_pants
    "sport_shorts" -> R.drawable.garment_sport_shorts
    "casual_shorts" -> R.drawable.garment_casual_shorts
    "tights" -> R.drawable.garment_tights
    "training_joggers" -> R.drawable.garment_training_joggers
    "winter_tights" -> R.drawable.garment_winter_tights
    "winter_joggers" -> R.drawable.garment_winter_joggers
    "wind_tights" -> R.drawable.garment_wind_tights
    "wind_joggers" -> R.drawable.garment_wind_joggers
    "cycling_tights" -> R.drawable.garment_cycling_tights
    "cycling_shorts" -> R.drawable.garment_cycling_shorts
    "winter_cycling_tights" -> R.drawable.garment_winter_cycling_tights
    "training_rain_pants", "cycling_rain_pants" -> R.drawable.garment_training_rain_pants
    "work_pants" -> R.drawable.garment_work_pants
    "thermal_legs_light", "thermal_legs_warm" -> R.drawable.garment_thermal_legs
    "dense_pants" -> R.drawable.garment_dense_pants
    "softshell_pants" -> R.drawable.garment_softshell_pants
    "rain_pants" -> R.drawable.garment_rain_pants
    "winter_pants" -> R.drawable.garment_winter_pants
    "rain_winter_pants" -> R.drawable.garment_rain_winter_pants
    "socks_light" -> R.drawable.garment_socks_light
    "socks_sport" -> R.drawable.garment_socks_sport
    "socks_winter_sport" -> R.drawable.garment_socks_winter_sport
    "socks_warm" -> R.drawable.garment_socks_warm
    "shoes_light" -> R.drawable.garment_shoes_light
    "running_shoes" -> R.drawable.garment_running_shoes
    "wet_running_shoes" -> R.drawable.garment_wet_running_shoes
    "winter_running_shoes" -> R.drawable.garment_winter_running_shoes
    "training_shoes" -> R.drawable.garment_training_shoes
    "wet_training_shoes" -> R.drawable.garment_wet_training_shoes
    "winter_training_shoes" -> R.drawable.garment_winter_training_shoes
    "cycling_shoes" -> R.drawable.garment_cycling_shoes
    "winter_cycling_shoes" -> R.drawable.garment_winter_cycling_shoes
    "shoes_rain" -> R.drawable.garment_shoes_rain
    "shoes_warm" -> R.drawable.garment_shoes_warm
    "shoes_warm_rain" -> R.drawable.garment_shoes_warm_rain
    "sun_hat" -> R.drawable.garment_sun_hat
    "headband" -> R.drawable.garment_headband
    "hat_light" -> R.drawable.garment_hat_light
    "hat_warm" -> R.drawable.garment_hat_warm
    "neck" -> R.drawable.garment_neck
    "gloves_light" -> R.drawable.garment_gloves_light
    "gloves_warm" -> R.drawable.garment_gloves_warm
    "rain_gloves" -> R.drawable.garment_rain_gloves
    "mittens" -> R.drawable.garment_mittens
    "rain_mittens" -> R.drawable.garment_rain_mittens
    "umbrella" -> R.drawable.garment_umbrella
    else -> null
}
