package com.github.m9w.plugins

import kotlin.script.experimental.api.ScriptDiagnostic
import kotlin.script.experimental.api.ScriptDiagnostic.Severity.DEBUG
import kotlin.script.experimental.api.ScriptDiagnostic.Severity.ERROR
import kotlin.script.experimental.api.ScriptDiagnostic.Severity.FATAL
import kotlin.script.experimental.api.ScriptDiagnostic.Severity.INFO
import kotlin.script.experimental.api.ScriptDiagnostic.Severity.WARNING

data class DiagnosticMarker(val severity: Int, val message: String, val startLineNumber: Int, val startColumn: Int, val endLineNumber: Int, val endColumn: Int) {
    constructor(value: ScriptDiagnostic) : this(when(value.severity) { DEBUG -> 1; INFO -> 2; WARNING -> 4; ERROR, FATAL -> 8 }, value.message, value.location?.start?.line ?: 0, value.location?.start?.col ?: 0, value.location?.start?.col ?: 0, value.location?.start?.col ?: 0)
}