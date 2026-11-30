package vn.edu.se405.arvocabulary

data class VocabularyEntry(val word: String, val ipa: String, val meaning: String)

/** British pronunciation (Cambridge/Oxford learner dictionaries) for the five demo classes. */
private val DEMO_VOCABULARY = listOf(
    VocabularyEntry("bottle", "/ˈbɒt.əl/", "cái chai"),
    VocabularyEntry("cup", "/kʌp/", "cái cốc"),
    VocabularyEntry("book", "/bʊk/", "quyển sách"),
    VocabularyEntry("chair", "/tʃeə/", "cái ghế"),
    VocabularyEntry("laptop", "/ˈlæp.tɒp/", "máy tính xách tay"),
).associateBy { it.word }

fun vocabularyFor(word: String): VocabularyEntry = DEMO_VOCABULARY[word] ?: VocabularyEntry(word, "", "")
