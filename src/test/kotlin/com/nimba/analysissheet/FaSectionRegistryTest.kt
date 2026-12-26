package com.nimba.analysissheet

import com.nimba.creditcase.FaVariant
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FaSectionRegistryTest {
    private val avec = FaSectionRegistry.sectionsFor(FaVariant.LEASING_AVEC_CONTRAT)
    private val sans = FaSectionRegistry.sectionsFor(FaVariant.LEASING_SANS_CONTRAT)

    @Test
    fun `both leasing variants share the cover, pilier 1, pilier 2 from 2_6, pilier 3, conclusion and observations`() {
        val shared =
            listOf(
                FaSectionKey.COVER_INFOS_DEMANDE,
                FaSectionKey.PILIER1_INFOS_GENERALES,
                FaSectionKey.PILIER1_ENGAGEMENTS_EXTRA_BANCAIRES,
                FaSectionKey.PILIER1_RATIOS,
                FaSectionKey.PILIER1_SYNTHESE,
                FaSectionKey.PILIER2_BESOINS,
                FaSectionKey.PILIER2_H1_CEP,
                FaSectionKey.PILIER2_H2_CEP,
                FaSectionKey.PILIER2_SIMULATION_FINANCEMENT,
                FaSectionKey.PILIER3_RISQUES,
                FaSectionKey.PILIER3_SURETES,
                FaSectionKey.CONCLUSION_FOURNISSEUR,
                FaSectionKey.CONCLUSION_CONDITIONS_ACQUISITION,
                FaSectionKey.OBSERVATIONS_REPONSES,
            )
        shared.forEach { key ->
            assertTrue(key in avec, "$key missing from AVEC_CONTRAT")
            assertTrue(key in sans, "$key missing from SANS_CONTRAT")
        }
    }

    @Test
    fun `pilier 2 is the contract presentation for AVEC and the market analysis for SANS`() {
        listOf(FaSectionKey.PILIER2_CONTRAT, FaSectionKey.PILIER2_ENCAISSEMENTS, FaSectionKey.PILIER2_PLAN_TRESORERIE).forEach {
            assertTrue(it in avec)
            assertFalse(it in sans)
        }
        listOf(FaSectionKey.PILIER2_MARCHE_PRESENTATION, FaSectionKey.PILIER2_MARCHE_CONCURRENCE).forEach {
            assertTrue(it in sans)
            assertFalse(it in avec)
        }
    }

    @Test
    fun `only SANS_CONTRAT carries the payer synthesis and the annexes, both optional`() {
        val sansOnly =
            listOf(
                FaSectionKey.PILIER1_SYNTHESE_PAYEUR,
                FaSectionKey.ANNEXE_PAYEUR_BILAN,
                FaSectionKey.ANNEXE_PAYEUR_COMPTE_RESULTAT,
                FaSectionKey.ANNEXE_LISTE_CLIENTS,
            )
        sansOnly.forEach { key ->
            assertTrue(key in sans, "$key missing from SANS_CONTRAT")
            assertFalse(key in avec, "$key must not apply to AVEC_CONTRAT")
            assertTrue(key in FaSectionRegistry.OPTIONAL, "$key must be optional")
        }
    }

    @Test
    fun `sections follow the exported document's pilier order`() {
        listOf(avec, sans).forEach { sections ->
            val pilierOrder = sections.map { it.pilier }.distinct()
            assertEquals(pilierOrder, pilierOrder.sortedBy { it.ordinal }, "piliers out of document order")
        }
        // The payer synthesis closes Pilier 1, right before the market analysis.
        val afterSynthesePayeur = sans[sans.indexOf(FaSectionKey.PILIER1_SYNTHESE_PAYEUR) + 1]
        assertEquals(FaSectionKey.PILIER2_MARCHE_PRESENTATION, afterSynthesePayeur)
        // Both variants reach 2.6 right after their own opening sections.
        listOf(avec, sans).forEach { sections ->
            val besoins = sections.indexOf(FaSectionKey.PILIER2_BESOINS)
            assertEquals(FaPilier.PILIER_2, sections[besoins - 1].pilier)
            assertEquals(FaSectionKey.PILIER2_SIMULATION_FINANCEMENT, sections[sections.indexOf(FaSectionKey.PILIER3_RISQUES) - 1])
        }
    }

    @Test
    fun `MC2 MUFFA has no sections until its structure is provided`() {
        assertTrue(FaSectionRegistry.sectionsFor(FaVariant.MC2_MUFFA).isEmpty())
    }
}
