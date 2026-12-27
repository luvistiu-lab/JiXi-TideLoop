package app.lexiflow.core

import kotlin.math.exp
import kotlin.math.roundToInt

object BuiltinCatalog {
    fun initialSeedCards(nowMs: Long, deviceId: String): List<VocabCard> = listOf(
        // IMPORTANT: First due card MUST keep reps=0 & fsrsState="new" for CoreTests.
        VocabCard(
            id = "seed-tideloop-1",
            word = "resilient",
            lemma = "resilient",
            phonetic = "/rɪˈzɪliənt/",
            phoneticUk = "/rɪˈzɪliənt/",
            pos = "adj.",
            meaning = "有韧性的；能迅速恢复的",
            meaningEn = "able to recover quickly from difficulties or lapses",
            sentence = "Resilient learners treat lapses as memory curve signals, not failure.",
            sentenceZh = "有韧性的学习者把遗忘当作记忆曲线信号，而非失败。",
            etymology = "re-(回)+salire(跳)+-ent",
            collocations = listOf("resilient architecture", "emotionally resilient"),
            examTags = listOf("CET6", "IELTS", "TOEFL"),
            cefrLevel = "C1",
            deckId = "ielts",
            sourceType = SourceTypes.MANUAL,
            sourceLabel = "记汐 TideLoop 核心",
            fsrsState = "new",
            stability = 1.0,
            difficulty = 5.0,
            reps = 0,
            lapses = 0,
            dueAtMs = nowMs - 3600_000L,
            lastReviewedAtMs = nowMs,
            createdAtMs = nowMs - FsrsEngine.DAY_MS * 2,
            updatedAtMs = nowMs,
            originDeviceId = deviceId
        ),
        VocabCard(
            id = "seed-tideloop-2",
            word = "ubiquitous",
            lemma = "ubiquitous",
            phonetic = "/juːˈbɪkwɪtəs/",
            pos = "adj.",
            meaning = "无处不在的；普遍存在的",
            meaningEn = "present, appearing, or found everywhere",
            sentence = "Smartphones have made ubiquitous micro-learning a daily reality.",
            sentenceZh = "智能手机让无处不在的微学习成为日常现实。",
            etymology = "ubique(到处)+-ous",
            collocations = listOf("ubiquitous presence", "become ubiquitous"),
            examTags = listOf("IELTS", "TOEFL", "GRE"),
            cefrLevel = "C1",
            deckId = "ielts",
            sourceType = SourceTypes.WEB,
            sourceLabel = "The Economist",
            fsrsState = "new",
            stability = 1.0,
            difficulty = 5.0,
            reps = 0,
            lapses = 0,
            dueAtMs = nowMs - 1800_000L,
            lastReviewedAtMs = nowMs,
            createdAtMs = nowMs - FsrsEngine.DAY_MS,
            updatedAtMs = nowMs,
            originDeviceId = deviceId
        ),
        VocabCard(
            id = "seed-tideloop-3",
            word = "consolidate",
            lemma = "consolidate",
            phonetic = "/kənˈsɒlɪdeɪt/",
            pos = "v.",
            meaning = "巩固；加强；合并",
            meaningEn = "to make something stronger or more solid",
            sentence = "Deep sleep helps the brain consolidate newly acquired vocabulary.",
            sentenceZh = "深度睡眠有助于大脑巩固新习得的词汇。",
            etymology = "con-(共同)+solid(坚固)+-ate",
            collocations = listOf("consolidate memory", "consolidate gains"),
            examTags = listOf("CET6", "IELTS", "TOEFL"),
            cefrLevel = "C1",
            deckId = "cet6",
            sourceType = SourceTypes.YOUTUBE,
            sourceLabel = "TED-Ed · 记忆科学",
            fsrsState = "review",
            stability = 3.4,
            difficulty = 4.8,
            reps = 2,
            lapses = 0,
            dueAtMs = nowMs - 900_000L,
            lastReviewedAtMs = nowMs - FsrsEngine.DAY_MS * 2,
            createdAtMs = nowMs - FsrsEngine.DAY_MS * 4,
            updatedAtMs = nowMs - FsrsEngine.DAY_MS * 2,
            originDeviceId = deviceId
        ),
        VocabCard(
            id = "seed-tideloop-4",
            word = "bottleneck",
            lemma = "bottleneck",
            phonetic = "/ˈbɒtlnek/",
            pos = "n.",
            meaning = "瓶颈；制约环节",
            meaningEn = "a point of congestion that slows down a process",
            sentence = "Pragmatic engineers pinpoint the real bottleneck before adding features.",
            sentenceZh = "务实的工程师会先定位真正的瓶颈，再决定是否增加功能。",
            collocations = listOf("pinpoint the bottleneck", "eliminate bottlenecks"),
            examTags = listOf("CET6", "IELTS"),
            cefrLevel = "B2",
            deckId = "cet6",
            sourceType = SourceTypes.SCREENSHOT,
            sourceLabel = "视频截图 OCR",
            fsrsState = "review",
            stability = 1.8,
            difficulty = 5.2,
            reps = 1,
            lapses = 0,
            dueAtMs = nowMs - 400_000L,
            lastReviewedAtMs = nowMs - (FsrsEngine.DAY_MS * 1.4).toLong(),
            createdAtMs = nowMs - FsrsEngine.DAY_MS * 3,
            updatedAtMs = nowMs - FsrsEngine.DAY_MS,
            originDeviceId = deviceId
        ),
        VocabCard(
            id = "seed-tideloop-5",
            word = "mitigate",
            lemma = "mitigate",
            phonetic = "/ˈmɪtɪɡeɪt/",
            pos = "v.",
            meaning = "缓解；减轻（危害或压力）",
            meaningEn = "to make less severe, harmful, or painful",
            sentence = "Spaced repetition helps mitigate the steep forgetting drop.",
            sentenceZh = "间隔重复有助于缓解陡峭的遗忘下滑。",
            etymology = "mit(温和)+-igate",
            collocations = listOf("mitigate risk", "mitigate the impact"),
            examTags = listOf("IELTS", "TOEFL"),
            cefrLevel = "C1",
            deckId = "toefl",
            sourceType = SourceTypes.WEB,
            sourceLabel = "IELTS Academic",
            fsrsState = "review",
            stability = 8.2,
            difficulty = 4.4,
            reps = 4,
            lapses = 0,
            dueAtMs = nowMs + FsrsEngine.DAY_MS * 3,
            lastReviewedAtMs = nowMs - FsrsEngine.DAY_MS * 2,
            createdAtMs = nowMs - FsrsEngine.DAY_MS * 8,
            updatedAtMs = nowMs - FsrsEngine.DAY_MS * 2,
            starred = true,
            originDeviceId = deviceId
        )
    )

    val offlineWordbooks: List<WordbookDto> = listOf(
        WordbookDto(
            id = "cet4", title = "CET-4 四级核心", subtitle = "高频生活与基础学术表达",
            targetExam = "CET-4", cefrRange = "B1–B2", color = "#7C96A8", count = 6,
            words = listOf(
                WordbookWordDto("efficient", "/ɪˈfɪʃənt/", "adj.", "高效的；有能力的", "We need a more efficient review schedule.", "我们需要更高效的复习计划。", "B1", "ef-(出)+fic(做)"),
                WordbookWordDto("adapt", "/əˈdæpt/", "v.", "适应；改编", "Good tools adapt to your natural memory pace.", "好工具会适应你自然的记忆节奏。", "B1", "ad-(向)+apt(适合)"),
                WordbookWordDto("consistent", "/kənˈsɪstənt/", "adj.", "持续的；一致的", "Consistent micro-habits outperform marathon cramming.", "持续微习惯胜过突击式死记。", "B2", "con-(共同)+sist(站立)"),
                WordbookWordDto("approach", "/əˈprəʊtʃ/", "n./v.", "方法；接近", "A calm Nordic approach removes study friction.", "克制的北欧式方法消除学习阻力。", "B1", "ap-(向)+proach(近)"),
                WordbookWordDto("maintain", "/meɪnˈteɪn/", "v.", "维持；保持", "It is easier to maintain a habit than restart it.", "维持一个习惯比重新开始更容易。", "B1", "main(手)+tain(握)"),
                WordbookWordDto("clarify", "/ˈklærɪfaɪ/", "v.", "澄清；阐明", "Contextual examples clarify subtle word nuances.", "语境例句能阐明单词微妙的差异。", "B2", "clar(清晰)+-ify")
            )
        ),
        WordbookDto(
            id = "cet6", title = "CET-6 六级进阶", subtitle = "新闻评论与议论文高频词",
            targetExam = "CET-6", cefrRange = "B2–C1", color = "#5C7C6D", count = 6,
            words = listOf(
                WordbookWordDto("pragmatic", "/præɡˈmætɪk/", "adj.", "务实的；重实效的", "Pragmatic learners focus on high-leverage words first.", "务实的学习者会优先攻克高杠杆词汇。", "C1", "pragm(行动)+-atic"),
                WordbookWordDto("inevitable", "/ɪnˈevɪtəbl/", "adj.", "不可避免的", "Brief forgetting is an inevitable part of learning.", "短暂遗忘是学习中不可避免的一环。", "B2", "in-(不)+evit(避开)"),
                WordbookWordDto("substantial", "/səbˈstænʃəl/", "adj.", "大量的；实质性的", "Spaced recall yields substantial retention gains.", "间隔提取能带来实质性的保持率提升。", "B2", "sub-+stant(存在)"),
                WordbookWordDto("arbitrary", "/ˈɑːrbɪtreri/", "adj.", "武断的；随意的", "Memory curves beat arbitrary daily repetition.", "记忆曲线远胜随意安排的每日重复。", "C1", "arbitr(裁断)+-ary"),
                WordbookWordDto("coherent", "/kəʊˈhɪərənt/", "adj.", "连贯的；清晰的", "Weave new terms into a coherent short story.", "把新词串联进一段连贯的短文。", "C1", "co-(共同)+her(粘)"),
                WordbookWordDto("trigger", "/ˈtrɪɡər/", "v./n.", "触发；引发", "Visual cues trigger faster semantic retrieval.", "视觉线索能触发更快的语义提取。", "B2", "源自拉丁语牵动")
            )
        ),
        WordbookDto(
            id = "kaoyan", title = "考研英语核心", subtitle = "长难句与社科熟词僻义",
            targetExam = "考研", cefrRange = "B2–C1", color = "#465B6B", count = 6,
            words = listOf(
                WordbookWordDto("ambiguous", "/æmˈbɪɡjuəs/", "adj.", "模棱两可的；含糊的", "Context resolves ambiguous dictionary entries.", "语境能够化解模棱两可的词典释义。", "C1", "ambi-(两边)+ag(驱动)"),
                WordbookWordDto("diminish", "/dɪˈmɪnɪʃ/", "v.", "减少；削弱", "Distractions diminish deep reading comprehension.", "分心会削弱深度阅读理解力。", "C1", "di-+min(小)+-ish"),
                WordbookWordDto("elaborate", "/ɪˈlæbərət/", "adj./v.", "详尽的；精心阐述", "Elaborate encoding anchors new meanings deeper.", "精细加工编码让新词义扎根更深。", "C1", "e-+labor(劳动)+-ate"),
                WordbookWordDto("sustain", "/səˈsteɪn/", "v.", "维持；支撑", "Short daily tides sustain year-long progress.", "每日小潮汐支撑起全年的进步。", "B2", "sus-(下)+tain(持)"),
                WordbookWordDto("undermine", "/ˌʌndərˈmaɪn/", "v.", "逐渐削弱；暗中破坏", "Late-night cramming can undermine memory retention.", "熬夜突击会削弱记忆保持率。", "C1", "under(下)+mine(挖)"),
                WordbookWordDto("perspective", "/pərˈspektɪv/", "n.", "视角；观点", "Reading foreign essays broadens your perspective.", "阅读外刊文章能拓宽你的视角。", "B2", "per-(透)+spect(看)")
            )
        ),
        WordbookDto(
            id = "ielts", title = "IELTS 雅思高分", subtitle = "学术写作与听读核心替换词",
            targetExam = "IELTS", cefrRange = "B2–C2", color = "#7C96A8", count = 6,
            words = listOf(
                WordbookWordDto("deliberate", "/dɪˈlɪbərət/", "adj.", "刻意的；审慎的", "Deliberate retrieval builds durable long-term recall.", "刻意提取能够建立持久的长期记忆。", "C1", "de-+libra(天平)"),
                WordbookWordDto("subtle", "/ˈsʌtl/", "adj.", "微妙的；细微的", "Notice the subtle tone shift in this editorial.", "留意这篇社论中微妙的语气转变。", "C1", "sub-(下)+tile(织)"),
                WordbookWordDto("compelling", "/kəmˈpelɪŋ/", "adj.", "引人注目的；令人信服的", "The talk offered compelling evidence for active recall.", "这场演讲为主动回忆提供了令人信服的证据。", "C1", "com-+pel(推动)"),
                WordbookWordDto("profound", "/prəˈfaʊnd/", "adj.", "深远的；深刻的", "Consistent reading has a profound effect on fluency.", "持续阅读对流利度有深远影响。", "C1", "pro-+found(底)"),
                WordbookWordDto("immerse", "/ɪˈmɜːrs/", "v.", "沉浸于；使投入", "Immerse yourself in authentic bilingual transcripts.", "沉浸在原汁原味的双语字幕中。", "B2", "im-(内)+merse(沉)"),
                WordbookWordDto("leverage", "/ˈliːvərɪdʒ/", "v./n.", "充分利用；杠杆作用", "Leverage everyday screenshots as study material.", "把日常截图转化为学习素材。", "C1", "lever(杠杆)+-age")
            )
        ),
        WordbookDto(
            id = "toefl", title = "TOEFL 托福学科", subtitle = "自然科学与讲座高频词汇",
            targetExam = "TOEFL", cefrRange = "B2–C2", color = "#C48A3A", count = 6,
            words = listOf(
                WordbookWordDto("latency", "/ˈleɪtənsi/", "n.", "延迟；潜伏期", "Clean UI reduces cognitive latency during review.", "清爽的界面降低了复习中的认知延迟。", "C1", "lat(隐藏)+-ency"),
                WordbookWordDto("fluctuate", "/ˈflʌktʃueɪt/", "v.", "波动；起伏", "Ocean tides fluctuate rhythmically with the moon.", "海潮随月相有节奏地起伏波动。", "C1", "fluct(波浪)+-uate"),
                WordbookWordDto("equilibrium", "/ˌiːkwɪˈlɪbriəm/", "n.", "平衡；均衡状态", "Tidal pools return gently to equilibrium.", "潮池会轻柔地回归平衡状态。", "C2", "equi(平等)+libr(秤)"),
                WordbookWordDto("catalyst", "/ˈkætəlɪst/", "n.", "催化剂；促成因素", "Curiosity acts as a catalyst for rapid acquisition.", "好奇心是快速习得的催化剂。", "C1", "cata-+lyst(分解)"),
                WordbookWordDto("cognitive", "/ˈkɒɡnətɪv/", "adj.", "认知的；感知的", "Cognitive load drops when visuals stay serene.", "视觉保持宁静时，认知负荷随之下降。", "C1", "cogn(知道)+-itive"),
                WordbookWordDto("phenomenon", "/fəˈnɒmɪnən/", "n.", "现象；奇迹", "The spacing effect is a well-documented phenomenon.", "间隔效应是一种被充分证实的现象。", "B2", "希腊语显现")
            )
        ),
        WordbookDto(
            id = "gre", title = "GRE 学术高阶", subtitle = "高密度思辨与文学精读词",
            targetExam = "GRE", cefrRange = "C1–C2", color = "#3D4F5C", count = 6,
            words = listOf(
                WordbookWordDto("ephemeral", "/ɪˈfemərəl/", "adj.", "短暂的；转瞬即逝的", "Unreviewed insights prove remarkably ephemeral.", "未经复习的灵感往往转瞬即逝。", "C2", "epi-+hemera(一天)"),
                WordbookWordDto("lucid", "/ˈluːsɪd/", "adj.", "清晰的；浅显易懂的", "Architectural minimalism favors lucid hierarchy.", "建筑极简主义偏爱清晰的层级。", "C2", "luc(光)+-id"),
                WordbookWordDto("meticulous", "/məˈtɪkjələs/", "adj.", "一丝不苟的；细致的", "Meticulous spacing protects your daily rhythm.", "精细的间隔调度守护着每日节奏。", "C2", "metus(谨慎)"),
                WordbookWordDto("ameliorate", "/əˈmiːliəreɪt/", "v.", "改善；减轻", "Gentle pacing helps ameliorate study burnout.", "温和的节奏能改善学习倦怠。", "C2", "a-+melior(更好)"),
                WordbookWordDto("ubiquity", "/juːˈbɪkwəti/", "n.", "无所不在", "Digital ubiquity demands mindful attention tools.", "数字无处不在更需要克制的专注工具。", "C2", "ubique(处处)"),
                WordbookWordDto("serene", "/səˈriːn/", "adj.", "宁静的；澄澈的", "A serene stone palette invites unhurried study.", "宁静的石膏色调邀你从容学习。", "C1", "拉丁语晴朗")
            )
        )
    )

    val offlineMediaSources: List<MediaSource> = listOf(
        MediaSource(
            id = "media_ted_memory",
            title = "TED-Ed · 如何让大脑把新单词牢牢记住",
            sourceType = SourceTypes.YOUTUBE,
            sourceUrl = "https://www.youtube.com/watch?v=O-6f_wbt6bE",
            cefrAvg = "B2",
            fullText = "Why do we forget new vocabulary within hours of reading a textbook? Cognitive science reveals that passive rereading creates an illusion of competence. To consolidate memory, your brain needs deliberate retrieval right before forgetting becomes imminent.",
            segments = listOf(
                MediaSegment(0.0, 5.5, "Why do we forget new vocabulary within hours of reading a textbook?", "为什么我们在读完课本几小时后就会忘掉刚背的新单词？"),
                MediaSegment(5.5, 12.0, "Cognitive science reveals that passive rereading creates an illusion of competence.", "认知科学揭示，被动反复重读会制造一种“我已经掌握”的错觉。"),
                MediaSegment(12.0, 19.0, "To consolidate memory, your brain needs deliberate retrieval right before forgetting becomes imminent.", "为了巩固记忆，大脑需要在遗忘即将发生前进行刻意的提取回忆。"),
                MediaSegment(19.0, 26.5, "Furthermore, encountering subtle expressions in authentic context bridges the gap between recognition and fluency.", "此外，在真实语境中接触微妙的表达，能弥合“认得”与“流利使用”之间的鸿沟。")
            )
        ),
        MediaSource(
            id = "media_design_eng",
            title = "Silicon Valley Talk · 打造零阻力产品的工程哲学",
            sourceType = SourceTypes.YOUTUBE,
            sourceUrl = "https://www.youtube.com/watch?v=6eBSHbLKuN0",
            cefrAvg = "C1",
            fullText = "Great interfaces feel intuitive because every subtle detail reduces cognitive latency. When teams cut corners on latency, users experience friction and abandon the workflow.",
            segments = listOf(
                MediaSegment(0.0, 6.0, "Great interfaces feel intuitive because every subtle detail reduces cognitive latency.", "出色的界面之所以让人觉得直观，是因为每个微妙细节都在降低认知延迟。"),
                MediaSegment(6.0, 13.0, "When teams cut corners on latency, users experience friction and abandon the workflow.", "当团队在响应延迟上偷工减料时，用户就会感受到阻力并放弃工作流。"),
                MediaSegment(13.0, 20.0, "Instead of chasing arbitrary features, pragmatic engineers pinpoint the real bottleneck first.", "务实的工程师不会盲目追逐武断的功能，而是先精确定位真正的瓶颈。")
            )
        ),
        MediaSource(
            id = "media_economist_ai",
            title = "The Economist · 数字时代的深度阅读与注意力",
            sourceType = SourceTypes.WEB,
            cefrAvg = "C1",
            fullText = "In an era of ubiquitous notifications, sustained concentration has become a scarce asset. Serene digital spaces mitigate mental fatigue and help readers retain complex arguments.",
            segments = listOf(
                MediaSegment(0.0, 6.0, "In an era of ubiquitous notifications, sustained concentration has become a scarce asset.", "在通知无处不在的时代，持续的专注力已经成为一种稀缺资产。"),
                MediaSegment(6.0, 13.0, "Serene digital spaces mitigate mental fatigue and help readers retain complex arguments.", "宁静的数字空间能够缓解精神疲劳，并帮助读者记住复杂的论证。"),
                MediaSegment(13.0, 20.0, "Even a ten-minute daily ritual produces profound cumulative gains over a single year.", "哪怕每天只有十分钟的仪式感，一年下来也会产生深远的累积收益。")
            )
        ),
        MediaSource(
            id = "media_bbc_tides",
            title = "BBC Earth · 潮汐阶梯与自然节律的隐喻",
            sourceType = SourceTypes.VIDEO,
            cefrAvg = "B2",
            fullText = "Along quiet northern coasts, stone steps measure the steady rhythm of rising and ebbing tides. Resilient ecosystems adapt to these cycles rather than fighting the sea.",
            segments = listOf(
                MediaSegment(0.0, 6.0, "Along quiet northern coasts, stone steps measure the steady rhythm of rising and ebbing tides.", "在宁静的北欧海岸边，石阶丈量着潮涨潮落平稳的节律。"),
                MediaSegment(6.0, 13.0, "Resilient ecosystems adapt to these cycles rather than fighting the sea.", "有韧性的生态系统会顺应这些周期，而非与大海抗衡。"),
                MediaSegment(13.0, 20.0, "Progress thrives on equilibrium: neither frantic rushing nor prolonged stagnation.", "进步繁茂于平衡之中：既非急躁冒进，亦非长期停滞。")
            )
        )
    )

    val offlineAssessmentBank: List<AssessmentItem> = listOf(
        AssessmentItem("q_a1_1", "A1", -2.2, 1.1, "vocab", "breadth", "happy", "选择「happy」最准确的中文释义", "She looks very happy today.", listOf("高兴的；快乐的", "生气的", "饥饿的", "疲倦的"), 0),
        AssessmentItem("q_a1_2", "A1", -2.0, 1.1, "vocab", "breadth", "library", "选择「library」最准确的中文释义", "I study in the quiet library.", listOf("书店", "图书馆", "机场", "厨房"), 1),
        AssessmentItem("q_a2_1", "A2", -1.5, 1.2, "vocab", "breadth", "schedule", "选择「schedule」最准确的中文释义", "Check your study schedule before bed.", listOf("行李箱", "说明书", "日程表；计划", "收据"), 2),
        AssessmentItem("q_a2_2", "A2", -1.2, 1.2, "listening", "listening", "borrow", "听发音选择「borrow」的含义", "Can I borrow this notebook?", listOf("归还", "丢失", "购买", "借入"), 3),
        AssessmentItem("q_b1_1", "B1", -0.8, 1.3, "vocab", "breadth", "efficient", "选择「efficient」最准确的中文释义", "We need a more efficient review flow.", listOf("高效的", "昂贵的", "疲惫的", "传统的"), 0),
        AssessmentItem("q_b1_2", "B1", -0.5, 1.3, "cloze", "context", "maintain", "选择最合适的词补全句子", "It is crucial to _____ a steady daily habit.", listOf("abandon", "maintain", "interrupt", "delay"), 1),
        AssessmentItem("q_b1_3", "B1", -0.3, 1.25, "spelling", "spelling", "consistent", "选择拼写完全正确的单词", "Keep your review rhythm _____.", listOf("consistant", "conssistent", "consistent", "consitent"), 2),
        AssessmentItem("q_b1_4", "B1", -0.1, 1.3, "listening", "listening", "adapt", "听发音选择对应含义", "Strong learners adapt quickly.", listOf("拒绝", "抱怨", "隐藏", "适应"), 3),
        AssessmentItem("q_b2_1", "B2", 0.1, 1.4, "cloze", "context", "crucial", "选择最合适的词补全句子", "Sleep plays a _____ role in consolidating memory.", listOf("crucial", "casual", "chronic", "clumsy"), 0),
        AssessmentItem("q_b2_2", "B2", 0.3, 1.4, "vocab", "breadth", "inevitable", "选择「inevitable」最准确的中文释义", "Brief lapses are inevitable during learning.", listOf("可有可无的", "不可避免的", "微不足道的", "令人厌烦的"), 1),
        AssessmentItem("q_b2_3", "B2", 0.45, 1.4, "cloze", "context", "clarify", "选择最合适的词补全句子", "Real examples _____ subtle differences.", listOf("obscure", "omit", "clarify", "distort"), 2),
        AssessmentItem("q_b2_4", "B2", 0.55, 1.45, "spelling", "spelling", "substantial", "选择拼写完全正确的单词", "Spaced recall produces _____ gains.", listOf("substancial", "substantiel", "subtantial", "substantial"), 3),
        AssessmentItem("q_c1_1", "C1", 0.75, 1.5, "vocab", "academic", "ubiquitous", "选择「ubiquitous」最准确的中文释义", "Smartphones made ubiquitous learning possible.", listOf("无处不在的", "罕见的", "过时的", "模糊的"), 0),
        AssessmentItem("q_c1_2", "C1", 0.9, 1.5, "vocab", "academic", "pragmatic", "选择「pragmatic」最准确的中文释义", "Pragmatic engineers isolate the bottleneck.", listOf("理想化的", "务实的", "犹豫的", "脆弱的"), 1),
        AssessmentItem("q_c1_3", "C1", 1.05, 1.55, "cloze", "context", "mitigate", "选择最合适的词补全句子", "Good spacing helps _____ steep forgetting.", listOf("accelerate", "worsen", "mitigate", "ignore"), 2),
        AssessmentItem("q_c1_4", "C1", 1.15, 1.5, "listening", "listening", "deliberate", "听发音选择「deliberate」最贴切的含义", "Memory grows through deliberate retrieval.", listOf("偶然的", "被动的", "草率的", "刻意的；审慎的"), 3),
        AssessmentItem("q_c1_5", "C1", 1.25, 1.55, "vocab", "academic", "coherent", "选择「coherent」最准确的中文释义", "Build a coherent narrative from new terms.", listOf("连贯的", "零碎的", "武断的", "晦涩的"), 0),
        AssessmentItem("q_c2_1", "C2", 1.45, 1.65, "vocab", "academic", "ephemeral", "选择「ephemeral」最准确的中文释义", "Viral trends are often ephemeral.", listOf("永恒的", "短暂的；转瞬即逝的", "浮夸的", "晦暗的"), 1),
        AssessmentItem("q_c2_2", "C2", 1.65, 1.7, "vocab", "academic", "ameliorate", "选择「ameliorate」最准确的中文释义", "Serene pacing can ameliorate fatigue.", listOf("加剧", "记录", "改善；减轻", "复制"), 2),
        AssessmentItem("q_c2_3", "C2", 1.85, 1.7, "spelling", "spelling", "equilibrium", "选择拼写完全正确的单词", "The system seeks calm _____.", listOf("equilibrum", "equlibrium", "equilibriam", "equilibrium"), 3),
        AssessmentItem("q_c2_4", "C2", 2.0, 1.7, "cloze", "context", "lucid", "选择最合适的词补全句子", "Minimalist layout fosters _____ thinking.", listOf("lucid", "turbid", "dormant", "erratic"), 0),
        AssessmentItem("q_c2_5", "C2", 2.15, 1.75, "vocab", "academic", "meticulous", "选择「meticulous」最准确的中文释义", "Meticulous care shaped every detail.", listOf("粗心的", "一丝不苟的", "急躁的", "迟缓的"), 1),
        AssessmentItem("q_b2_5", "B2", 0.25, 1.35, "vocab", "context", "bottleneck", "选择「bottleneck」最准确的中文释义", "Identify the bottleneck in the workflow.", listOf("加速器", "捷径", "瓶颈", "缓冲垫"), 2),
        AssessmentItem("q_c1_6", "C1", 0.95, 1.5, "vocab", "breadth", "resilient", "选择「resilient」最准确的中文释义", "Resilient habits survive busy weeks.", listOf("易碎的", "冷漠的", "死板的", "有韧性的"), 3)
    )
}

object AdaptiveAssessmentEngine {
    fun pickNextAdaptive(bank: List<AssessmentItem>, currentTheta: Double, usedIds: Set<String>): AssessmentItem? {
        val avail = bank.filter { it.id !in usedIds }
        if (avail.isEmpty()) return null
        return avail.maxByOrNull { q ->
            val z = (q.a * (currentTheta - q.theta_b)).coerceIn(-10.0, 10.0)
            val p = 1.0 / (1.0 + exp(-z))
            q.a * q.a * p * (1.0 - p)
        }
    }

    fun evaluateLocally(bank: List<AssessmentItem>, responses: List<AssessmentAnswer>): AssessmentEvalRes {
        if (responses.isEmpty()) return AssessmentEvalRes()
        val byId = bank.associateBy { it.id }
        var theta = 0.0
        var correct = 0
        val dimHits = mutableMapOf<String, MutableList<Int>>()
        responses.forEach { ans ->
            if (ans.isCorrect) correct++
            val item = byId[ans.questionId] ?: return@forEach
            val z = (item.a * (theta - item.theta_b)).coerceIn(-8.0, 8.0)
            val p = 1.0 / (1.0 + exp(-z))
            val grad = item.a * ((if (ans.isCorrect) 1.0 else 0.0) - p)
            theta = (theta + grad * 0.42).coerceIn(-2.6, 2.6)
            dimHits.getOrPut(item.dimension) { mutableListOf() }.add(if (ans.isCorrect) 100 else 28)
        }
        val norm = ((theta + 2.6) / 5.2).coerceIn(0.05, 0.99)
        val pct = (correct * 100.0) / responses.size
        val cefr = when {
            theta >= 1.5 -> "C2"
            theta >= 0.7 -> "C1"
            theta >= 0.05 -> "B2"
            theta >= -0.7 -> "B1"
            theta >= -1.5 -> "A2"
            else -> "A1"
        }
        val vocab = (((1400.0 + norm * 10600.0) / 50.0).roundToInt() * 50)
        val baseScore = (pct * 0.55 + norm * 100.0 * 0.45).roundToInt().coerceIn(25, 99)
        fun dimScore(k: String, offset: Int): Int {
            val arr = dimHits[k]
            return if (!arr.isNullOrEmpty()) ((arr.average() * 0.65 + baseScore * 0.35).roundToInt()).coerceIn(25, 99)
            else (baseScore + offset).coerceIn(25, 99)
        }
        val dims = mapOf(
            "breadth" to dimScore("breadth", 2),
            "context" to dimScore("context", -2),
            "listening" to dimScore("listening", -4),
            "spelling" to dimScore("spelling", -1),
            "academic" to dimScore("academic", -3)
        )
        val readiness = mapOf(
            "CET-4" to if (vocab >= 4000) "稳健达标" else "冲刺中",
            "CET-6" to if (vocab >= 5500) "稳健达标" else "需积累",
            "IELTS" to when { vocab >= 8000 -> "Band 7.5+"; vocab >= 6200 -> "Band 6.5"; else -> "Band 5.5" },
            "TOEFL" to when { vocab >= 8500 -> "100+"; vocab >= 6500 -> "85–95"; else -> "70–80" },
            "GRE" to if (vocab >= 9800) "V160+" else "蓄力中"
        )
        val recDeck = when (cefr) {
            "A1", "A2" -> "cet4"
            "B1" -> "cet6"
            "B2" -> "ielts"
            "C1" -> "toefl"
            else -> "gre"
        }
        return AssessmentEvalRes(
            theta = ((theta * 100.0).roundToInt() / 100.0),
            se = 0.32,
            cefrLevel = cefr,
            estimatedVocab = vocab,
            recommendedDeck = recDeck,
            dimensions = dims,
            examReadiness = readiness,
            totalQuestions = responses.size,
            correctCount = correct
        )
    }
}
