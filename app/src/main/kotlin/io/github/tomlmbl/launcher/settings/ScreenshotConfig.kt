package io.github.tomlmbl.launcher.settings

import io.github.tomlmbl.launcher.BuildConfig
import io.github.tomlmbl.launcher.context.Detection
import io.github.tomlmbl.launcher.context.Dock
import io.github.tomlmbl.launcher.context.DockApp
import io.github.tomlmbl.launcher.context.Profile
import io.github.tomlmbl.launcher.context.Profiles
import io.github.tomlmbl.launcher.home.Favorite
import io.github.tomlmbl.launcher.home.Favorites

/** First configuration of the `screenshots` build: its sample apps as favorites and in the three docks. */
object ScreenshotConfig {

    private val docks = mapOf(
        Profile.WORK to listOf("Mail", "Team", "Meetings"),
        Profile.HOME to listOf("Lights", "TV", "Recipes"),
        Profile.OUT to listOf("Maps", "Trains", "Wallet"),
    )

    val config = Config(
        favorites = Favorites(listOf("Browser", "Calendar", "Messages", "Music", "Notes").map { Favorite(id(it), it) }),
        profiles = Profiles(
            selected = docks.keys.toList(),
            active = Profile.WORK,
            docks = docks.mapValues { (_, apps) -> Dock(apps.map { DockApp(id(it), it) }) },
        ),
        onboarded = true,
        detection = Detection(enabled = true, acknowledged = Profile.WORK),
    )

    /** Identity of a sample app of the main user (see `AppRepository.idOf`). */
    private fun id(name: String) = "0|${BuildConfig.APPLICATION_ID}/io.github.tomlmbl.launcher.sample.$name"
}
