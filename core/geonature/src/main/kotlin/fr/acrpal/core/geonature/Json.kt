package fr.acrpal.core.geonature

/**
 * Lecture et écriture JSON minimales, suffisantes pour l'API GeoNature.
 *
 * Pourquoi pas org.json ? Il n'existe que sous Android (absent des tests JVM) ; et
 * kotlinx.serialization ajouterait un plugin de compilation et une bibliothèque. Les
 * échanges ici sont petits et simples : quelques dizaines de lignes suffisent.
 *
 * Correspondance des types : objet → Map<String, Any?>, tableau → List<Any?>, chaîne →
 * String, nombre → Long (entier) ou Double, booléen → Boolean, null → null.
 */
object Json {

    /** Analyse [texte] ; lève [IllegalArgumentException] s'il n'est pas du JSON valide. */
    fun lire(texte: String): Any? {
        val l = Lecteur(texte)
        l.espaces()
        val v = l.valeur()
        l.espaces()
        require(l.i == texte.length) { "JSON : caractères en trop à la position ${l.i}" }
        return v
    }

    /** Écrit [valeur] (Map, List, String, Number, Boolean ou null) en JSON compact. */
    fun ecrire(valeur: Any?): String = StringBuilder().also { ecrire(valeur, it) }.toString()

    private fun ecrire(v: Any?, sb: StringBuilder) {
        when (v) {
            null -> sb.append("null")
            is String -> chaine(v, sb)
            is Boolean -> sb.append(v)
            is Int, is Long -> sb.append(v)
            is Number -> {
                val d = v.toDouble()
                require(d.isFinite()) { "JSON : nombre non fini" }
                sb.append(if (d == Math.rint(d) && kotlin.math.abs(d) < 1e15) d.toLong().toString() else d.toString())
            }
            is Map<*, *> -> {
                sb.append('{')
                v.entries.forEachIndexed { i, (k, x) ->
                    if (i > 0) sb.append(',')
                    chaine(k.toString(), sb); sb.append(':'); ecrire(x, sb)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                v.forEachIndexed { i, x -> if (i > 0) sb.append(','); ecrire(x, sb) }
                sb.append(']')
            }
            else -> throw IllegalArgumentException("JSON : type non pris en charge ${v::class.simpleName}")
        }
    }

    private fun chaine(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c == '\n' -> sb.append("\\n")
            c == '\r' -> sb.append("\\r")
            c == '\t' -> sb.append("\\t")
            c < ' ' -> sb.append(String.format("\\u%04x", c.code))
            else -> sb.append(c)
        }
        sb.append('"')
    }

    private class Lecteur(val t: String) {
        var i = 0

        fun espaces() { while (i < t.length && t[i].isWhitespace()) i++ }

        fun valeur(): Any? {
            require(i < t.length) { "JSON : fin inattendue" }
            return when (t[i]) {
                '{' -> objet()
                '[' -> tableau()
                '"' -> chaine()
                't' -> mot("true", true)
                'f' -> mot("false", false)
                'n' -> mot("null", null)
                else -> nombre()
            }
        }

        private fun objet(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++; espaces()
            if (t.getOrNull(i) == '}') { i++; return m }
            while (true) {
                espaces()
                require(t.getOrNull(i) == '"') { "JSON : clé attendue à la position $i" }
                val cle = chaine()
                espaces(); attendre(':'); espaces()
                m[cle] = valeur()
                espaces()
                when (t.getOrNull(i)) {
                    ',' -> i++
                    '}' -> { i++; return m }
                    else -> throw IllegalArgumentException("JSON : « , » ou « } » attendu à la position $i")
                }
            }
        }

        private fun tableau(): List<Any?> {
            val l = ArrayList<Any?>()
            i++; espaces()
            if (t.getOrNull(i) == ']') { i++; return l }
            while (true) {
                espaces(); l += valeur(); espaces()
                when (t.getOrNull(i)) {
                    ',' -> i++
                    ']' -> { i++; return l }
                    else -> throw IllegalArgumentException("JSON : « , » ou « ] » attendu à la position $i")
                }
            }
        }

        private fun chaine(): String {
            i++
            val sb = StringBuilder()
            while (true) {
                require(i < t.length) { "JSON : chaîne non terminée" }
                val c = t[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(i < t.length) { "JSON : échappement incomplet" }
                        when (val e = t[i++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                require(i + 4 <= t.length) { "JSON : \\u incomplet" }
                                sb.append(t.substring(i, i + 4).toInt(16).toChar()); i += 4
                            }
                            else -> throw IllegalArgumentException("JSON : échappement \\$e inconnu")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun nombre(): Number {
            val debut = i
            while (i < t.length && (t[i].isDigit() || t[i] in "+-.eE")) i++
            val s = t.substring(debut, i)
            require(s.isNotEmpty()) { "JSON : valeur inattendue à la position $debut" }
            return s.toLongOrNull() ?: s.toDoubleOrNull() ?: throw IllegalArgumentException("JSON : nombre invalide « $s »")
        }

        private fun mot(m: String, v: Any?): Any? {
            require(t.startsWith(m, i)) { "JSON : valeur inattendue à la position $i" }
            i += m.length
            return v
        }

        private fun attendre(c: Char) {
            require(t.getOrNull(i) == c) { "JSON : « $c » attendu à la position $i" }
            i++
        }
    }
}

// Accès commodes aux valeurs lues (null si absentes ou d'un autre type).
@Suppress("UNCHECKED_CAST")
internal fun Any?.objet(): Map<String, Any?>? = this as? Map<String, Any?>
@Suppress("UNCHECKED_CAST")
internal fun Any?.tableau(): List<Any?>? = this as? List<Any?>
internal fun Map<String, Any?>.texte(cle: String): String? = this[cle] as? String
internal fun Map<String, Any?>.entier(cle: String): Int? = when (val v = this[cle]) {
    is Number -> v.toInt()
    is String -> v.toIntOrNull()
    else -> null
}
