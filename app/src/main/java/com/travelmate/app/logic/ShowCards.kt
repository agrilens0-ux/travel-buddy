package com.travelmate.app.logic

/**
 * Fixed sentences for "Show this to a local" that are NOT in the 80 phrasebook sentences (allergy variants, medical, address, emergency, money).
 *
 * The local text below was written by the app's assistant and has NOT yet been reviewed by native speakers (ja, es, fr, de, it, pt, zh, ko).
 * Have each language checked before launch. Wording avoids gender ("Tengo diabetes", "Ich habe Diabetes") where the language would otherwise
 * force a choice. Does not touch [PhrasebookData] or [CuratedPhrases], which are shared with the iPhone app.
 */
data class ShowCard(val english: String, val category: String, val local: Map<String, String>)

object ShowCards {
    const val ALLERGY = "Allergy"
    const val MEDICAL = "Medical"
    const val ADDRESS = "Address"
    const val EMERGENCY = "Emergency"
    const val MONEY = "Money"

    val categories = listOf(ALLERGY, MEDICAL, ADDRESS, EMERGENCY, MONEY)

    /** The 8 languages every card must have text for. */
    val languages = listOf("ja", "es", "fr", "de", "it", "pt", "zh", "ko")

    /** The English sentence of the address card: the traveller's typed address is shown under its local text. */
    const val ADDRESS_ENGLISH = "Please take me to this address."

    private fun card(en: String, cat: String, ja: String, es: String, fr: String, de: String, it: String, pt: String, zh: String, ko: String) =
        ShowCard(en, cat, mapOf("ja" to ja, "es" to es, "fr" to fr, "de" to de, "it" to it, "pt" to pt, "zh" to zh, "ko" to ko))

    /** One allergy card; each argument is the allergen as it follows the language's "I am allergic to" (with article or preposition where needed). */
    private fun allergy(en: String, ja: String, es: String, fr: String, de: String, it: String, pt: String, zh: String, ko: String) = card(
        "I am allergic to $en. Please make sure my food has none.", ALLERGY,
        "${ja}アレルギーがあります。料理に入っていないようにしてください。",
        "Tengo alergia a $es. Por favor, asegúrese de que mi comida no lleve nada de eso.",
        "Je suis allergique $fr. Veuillez vous assurer que mon repas n'en contient pas.",
        "Ich bin allergisch gegen $de. Bitte stellen Sie sicher, dass mein Essen nichts davon enthält.",
        "Ho un'allergia $it. Per favore, si assicuri che il mio cibo non ne contenga.",
        "Tenho alergia a $pt. Por favor, certifique-se de que a minha comida não tem nada disso.",
        "我对${zh}过敏。请确保我的食物里没有。",
        "저는 $ko 알레르기가 있습니다. 제 음식에 들어가지 않도록 해 주세요.",
    )

    val all: List<ShowCard> = listOf(
        allergy("peanuts", "ピーナッツ", "los cacahuetes", "aux arachides", "Erdnüsse", "alle arachidi", "amendoim", "花生", "땅콩"),
        allergy("nuts", "ナッツ類", "los frutos secos", "aux fruits à coque", "Nüsse", "alla frutta a guscio", "frutos secos", "坚果", "견과류"),
        allergy("gluten", "グルテン", "el gluten", "au gluten", "Gluten", "al glutine", "glúten", "麸质", "글루텐"),
        allergy("shellfish", "甲殻類・貝類", "el marisco", "aux fruits de mer", "Schalentiere und Meeresfrüchte", "ai crostacei e ai molluschi", "marisco", "贝类海鲜", "갑각류와 조개류"),
        allergy("dairy", "乳製品", "los lácteos", "aux produits laitiers", "Milchprodukte", "ai latticini", "laticínios", "乳制品", "유제품"),

        card("I need a doctor.", MEDICAL, "医者が必要です。", "Necesito un médico.", "J'ai besoin d'un médecin.", "Ich brauche einen Arzt.", "Ho bisogno di un medico.", "Preciso de um médico.", "我需要医生。", "의사가 필요합니다."),
        card("I am diabetic.", MEDICAL, "私は糖尿病です。", "Tengo diabetes.", "Je suis diabétique.", "Ich habe Diabetes.", "Ho il diabete.", "Tenho diabetes.", "我有糖尿病。", "저는 당뇨병이 있습니다."),
        card("I am allergic to penicillin.", MEDICAL, "ペニシリンアレルギーがあります。", "Tengo alergia a la penicilina.", "Je suis allergique à la pénicilline.", "Ich bin allergisch gegen Penicillin.", "Ho un'allergia alla penicillina.", "Tenho alergia a penicilina.", "我对青霉素过敏。", "저는 페니실린 알레르기가 있습니다."),

        card(ADDRESS_ENGLISH, ADDRESS, "この住所までお願いします。", "Por favor, lléveme a esta dirección.", "Veuillez m'emmener à cette adresse.", "Bitte bringen Sie mich zu dieser Adresse.", "Per favore, mi porti a questo indirizzo.", "Por favor, leve-me a este endereço.", "请带我去这个地址。", "이 주소로 데려다 주세요."),

        card("Please call the police.", EMERGENCY, "警察を呼んでください。", "Por favor, llame a la policía.", "Appelez la police, s'il vous plaît.", "Bitte rufen Sie die Polizei.", "Per favore, chiami la polizia.", "Por favor, chame a polícia.", "请报警。", "경찰을 불러 주세요."),
        card("Please call an ambulance.", EMERGENCY, "救急車を呼んでください。", "Por favor, llame a una ambulancia.", "Appelez une ambulance, s'il vous plaît.", "Bitte rufen Sie einen Krankenwagen.", "Per favore, chiami un'ambulanza.", "Por favor, chame uma ambulância.", "请叫救护车。", "구급차를 불러 주세요."),
        card("I am lost.", EMERGENCY, "道に迷いました。", "Me he perdido.", "Je me suis perdu(e).", "Ich habe mich verirrt.", "Mi sono perso/a.", "Perdi-me.", "我迷路了。", "길을 잃었어요."),

        card("Cheaper, please.", MONEY, "もう少し安くしてください。", "Más barato, por favor.", "Moins cher, s'il vous plaît.", "Billiger, bitte.", "Più economico, per favore.", "Mais barato, por favor.", "便宜一点，好吗？", "좀 깎아 주세요."),
        card("I have no cash.", MONEY, "現金がありません。", "No tengo efectivo.", "Je n'ai pas d'argent liquide.", "Ich habe kein Bargeld.", "Non ho contanti.", "Não tenho dinheiro vivo.", "我没有现金。", "현금이 없습니다."),
    )

    fun inCategory(category: String): List<ShowCard> = all.filter { it.category == category }

    /** Local text for a card sentence, or the phrasebook table if the sentence is one of the 80. Null when there is none. */
    fun local(lang: String, english: String): String? =
        all.firstOrNull { it.english == english }?.local?.get(lang) ?: CuratedPhrases.lookup(lang, english)

    /** Languages that have hand-written text, so they work with no language pack. */
    fun hasText(lang: String): Boolean = lang in languages
}
