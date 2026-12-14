package com.anyweb.gecko.data.db

import androidx.room.TypeConverter

class Converters {

    @TypeConverter
    fun userAgentModeToString(mode: UserAgentMode): String = mode.name

    @TypeConverter
    fun stringToUserAgentMode(value: String): UserAgentMode =
        runCatching { UserAgentMode.valueOf(value) }.getOrDefault(UserAgentMode.DESKTOP)
}
