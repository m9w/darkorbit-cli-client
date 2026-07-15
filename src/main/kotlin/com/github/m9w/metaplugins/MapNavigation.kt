package com.github.m9w.metaplugins

import com.github.m9w.feature.Classifier
import com.github.m9w.game.entities.GameMap

interface MapNavigation : Classifier<MapNavigation> {
    fun travelTo(destination: GameMap)
    fun interrupt()
}