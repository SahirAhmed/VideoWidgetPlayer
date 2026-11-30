package com.uservideo.widgetplayer.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.uservideo.widgetplayer.R

object IconRenderer {
    fun getIconByName(name: String): ImageVector {
        return when (name) {
            "Favorite" -> Icons.Outlined.Favorite
            "Star" -> Icons.Outlined.Star
            "Home" -> Icons.Outlined.Home
            "Work" -> Icons.Outlined.Work
            "School" -> Icons.Outlined.School
            "Pets" -> Icons.Outlined.Pets
            "ShoppingBag" -> Icons.Outlined.ShoppingBag
            "Restaurant" -> Icons.Outlined.Restaurant
            "DirectionsCar" -> Icons.Outlined.DirectionsCar
            "Flight" -> Icons.Outlined.Flight
            "FitnessCenter" -> Icons.Outlined.FitnessCenter
            "MusicNote" -> Icons.Outlined.MusicNote
            "Movie" -> Icons.Outlined.Movie
            "CameraAlt" -> Icons.Outlined.CameraAlt
            "Brush" -> Icons.Outlined.Brush
            "Nature" -> Icons.Outlined.Nature
            "BeachAccess" -> Icons.Outlined.BeachAccess
            "WbSunny" -> Icons.Outlined.WbSunny
            "Celebration" -> Icons.Outlined.Celebration
            "Cake" -> Icons.Outlined.Cake
            "Group" -> Icons.Outlined.Group
            "Person" -> Icons.Outlined.Person
            "Settings" -> Icons.Outlined.Settings
            "Build" -> Icons.Outlined.Build
            "AutoStories" -> Icons.Outlined.AutoStories
            "Public" -> Icons.Outlined.Public
            "EmojiEvents" -> Icons.Outlined.EmojiEvents
            "Gamepad" -> Icons.Outlined.Gamepad
            "LocalLibrary" -> Icons.Outlined.LocalLibrary
            "Coffee" -> Icons.Outlined.Coffee
            else -> Icons.Outlined.Movie
        }
    }

    fun getDrawableIdForIcon(name: String): Int {
        return when (name) {
            "Favorite" -> R.drawable.ic_favorite
            "Star" -> R.drawable.ic_star
            "Home" -> R.drawable.ic_home
            "Work" -> R.drawable.ic_work
            "School" -> R.drawable.ic_school
            "Pets" -> R.drawable.ic_pets
            "ShoppingBag" -> R.drawable.ic_shopping_bag
            "Restaurant" -> R.drawable.ic_restaurant
            "DirectionsCar" -> R.drawable.ic_car
            "Flight" -> R.drawable.ic_flight
            "FitnessCenter" -> R.drawable.ic_fitness
            "MusicNote" -> R.drawable.ic_music
            "Movie" -> R.drawable.ic_movie
            "CameraAlt" -> R.drawable.ic_camera
            "Brush" -> R.drawable.ic_brush
            "Nature" -> R.drawable.ic_nature
            "BeachAccess" -> R.drawable.ic_beach
            "WbSunny" -> R.drawable.ic_sun
            "Celebration" -> R.drawable.ic_celebration
            "Cake" -> R.drawable.ic_cake
            "Group" -> R.drawable.ic_group
            "Person" -> R.drawable.ic_person
            "Settings" -> R.drawable.ic_settings
            "Build" -> R.drawable.ic_build
            "AutoStories" -> R.drawable.ic_book
            "Public" -> R.drawable.ic_public
            "EmojiEvents" -> R.drawable.ic_event
            "Gamepad" -> R.drawable.ic_gamepad
            "LocalLibrary" -> R.drawable.ic_library
            "Coffee" -> R.drawable.ic_coffee
            else -> R.drawable.ic_movie
        }
    }
}
