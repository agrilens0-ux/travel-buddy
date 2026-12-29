package com.travelmate.app.logic

/**
 * Hand-written translations of the 80 phrasebook sentences, used BEFORE the offline machine translator.
 *
 * Why: the on-phone translator is good for free text but got everyday travel phrases wrong in testing ("A table for two" came back as
 * "two tables", "The bill, please" as "receipt, please", and one phrase came back unchanged). Short, fixed, high-stakes sentences are
 * better as reviewed text. A curated sentence also works when the language pack is not downloaded.
 *
 * Only English to another language. Keys are the exact phrasebook sentences ([PhrasebookData]); lookup ignores case, spaces and the final
 * punctuation, so the Type screen finds "the bill please" too. Languages are added one table at a time: a language with no table here
 * simply keeps using the machine translator.
 *
 * STATUS: Japanese was written by the app's assistant and has NOT yet been checked by a native speaker. Have it reviewed before launch
 * (see docs/LAUNCH-CHECKLIST.md) and add more languages the same way.
 */
object CuratedPhrases {
    /** Language codes that have a table. */
    val languages: Set<String> get() = tables.keys

    fun lookup(lang: String, english: String): String? = tables[lang]?.get(key(english))

    /** The languages to offer for the phrase lists: the downloaded packs first, then every language that has hand-written phrases (these need no download). */
    fun choices(downloaded: Collection<String>): List<String> = downloaded.distinct().sorted() + languages.filter { it !in downloaded }.sortedBy { com.travelmate.app.lang.LangData.name(it) }

    /** What a table must contain: every phrasebook sentence, normalised. Used by the tests. */
    fun missing(lang: String): List<String> {
        val t = tables[lang] ?: return PhrasebookData.all()
        return PhrasebookData.all().filter { key(it) !in t }
    }

    internal fun key(text: String): String =
        text.lowercase().replace(Regex("""[\s]+"""), " ").trim().trimEnd('.', '!', '?', ',', ' ')
            .replace(Regex("""[,]"""), "")

    internal fun table(vararg pairs: Pair<String, String>): Map<String, String> = pairs.associate { key(it.first) to it.second }

    private val ja = table(
        // Basics
        "Hello" to "こんにちは",
        "Thank you" to "ありがとうございます",
        "Please" to "お願いします",
        "Excuse me" to "すみません",
        "Sorry" to "ごめんなさい",
        "Yes" to "はい",
        "No" to "いいえ",
        "I don't understand" to "わかりません",
        "Do you speak English?" to "英語を話せますか？",
        "Please speak slowly" to "ゆっくり話してください",
        // Food
        "A table for two, please" to "2名です。お願いします。",
        "The menu, please" to "メニューをお願いします。",
        "What do you recommend?" to "おすすめは何ですか？",
        "I am vegetarian" to "私はベジタリアンです。",
        "No meat, please" to "肉は入れないでください。",
        "I am allergic to peanuts" to "ピーナッツアレルギーがあります。",
        "Water, please" to "お水をお願いします。",
        "The bill, please" to "お会計をお願いします。",
        "It is delicious" to "おいしいです。",
        "Is this spicy?" to "これは辛いですか？",
        // Getting around
        "Where is the bathroom?" to "トイレはどこですか？",
        "Where is the train station?" to "駅はどこですか？",
        "How much to this address?" to "この住所までいくらですか？",
        "Please use the meter" to "メーターを使ってください。",
        "Stop here, please" to "ここで止めてください。",
        "Is this the right bus?" to "このバスで合っていますか？",
        "How far is it?" to "どれくらいの距離ですか？",
        "Can you show me on the map?" to "地図で教えていただけますか？",
        "One ticket, please" to "切符を1枚お願いします。",
        "Where is the airport?" to "空港はどこですか？",
        // Hotel
        "I have a reservation" to "予約しています。",
        "Do you have a room?" to "空いている部屋はありますか？",
        "What time is check-out?" to "チェックアウトは何時ですか？",
        "Is breakfast included?" to "朝食は付いていますか？",
        "The Wi-Fi password, please" to "Wi-Fiのパスワードを教えてください。",
        "The air conditioning is not working" to "エアコンが動きません。",
        "I need an extra towel" to "タオルをもう1枚お願いします。",
        "Can you call a taxi?" to "タクシーを呼んでいただけますか？",
        "Can I leave my luggage here?" to "荷物を預かっていただけますか？",
        "I lost my key" to "鍵をなくしました。",
        // Shopping
        "How much is this?" to "これはいくらですか？",
        "That is too expensive" to "高すぎます。",
        "Can you give a discount?" to "安くなりますか？",
        "I will take it" to "これをください。",
        "Do you take cards?" to "カードは使えますか？",
        "Do you have a smaller size?" to "もっと小さいサイズはありますか？",
        "Can I try this on?" to "試着してもいいですか？",
        "Where can I find a pharmacy?" to "薬局はどこですか？",
        "I am just looking" to "見ているだけです。",
        "Can I have a bag?" to "袋をいただけますか？",
        // Emergency
        "I need help" to "助けてください。",
        "Please call the police" to "警察を呼んでください。",
        "Please call an ambulance" to "救急車を呼んでください。",
        "I need a doctor" to "医者が必要です。",
        "I am lost" to "道に迷いました。",
        "I lost my passport" to "パスポートをなくしました。",
        "I have been robbed" to "盗難に遭いました。",
        "I feel sick" to "気分が悪いです。",
        "Where is the nearest hospital?" to "一番近い病院はどこですか？",
        "I need to go to the embassy" to "大使館に行く必要があります。",
        // Health
        "I have a fever" to "熱があります。",
        "I have a headache" to "頭が痛いです。",
        "My stomach hurts" to "お腹が痛いです。",
        "It hurts here" to "ここが痛いです。",
        "I am allergic to penicillin" to "ペニシリンアレルギーがあります。",
        "I take this medicine every day" to "この薬を毎日飲んでいます。",
        "I am diabetic" to "糖尿病です。",
        "I need a pharmacy" to "薬局に行きたいです。",
        "I feel dizzy" to "めまいがします。",
        "Do you have something for pain?" to "痛み止めはありますか？",
        // Business
        "Nice to meet you" to "はじめまして。よろしくお願いします。",
        "Here is my business card" to "名刺をどうぞ。",
        "Thank you for your time" to "お時間をいただき、ありがとうございます。",
        "Could you repeat that, please?" to "もう一度お願いします。",
        "We would like to propose a meeting" to "打ち合わせをご提案したいと思います。",
        "What is the price per unit?" to "単価はいくらですか？",
        "Can we sign tomorrow?" to "明日契約できますか？",
        "I will send you an email" to "メールをお送りします。",
        "Let me think about it" to "検討させてください。",
        "That works for us" to "それで問題ありません。",
    )

    private val tables: Map<String, Map<String, String>> = mapOf("ja" to ja) + CuratedMore.tables
}
