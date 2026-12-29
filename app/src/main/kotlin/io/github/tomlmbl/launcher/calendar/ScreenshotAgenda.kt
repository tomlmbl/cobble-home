package io.github.tomlmbl.launcher.calendar

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Sample events for the `screenshots` build, over the days that follow the displayed one. */
object ScreenshotAgenda {

    fun events(now: Long): List<Occurrence> {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun at(day: Long, time: String) = today.plusDays(day).atTime(LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli()
        fun utc(day: Long) = today.plusDays(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return listOf(
            Occurrence(1, at(1, "20:00"), at(1, "23:00"), allDay = false, declined = false, title = "Concert"),
            Occurrence(2, at(3, "11:30"), at(3, "13:00"), allDay = false, declined = false, title = "Family brunch"),
            Occurrence(3, at(3, "18:11"), at(3, "19:34"), allDay = false, declined = false, title = "Train to Paris"),
            Occurrence(4, utc(5), utc(6), allDay = true, declined = false, title = "Team offsite"),
            Occurrence(5, at(6, "19:00"), at(6, "20:30"), allDay = false, declined = false, title = "Climbing with Alex"),
        )
    }
}
