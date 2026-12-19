package com.example.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

data class LuaValidationResult(
    val valid: Boolean,
    val issues: List<String>,
    val warnings: List<String>
)

data class LuaRunResult(
    val logs: List<String>,
    val returnValue: String?,
    val variables: Map<String, String>
)

/**
 * Pure-Kotlin safe Lua syntax highlighter, static validator, and sandboxed preview interpreter.
 * Does NOT use native code or dynamic code loading (100% Google Play compliant).
 */
object LuaEngine {
    private val keywords = setOf(
        "and", "break", "do", "else", "elseif", "end", "false", "for",
        "function", "goto", "if", "in", "local", "nil", "not", "or",
        "repeat", "return", "then", "true", "until", "while"
    )

    private val builtins = setOf(
        "print", "tostring", "tonumber", "type", "pairs", "ipairs",
        "string", "math", "table", "assert", "error"
    )

    private val blockedTokens = listOf(
        "os.execute", "io.popen", "loadstring", "loadfile", "dofile", "require(\"ffi\")", "package.loadlib"
    )

    fun highlight(code: String): AnnotatedString {
        val commentColor = Color(0xFF64748B)
        val keywordColor = Color(0xFF00E5FF)
        val stringColor = Color(0xFF00E676)
        val numberColor = Color(0xFFFFB300)
        val builtinColor = Color(0xFFA78BFA)
        val normalColor = Color(0xFFE2E8F0)

        return buildAnnotatedString {
            var i = 0
            while (i < code.length) {
                val c = code[i]
                when {
                    c == '-' && i + 1 < code.length && code[i + 1] == '-' -> {
                        val end = code.indexOf('\n', i).let { if (it == -1) code.length else it }
                        withStyle(SpanStyle(color = commentColor)) {
                            append(code.substring(i, end))
                        }
                        i = end
                    }
                    c == '"' || c == '\'' -> {
                        val quote = c
                        var j = i + 1
                        while (j < code.length) {
                            if (code[j] == '\\' && j + 1 < code.length) {
                                j += 2
                                continue
                            }
                            if (code[j] == quote) {
                                j++
                                break
                            }
                            j++
                        }
                        withStyle(SpanStyle(color = stringColor)) {
                            append(code.substring(i, j.coerceAtMost(code.length)))
                        }
                        i = j
                    }
                    c.isDigit() -> {
                        var j = i
                        while (j < code.length && (code[j].isDigit() || code[j] == '.')) j++
                        withStyle(SpanStyle(color = numberColor)) {
                            append(code.substring(i, j))
                        }
                        i = j
                    }
                    c.isLetter() || c == '_' -> {
                        var j = i
                        while (j < code.length && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                        val word = code.substring(i, j)
                        when {
                            word in keywords -> withStyle(
                                SpanStyle(color = keywordColor, fontWeight = FontWeight.Bold)
                            ) { append(word) }
                            word in builtins -> withStyle(SpanStyle(color = builtinColor)) { append(word) }
                            else -> withStyle(SpanStyle(color = normalColor)) { append(word) }
                        }
                        i = j
                    }
                    else -> {
                        withStyle(SpanStyle(color = normalColor)) { append(c) }
                        i++
                    }
                }
            }
        }
    }

    fun validate(code: String): LuaValidationResult {
        val issues = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (code.isBlank()) {
            return LuaValidationResult(false, listOf("Script is empty."), emptyList())
        }

        // Strip comments and string literals before counting structural tokens
        val sanitized = stripCommentsAndStrings(code)
        var openParens = 0
        var openBraces = 0
        var openBrackets = 0
        for (ch in sanitized) {
            when (ch) {
                '(' -> openParens++
                ')' -> openParens--
                '{' -> openBraces++
                '}' -> openBraces--
                '[' -> openBrackets++
                ']' -> openBrackets--
            }
        }
        if (openParens != 0) issues.add("Unbalanced parentheses (diff: $openParens).")
        if (openBraces != 0) issues.add("Unbalanced curly braces (diff: $openBraces).")
        if (openBrackets != 0) issues.add("Unbalanced square brackets (diff: $openBrackets).")

        val tokens = Regex("\\b[a-zA-Z_][a-zA-Z0-9_]*\\b").findAll(sanitized).map { it.value }.toList()
        var blockOpens = 0
        var blockCloses = 0
        for (tok in tokens) {
            when (tok) {
                "function", "if", "for", "while" -> blockOpens++
                "end" -> blockCloses++
            }
        }
        if (blockOpens != blockCloses) {
            issues.add("Block mismatch: found $blockOpens opener(s) and $blockCloses 'end' keyword(s).")
        }

        for (blocked in blockedTokens) {
            if (code.contains(blocked)) {
                warnings.add("Sandbox policy blocks unsafe call: $blocked")
            }
        }

        return LuaValidationResult(issues.isEmpty(), issues, warnings)
    }

    /**
     * Sandboxed preview runner supporting local assignments, simple print(), arithmetic,
     * string concatenation (..), and return values.
     */
    fun runPreview(code: String): LuaRunResult {
        val logs = mutableListOf<String>()
        val vars = linkedMapOf<String, String>()
        var returnVal: String? = null

        val lines = code.lines()
        var skipUntilEnd = 0
        for (rawLine in lines) {
            val line = stripInlineComment(rawLine).trim()
            if (line.isEmpty()) continue

            if (line.startsWith("local function ") || line.startsWith("function ")) {
                skipUntilEnd++
                val fnName = line.substringAfter("function ").substringBefore("(").trim()
                logs.add("[sandbox] registered function $fnName()")
                continue
            }
            if (skipUntilEnd > 0) {
                if (line == "end" || line.endsWith(" end")) skipUntilEnd--
                continue
            }

            if (blockedTokens.any { line.contains(it) }) {
                logs.add("[blocked] Unsafe API call skipped in sandbox: $line")
                continue
            }

            when {
                line.startsWith("local ") -> {
                    val rest = line.removePrefix("local ").trim()
                    val eqIdx = rest.indexOf('=')
                    if (eqIdx > 0) {
                        val name = rest.substring(0, eqIdx).trim()
                        val expr = rest.substring(eqIdx + 1).trim()
                        vars[name] = evalExpr(expr, vars)
                    }
                }
                line.startsWith("print(") && line.endsWith(")") -> {
                    val inner = line.removePrefix("print(").removeSuffix(")").trim()
                    val evaluated = evalExpr(inner, vars)
                    logs.add(evaluated)
                }
                line.startsWith("return ") -> {
                    val expr = line.removePrefix("return ").trim()
                    returnVal = evalExpr(expr, vars)
                    logs.add("[return] $returnVal")
                }
                line.contains("=") && !line.contains("==") -> {
                    val eqIdx = line.indexOf('=')
                    val name = line.substring(0, eqIdx).trim()
                    val expr = line.substring(eqIdx + 1).trim()
                    if (name.matches(Regex("[a-zA-Z_][a-zA-Z0-9_]*"))) {
                        vars[name] = evalExpr(expr, vars)
                    }
                }
            }
        }

        if (logs.isEmpty()) {
            logs.add("[sandbox] Parsed cleanly with ${vars.size} variable(s).")
        }
        return LuaRunResult(logs, returnVal, vars)
    }

    private fun evalExpr(expr: String, vars: Map<String, String>): String {
        val trimmed = expr.trim()
        // Handle simple Lua string concatenation outside quotes
        val concatParts = splitByConcat(trimmed)
        if (concatParts.size > 1) {
            return concatParts.joinToString("") { evalAtom(it.trim(), vars) }
        }
        return evalAtom(trimmed, vars)
    }

    private fun evalAtom(atom: String, vars: Map<String, String>): String {
        val s = atom.trim().removeSurrounding("(", ")")
        if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
            return s.substring(1, s.length - 1)
        }
        if (s.toDoubleOrNull() != null) return s
        if (s == "true" || s == "false" || s == "nil") return s
        if (s in vars) return vars[s] ?: ""

        // Simple multiplication / addition on known numeric literals or vars
        val mulParts = s.split("*")
        if (mulParts.size == 2) {
            val a = resolveNumber(mulParts[0], vars)
            val b = resolveNumber(mulParts[1], vars)
            if (a != null && b != null) return formatNum(a * b)
        }
        val addParts = s.split("+")
        if (addParts.size == 2) {
            val a = resolveNumber(addParts[0], vars)
            val b = resolveNumber(addParts[1], vars)
            if (a != null && b != null) return formatNum(a + b)
        }
        val subParts = s.split("-")
        if (subParts.size == 2 && subParts[0].isNotBlank()) {
            val a = resolveNumber(subParts[0], vars)
            val b = resolveNumber(subParts[1], vars)
            if (a != null && b != null) return formatNum(a - b)
        }
        return s
    }

    private fun resolveNumber(token: String, vars: Map<String, String>): Double? {
        val t = token.trim()
        return t.toDoubleOrNull() ?: vars[t]?.toDoubleOrNull()
    }

    private fun formatNum(d: Double): String =
        if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()

    private fun splitByConcat(input: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuote: Char? = null
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (inQuote != null) {
                cur.append(c)
                if (c == inQuote && input.getOrNull(i - 1) != '\\') inQuote = null
                i++
                continue
            }
            if (c == '"' || c == '\'') {
                inQuote = c
                cur.append(c)
                i++
                continue
            }
            if (c == '.' && input.getOrNull(i + 1) == '.') {
                result.add(cur.toString())
                cur.clear()
                i += 2
                continue
            }
            cur.append(c)
            i++
        }
        result.add(cur.toString())
        return result
    }

    private fun stripInlineComment(line: String): String {
        var inQuote: Char? = null
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQuote != null) {
                if (c == inQuote && line.getOrNull(i - 1) != '\\') inQuote = null
            } else {
                if (c == '"' || c == '\'') inQuote = c
                else if (c == '-' && line.getOrNull(i + 1) == '-') return line.substring(0, i)
            }
            i++
        }
        return line
    }

    private fun stripCommentsAndStrings(code: String): String {
        val sb = StringBuilder(code.length)
        var i = 0
        while (i < code.length) {
            val c = code[i]
            if (c == '-' && code.getOrNull(i + 1) == '-') {
                val end = code.indexOf('\n', i).let { if (it == -1) code.length else it }
                i = end
            } else if (c == '"' || c == '\'') {
                val q = c
                i++
                while (i < code.length) {
                    if (code[i] == '\\') {
                        i += 2
                        continue
                    }
                    if (code[i] == q) {
                        i++
                        break
                    }
                    i++
                }
                sb.append(' ')
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
