package com.github.m9w.metaplugins

import com.github.m9w.feature.Classifier
import com.github.m9w.game.Point

interface PathTracer : Classifier<PathTracer> {
    fun onChange()
    fun traceTo(destination: Point): List<Point>
}