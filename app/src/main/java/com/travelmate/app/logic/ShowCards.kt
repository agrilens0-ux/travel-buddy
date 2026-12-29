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
    const val IMMIGRATION = "Airport and immigration"
    const val CHILD = "Child"

    /** The sentence of the lost-child card; the child's name, the parent's phone and the hotel are shown under it in big text. */
    const val CHILD_ENGLISH = "I am lost. Please call my parent."

    val categories = listOf(ALLERGY, MEDICAL, ADDRESS, IMMIGRATION, CHILD, EMERGENCY, MONEY)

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

        card(CHILD_ENGLISH, CHILD, "迷子になりました。親に電話してください。", "Estoy perdido. Por favor, llame a mi padre o a mi madre.", "Je suis perdu(e). Appelez mon parent, s'il vous plaît.", "Ich habe mich verirrt. Bitte rufen Sie meine Eltern an.", "Mi sono perso. Per favore, chiami un mio genitore.", "Perdi-me. Por favor, ligue para os meus pais.", "我迷路了。请给我的家长打电话。", "길을 잃었어요. 부모님께 전화해 주세요."),
        card("I am here on holiday.", IMMIGRATION, "休暇で来ました。", "Estoy aquí de vacaciones.", "Je suis ici en vacances.", "Ich bin im Urlaub hier.", "Sono qui in vacanza.", "Estou aqui de férias.", "我是来度假的。", "휴가로 왔습니다."),
        card("I am here for business.", IMMIGRATION, "仕事で来ました。", "Estoy aquí por trabajo.", "Je suis ici pour affaires.", "Ich bin geschäftlich hier.", "Sono qui per lavoro.", "Estou aqui a trabalho.", "我是来出差的。", "출장으로 왔습니다."),
        card("I have nothing to declare.", IMMIGRATION, "申告するものはありません。", "No tengo nada que declarar.", "Je n'ai rien à déclarer.", "Ich habe nichts zu verzollen.", "Non ho nulla da dichiarare.", "Não tenho nada a declarar.", "我没有需要申报的物品。", "신고할 물품이 없습니다."),
        card("I have a return ticket.", IMMIGRATION, "帰りの航空券を持っています。", "Tengo billete de vuelta.", "J'ai un billet de retour.", "Ich habe ein Rückticket.", "Ho il biglietto di ritorno.", "Tenho passagem de volta.", "我有回程机票。", "돌아가는 항공권이 있습니다."),
        card("I am travelling with my family.", IMMIGRATION, "家族と一緒に旅行しています。", "Viajo con mi familia.", "Je voyage avec ma famille.", "Ich reise mit meiner Familie.", "Viaggio con la mia famiglia.", "Estou a viajar com a minha família.", "我和家人一起旅行。", "가족과 함께 여행 중입니다."),
        card("I am staying at the hotel shown on my phone.", IMMIGRATION, "スマートフォンに表示されているホテルに泊まります。", "Me alojo en el hotel que aparece en mi teléfono.", "Je loge à l'hôtel indiqué sur mon téléphone.", "Ich wohne in dem Hotel, das auf meinem Handy steht.", "Alloggio nell'hotel indicato sul mio telefono.", "Vou ficar no hotel que aparece no meu telemóvel.", "我住在手机上显示的酒店。", "휴대폰에 표시된 호텔에 묵습니다."),

        card("Please send an ambulance. Someone is badly hurt.", EMERGENCY, "救急車をお願いします。重傷の人がいます。", "Por favor, envíen una ambulancia. Hay una persona gravemente herida.", "Envoyez une ambulance, s'il vous plaît. Quelqu'un est gravement blessé.", "Bitte schicken Sie einen Krankenwagen. Jemand ist schwer verletzt.", "Per favore, mandate un'ambulanza. Qualcuno è gravemente ferito.", "Por favor, enviem uma ambulância. Há uma pessoa gravemente ferida.", "请派救护车。有人受了重伤。", "구급차를 보내 주세요. 크게 다친 사람이 있습니다."),
        card("I cannot breathe. I need help now.", EMERGENCY, "息ができません。今すぐ助けてください。", "No puedo respirar. Necesito ayuda ahora.", "Je n'arrive pas à respirer. J'ai besoin d'aide tout de suite.", "Ich bekomme keine Luft. Ich brauche sofort Hilfe.", "Non riesco a respirare. Ho bisogno di aiuto subito.", "Não consigo respirar. Preciso de ajuda agora.", "我无法呼吸，请马上帮助我。", "숨을 쉴 수 없습니다. 지금 도와주세요."),
        card("There is a fire. Please call the fire brigade.", EMERGENCY, "火事です。消防車を呼んでください。", "Hay un incendio. Por favor, llamen a los bomberos.", "Il y a un incendie. Appelez les pompiers, s'il vous plaît.", "Es brennt. Bitte rufen Sie die Feuerwehr.", "C'è un incendio. Per favore, chiamate i vigili del fuoco.", "Há um incêndio. Por favor, chamem os bombeiros.", "着火了，请叫消防队。", "불이 났습니다. 소방서에 연락해 주세요."),
        card("My bag was stolen. I need to report it to the police.", EMERGENCY, "かばんを盗まれました。警察に届け出たいです。", "Me han robado el bolso. Necesito denunciarlo a la policía.", "On m'a volé mon sac. Je dois le signaler à la police.", "Mir wurde meine Tasche gestohlen. Ich möchte es der Polizei melden.", "Mi hanno rubato la borsa. Devo denunciarlo alla polizia.", "Roubaram-me a mala. Preciso de o comunicar à polícia.", "我的包被偷了，我要向警察报案。", "가방을 도난당했습니다. 경찰에 신고해야 합니다."),
        card("I lost my passport. I need to contact my embassy.", EMERGENCY, "パスポートをなくしました。大使館に連絡する必要があります。", "He perdido mi pasaporte. Necesito contactar con mi embajada.", "J'ai perdu mon passeport. Je dois contacter mon ambassade.", "Ich habe meinen Reisepass verloren. Ich muss meine Botschaft kontaktieren.", "Ho perso il passaporto. Devo contattare la mia ambasciata.", "Perdi o meu passaporte. Preciso de contactar a minha embaixada.", "我的护照丢了，我需要联系我的大使馆。", "여권을 잃어버렸습니다. 대사관에 연락해야 합니다."),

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
