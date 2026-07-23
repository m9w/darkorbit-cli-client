package com.github.m9w.feature.suspend

import com.github.m9w.feature.Future

interface SuspendFlow<T> {
    fun getFuture(): Future<T>
    fun schedule(future: Future<T>)
}