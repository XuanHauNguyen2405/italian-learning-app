package com.example.italianlearningapp.ui.preview

import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.GeminiTensePersonsDto
import com.example.italianlearningapp.data.remote.GeminiTensesDto

object SampleData {

    private val json = AiDictionaryService.defaultJson()

    const val SAMPLE_NOW = 1_700_000_000_000L

    val rendersiTenses = GeminiTensesDto(
        presente = GeminiTensePersonsDto(
            io = "mi rendo",
            tu = "ti rendi",
            luiLei = "si rende",
            noi = "ci rendiamo",
            voi = "vi rendete",
            loro = "si rendono"
        ),
        passatoProssimo = GeminiTensePersonsDto(
            io = "mi sono reso/a",
            tu = "ti sei reso/a",
            luiLei = "si è reso/a",
            noi = "ci siamo resi/e",
            voi = "vi siete resi/e",
            loro = "si sono resi/e"
        ),
        imperfetto = GeminiTensePersonsDto(
            io = "mi rendevo",
            tu = "ti rendevi",
            luiLei = "si rendeva",
            noi = "ci rendevamo",
            voi = "vi rendevate",
            loro = "si rendevano"
        ),
        futuroSemplice = GeminiTensePersonsDto(
            io = "mi renderò",
            tu = "ti renderai",
            luiLei = "si renderà",
            noi = "ci renderemo",
            voi = "vi renderete",
            loro = "si renderanno"
        ),
        futuroAnteriore = GeminiTensePersonsDto(
            io = "mi sarò reso/a",
            tu = "ti sarai reso/a",
            luiLei = "si sarà reso/a",
            noi = "ci saremo resi/e",
            voi = "vi sarete resi/e",
            loro = "si saranno resi/e"
        ),
        condizionalePresente = GeminiTensePersonsDto(
            io = "mi renderei",
            tu = "ti renderesti",
            luiLei = "si renderebbe",
            noi = "ci renderemmo",
            voi = "vi rendereste",
            loro = "si renderebbero"
        ),
        congiuntivoPresente = GeminiTensePersonsDto(
            io = "mi renda",
            tu = "ti renda",
            luiLei = "si renda",
            noi = "ci rendiamo",
            voi = "vi rendiate",
            loro = "si rendano"
        ),
        congiuntivoImperfetto = GeminiTensePersonsDto(
            io = "mi rendessi",
            tu = "ti rendessi",
            luiLei = "si rendesse",
            noi = "ci rendessimo",
            voi = "vi rendeste",
            loro = "si rendessero"
        )
    )

    val rendersiWord = WordWithDetails(
        word = WordEntity(
            id = 1L,
            italianWord = "rendersi",
            article = null,
            partOfSpeech = "verbo",
            cefrLevel = "B2",
            meaningVi = "trở nên; tự nhận ra (trong cụm rendersi conto)",
            englishMeaning = "to become; to realize (rendersi conto)",
            nuanceNote = "Động từ phản thân (riflessivo). Rất phổ biến trong cụm 'rendersi conto di...' (nhận ra điều gì) hoặc 'rendersi disponibile' (tỏ ra sẵn sàng). Luôn dùng trợ động từ essere.",
            examplesJson = json.encodeToString(
                listOf(
                    BilingualExample(
                        italian = "Solo dopo ho capito e mi sono reso conto dell'importanza di rendersi utili.",
                        vietnamese = "Chỉ sau đó tôi mới hiểu và nhận ra tầm quan trọng của việc trở nên hữu ích."
                    ),
                    BilingualExample(
                        italian = "Bisogna rendersi conto che imparare una lingua richiede costanza.",
                        vietnamese = "Cần phải nhận ra rằng việc học một ngôn ngữ đòi hỏi sự kiên trì."
                    )
                )
            ),
            createdAt = SAMPLE_NOW
        ),
        verbConjugation = VerbConjugationEntity(
            wordId = 1L,
            verbGroup = "-ere (riflessivo)",
            auxiliaryVerb = "essere",
            pastParticiple = "reso",
            isIrregular = true,
            tensesJson = json.encodeToString(rendersiTenses)
        ),
        srsProgress = SrsProgressEntity(
            wordId = 1L,
            repetitions = 1,
            easeFactor = 2.5f,
            intervalDays = 1,
            nextReviewAt = SAMPLE_NOW - 1_000L,
            lastReviewedAt = SAMPLE_NOW - 86_400_000L
        )
    )

    val abitudineWord = WordWithDetails(
        word = WordEntity(
            id = 2L,
            italianWord = "abitudine",
            article = "l'",
            partOfSpeech = "sostantivo",
            cefrLevel = "B1",
            meaningVi = "thói quen, tập quán",
            englishMeaning = "habit, custom",
            nuanceNote = "Danh từ giống cái (la/l'abitudine, số nhiều: le abitudini). Thường đi với động từ 'avere l'abitudine di + infinito' hoặc 'prendere l'abitudine di'.",
            examplesJson = json.encodeToString(
                listOf(
                    BilingualExample(
                        italian = "Ho l'abitudine di ripassare i vocaboli italiani ogni mattina.",
                        vietnamese = "Tôi có thói quen ôn lại từ vựng tiếng Ý mỗi sáng."
                    ),
                    BilingualExample(
                        italian = "Cambiare una vecchia abitudine non è mai semplice.",
                        vietnamese = "Thay đổi một thói quen cũ không bao giờ là điều đơn giản."
                    )
                )
            ),
            createdAt = SAMPLE_NOW - 100_000L
        ),
        verbConjugation = null,
        srsProgress = SrsProgressEntity(
            wordId = 2L,
            repetitions = 0,
            easeFactor = 2.5f,
            intervalDays = 0,
            nextReviewAt = SAMPLE_NOW - 5_000L,
            lastReviewedAt = null
        )
    )

    val magariWord = WordWithDetails(
        word = WordEntity(
            id = 3L,
            italianWord = "magari",
            article = null,
            partOfSpeech = "avverbio",
            cefrLevel = "B1",
            meaningVi = "ước gì, giá mà; có lẽ, thậm chí",
            englishMeaning = "if only, I wish; maybe, even",
            nuanceNote = "Từ đa nghĩa rất tự nhiên trong giao tiếp: đứng đầu câu với Congiuntivo Imperfetto mang nghĩa 'giá mà!' (Magari potessi!); đứng một mình nghĩa là 'ước gì được vậy!'; giữa câu mang nghĩa 'có lẽ/thậm chí'.",
            examplesJson = json.encodeToString(
                listOf(
                    BilingualExample(
                        italian = "Magari potessi fare un viaggio in Toscana quest'estate!",
                        vietnamese = "Giá mà tôi có thể đi du lịch vùng Toscana vào mùa hè này!"
                    ),
                    BilingualExample(
                        italian = "Se hai tempo, magari ci vediamo per un caffè domani.",
                        vietnamese = "Nếu bạn có thời gian, có lẽ ngày mai chúng ta gặp nhau uống cà phê nhé."
                    )
                )
            ),
            createdAt = SAMPLE_NOW - 200_000L
        ),
        verbConjugation = null,
        srsProgress = SrsProgressEntity(
            wordId = 3L,
            repetitions = 3,
            easeFactor = 2.65f,
            intervalDays = 10,
            nextReviewAt = SAMPLE_NOW + 5 * 86_400_000L,
            lastReviewedAt = SAMPLE_NOW - 5 * 86_400_000L
        )
    )

    val sampleWordList = listOf(rendersiWord, abitudineWord, magariWord)
}
