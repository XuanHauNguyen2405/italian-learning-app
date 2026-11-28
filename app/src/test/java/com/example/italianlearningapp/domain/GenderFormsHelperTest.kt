package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.remote.GenderForms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GenderFormsHelperTest {

    private fun word(
        italianWord: String,
        partOfSpeech: String = "aggettivo",
        article: String? = null,
        genderFormsJson: String = ""
    ) = WordEntity(
        italianWord = italianWord,
        article = article,
        partOfSpeech = partOfSpeech,
        meaningVi = "meaning",
        genderFormsJson = genderFormsJson
    )

    @Test
    fun `inferBasicGenderForms infers regular -o adjective forms`() {
        val forms = inferBasicGenderForms(word("pronto"))
        assertNotNull(forms)
        assertEquals("pronto", forms?.masculineSingular)
        assertEquals("pronta", forms?.feminineSingular)
        assertEquals("pronti", forms?.masculinePlural)
        assertEquals("pronte", forms?.femininePlural)
    }

    @Test
    fun `inferBasicGenderForms infers regular -a feminine saved adjective forms`() {
        val forms = inferBasicGenderForms(word("frequentata"))
        assertNotNull(forms)
        assertEquals("frequentato", forms?.masculineSingular)
        assertEquals("frequentata", forms?.feminineSingular)
        assertEquals("frequentati", forms?.masculinePlural)
        assertEquals("frequentate", forms?.femininePlural)
    }

    @Test
    fun `inferBasicGenderForms infers invariable -e adjective forms`() {
        val forms = inferBasicGenderForms(word("interessante"))
        assertNotNull(forms)
        assertEquals("interessante", forms?.masculineSingular)
        assertEquals("interessante", forms?.feminineSingular)
        assertEquals("interessanti", forms?.masculinePlural)
        assertEquals("interessanti", forms?.femininePlural)
    }

    @Test
    fun `inferBasicGenderForms handles -co and -ista adjectives`() {
        val bianco = inferBasicGenderForms(word("bianco"))
        assertEquals("bianco", bianco?.masculineSingular)
        assertEquals("bianca", bianco?.feminineSingular)
        assertEquals("bianchi", bianco?.masculinePlural)
        assertEquals("bianche", bianco?.femininePlural)

        val ottimista = inferBasicGenderForms(word("ottimista"))
        assertEquals("ottimista", ottimista?.masculineSingular)
        assertEquals("ottimista", ottimista?.feminineSingular)
        assertEquals("ottimisti", ottimista?.masculinePlural)
        assertEquals("ottimiste", ottimista?.femininePlural)
    }

    @Test
    fun `inferBasicGenderForms returns null for non-adjectives, multi-word phrases, or existing JSON`() {
        assertNull(inferBasicGenderForms(word("andare", partOfSpeech = "verbo")))
        assertNull(inferBasicGenderForms(word("cibo", partOfSpeech = "sostantivo", article = "il")))
        assertNull(inferBasicGenderForms(word("molto bello", partOfSpeech = "aggettivo")))
        assertNull(
            inferBasicGenderForms(
                word(
                    italianWord = "buono",
                    genderFormsJson = """{"masculine_singular":"buono","feminine_singular":"buona"}"""
                )
            )
        )
    }

    @Test
    fun `defaultSelectedGender matches feminine saved word and defaults to masculine otherwise`() {
        val forms = GenderForms(
            masculineSingular = "frequentato",
            feminineSingular = "frequentata",
            masculinePlural = "frequentati",
            femininePlural = "frequentate"
        )
        assertEquals(
            GrammaticalGender.FEMININE,
            defaultSelectedGender(word("frequentata"), forms)
        )
        assertEquals(
            GrammaticalGender.MASCULINE,
            defaultSelectedGender(word("frequentato"), forms)
        )
    }

    @Test
    fun `formatGenderDisplayWord adapts noun articles across gender switches`() {
        val noun = word("studente", partOfSpeech = "sostantivo", article = "lo")
        val forms = GenderForms(
            masculineSingular = "studente",
            feminineSingular = "studentessa",
            masculinePlural = "studenti",
            femininePlural = "studentesse"
        )
        assertEquals(
            "lo studente",
            formatGenderDisplayWord(noun, forms, GrammaticalGender.MASCULINE).first
        )
        assertEquals(
            "la studentessa",
            formatGenderDisplayWord(noun, forms, GrammaticalGender.FEMININE).first
        )
    }
}
