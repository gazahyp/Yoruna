package eu.kanade.tachiyomi.ui.reader.translate

/** Sayings whose words mean something else together. A translator that goes word by word gets these wrong. */
object Phrases {

    /** Puts the saying in place of every sentence of the Indonesian [translation] that is one in the [source]. */
    fun replace(source: String, translation: String): String {
        val sentences = split(source)
        if (sentences.size == 1) return find(sentences[0]) ?: translation
        val answers = split(translation)
        // Without the same number of sentences there is no telling which one belongs to which
        if (answers.size != sentences.size) return translation
        val found = sentences.map(::find)
        if (found.all { it == null }) return translation
        return answers.mapIndexed { index, answer -> found[index] ?: answer }.joinToString(" ")
    }

    private fun find(sentence: String): String? {
        val saying = SAYINGS[normalize(sentence)] ?: return null
        val end = END.find(sentence.trim())?.value.orEmpty()
            .replace('。', '.').replace('！', '!').replace('？', '?').replace("…", "...").replace("〜", "").replace("~", "")
        return saying + end
    }

    private fun split(text: String): List<String> = text.trim().split(SENTENCE).filter { part ->
        part.any { it.isLetter() }
    }

    private fun normalize(text: String): String {
        val words = text.lowercase().replace('’', '\'').replace('\n', ' ')
            .filter { it.isLetterOrDigit() || it == ' ' || it == '\'' }
            .trim().replace(Regex("""\s+"""), " ")
        // Spaces mean little in these languages, and the reader of the page puts them anywhere
        return if (words.any { it > '\u2E80' }) words.replace(" ", "") else words
    }

    private val END = Regex("""[.!?…。！？~〜]+$""")
    private val SENTENCE = Regex("""(?<=[.!?…]["')]?)\s+(?=["'(]?[\p{Lu}\p{Lo}])|(?<=[。！？])\s*(?=\p{Lo})""")

    private val SAYINGS: Map<String, String> = """
        Nyaris saja = that was close | that was a close one | close one | 위험했다 | 큰일 날 뻔했네 | 危なかった
        Mau bagaimana lagi = it can't be helped | can't be helped | 어쩔 수 없지 | 어쩔 수 없네 | 어쩔 수 없군 | 仕方ない | 仕方ないな | しょうがない | しょうがないな | 没办法 | 沒辦法
        Cukup sampai di sini dulu = let's call it a day | let's call it a night | 오늘은 여기까지 하자 | 오늘은 여기까지 | 今日はここまで | 今天就到这里
        Terus kenapa = so what | 그래서 뭐 | 그래서 어쩌라고 | だから何 | だから何だ | 那又怎样 | 那又怎樣
        Sakit = that hurts | it hurts | ouch that hurts | 아파 | 아프잖아 | 痛い | いたい | 好痛
        Yang benar saja = you've got to be kidding me | you gotta be kidding me | you must be kidding | you're kidding me | are you kidding me | give me a break | 장난해 | 지금 장난해 | 冗談だろ | 开什么玩笑 | 開什麼玩笑
        Tidak mungkin = no way | that's impossible | impossible | 말도 안 돼 | 그럴 리가 | 그럴 리 없어 | まさか | ありえない | あり得ない | 不可能 | 怎么可能 | 怎麼可能
        Jangan macam-macam = don't mess with me | 까불지 마 | 까불지 마라 | ふざけるな | 别闹 | 別鬧
        Aku pulang = i'm home | 다녀왔습니다 | 다녀왔어 | ただいま | 我回来了 | 我回來了
        Selamat datang = welcome home | welcome back | 어서 와 | おかえり | おかえりなさい | 欢迎回来 | 歡迎回來
        Aku berangkat = i'm off | i'm heading out | 다녀오겠습니다 | 다녀올게 | 行ってきます | いってきます | 我出门了
        Begitu rupanya = i see | so that's how it is | so that's it | 그렇군 | 그렇구나 | 그랬군 | なるほど | そうか | そういうことか | 原来如此 | 原來如此
        Sial = damn | damn it | dammit | shit | crap | 젠장 | 제길 | 빌어먹을 | くそ | クソ | ちくしょう | 可恶 | 该死 | 可惡 | 該死
        Dasar bajingan = you bastard | you son of a bitch | 이 자식 | 이 새끼 | この野郎 | 混蛋 | 你这混蛋
        Bodoh = you idiot | you fool | 바보 | 바보야 | バカ | ばか | 馬鹿 | 笨蛋
        Diam = shut up | shut your mouth | be quiet | 닥쳐 | 시끄러워 | 조용히 해 | 黙れ | うるさい | 闭嘴 | 閉嘴
        Bukan urusanmu = none of your business | it's none of your business | mind your own business | 신경 꺼 | 네 알 바 아니야 | 関係ない | お前には関係ない | 不关你的事 | 不關你的事
        Sudah kuduga = i knew it | just as i thought | as expected | 역시 | 그럴 줄 알았어 | やっぱり | やはり | 果然 | 果然如此
        Serahkan padaku = leave it to me | 나한테 맡겨 | 나만 믿어 | 맡겨 둬 | 任せて | 任せろ | 俺に任せろ | 交给我吧 | 交給我吧
        Apa-apaan ini = what the hell | what the heck | what the fuck | what is this | 이게 뭐야 | 뭐야 이게 | 이게 무슨 | なんだこれ | 何だこれ | 这是什么 | 搞什么
        Ada apa = what's wrong | what's the matter | what's going on | 무슨 일이야 | 왜 그래 | どうした | どうしたの | 怎么了 | 怎麼了
        Kamu tidak apa-apa = are you okay | are you all right | are you alright | you okay | 괜찮아 | 괜찮아요 | 괜찮으세요 | 大丈夫か | 你没事吧 | 你沒事吧
        Aku tidak apa-apa = i'm okay | i'm fine | i'm all right | 난 괜찮아 | 我没事 | 我沒事
        Tidak usah dipikirkan = don't worry about it | never mind | nevermind | forget it | 신경 쓰지 마 | 気にするな | 気にしないで | 别在意 | 別在意
        Hentikan = stop it | knock it off | cut it out | 그만해 | 그만 | 하지 마 | やめろ | やめて | 住手
        Semangat = good luck | hang in there | you can do it | 힘내 | 화이팅 | 파이팅 | 頑張れ | がんばれ | 加油
        Selamat makan = let's eat | bon appetit | 잘 먹겠습니다 | いただきます | 我开动了 | 我開動了
        Terima kasih makanannya = thanks for the meal | 잘 먹었습니다 | ごちそうさま | ごちそうさまでした
        Terima kasih atas kerja kerasnya = good work | good work today | 수고했어 | 수고하셨습니다 | お疲れ様 | お疲れ様です | お疲れ様でした | 辛苦了
        Lama tidak bertemu = long time no see | it's been a while | 오랜만이야 | 오랜만이네 | 오랜만입니다 | 久しぶり | 久しぶりだな | 好久不见 | 好久不見
        Mohon bantuannya = 잘 부탁드립니다 | 잘 부탁해 | よろしく | よろしくお願いします | 请多关照 | 請多關照
        Terserah = whatever | suit yourself | do whatever you want | 마음대로 해 | 알아서 해 | 勝手にしろ | 随你便 | 隨你便
        Ayo = let's go | here we go | come on let's go | 가자 | 行くぞ | 行こう | 走吧
        Lepaskan aku = let go of me | let me go | 이거 놔 | 놔 | 離せ | 放して | 放开我 | 放開我
        Tolong aku = help me | somebody help me | 살려줘 | 살려 주세요 | 도와줘 | 助けて | 救命 | 救我
        Awas = watch out | look out | 조심해 | 危ない | 小心
        Tunggu sebentar = wait a minute | hold on | hang on | wait a second | 잠깐만 | 잠깐만요 | 잠시만요 | ちょっと待って | ちょっと待て | 等一下 | 等等
        Memangnya kamu siapa = who do you think you are | 네가 뭔데 | 니가 뭔데 | 何様のつもりだ | 你算老几
        Kamu sedang apa = what are you doing | 뭐 하는 거야 | 너 뭐 하는 거야 | 지금 뭐 하는 거야 | 너 지금 뭐 하는 거야 | 뭐 해 | 何してる | 何してるの | 何をしている | 你在干什么 | 你在幹什麼
        Kamu serius = are you serious | seriously | for real | 진심이야 | 진짜야 | 정말이야 | 本気か | 本気なの | マジで | マジか | 你认真的吗
        Kena kau = gotcha | got you | 잡았다 | 捕まえた | 抓到你了
        Rasakan itu = take that | serves you right | 꼴좋다 | 쌤통이다 | ざまあみろ | 活该 | 活該
        Kamu yang minta = you asked for it | you brought this on yourself
        Kamu menang = you got me | you win
        Aku mendukungmu = i've got your back | i got your back
        Dia bukan levelmu = she's out of your league | he's out of your league | she's way out of your league | he's way out of your league
        Benarkah = really | is that true | is that so | 真的吗 | 真的嗎
    """.trimIndent().lines().flatMap { line ->
        val (saying, sources) = line.split(" = ")
        sources.split(" | ").map { normalize(it) to saying }
    }.toMap()
}
