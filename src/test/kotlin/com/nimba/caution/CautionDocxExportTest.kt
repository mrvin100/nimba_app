package com.nimba.caution

import com.nimba.TestcontainersConfiguration
import com.nimba.caution.internal.CautionDocxExportService
import com.nimba.client.ClientModuleApi
import com.nimba.client.CreateClientCommand
import com.nimba.identity.Department
import com.nimba.identity.internal.UserRepository
import com.nimba.seedMember
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.apache.poi.xwpf.usermodel.XWPFTable
import org.junit.jupiter.api.Test
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STShd
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.security.crypto.password.PasswordEncoder
import java.io.ByteArrayInputStream
import java.util.UUID
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Import(TestcontainersConfiguration::class)
@SpringBootTest
class CautionDocxExportTest(
    @Autowired private val cautions: CautionModuleApi,
    @Autowired private val clients: ClientModuleApi,
    @Autowired private val users: UserRepository,
    @Autowired private val passwordEncoder: PasswordEncoder,
    @Autowired private val export: CautionDocxExportService,
) {
    private fun dcmMemberId(): UUID =
        requireNotNull(seedMember(users, passwordEncoder, "caution-export-${UUID.randomUUID()}@banque.test", Department.DCM).id)

    private fun signatoryFields(): Map<String, String> =
        mapOf(
            "signataire1Nom" to "QUENTIN DETCHENOU",
            "signataire1Titre" to "Directeur Crédit Marketing",
            "signataire2Nom" to "FANNY SOUMAH",
            "signataire2Titre" to "Directrice Générale Adjointe",
        )

    private fun allText(bytes: ByteArray): String =
        XWPFDocument(ByteArrayInputStream(bytes)).use { doc ->
            buildString {
                doc.paragraphs.forEach { appendLine(it.text) }
                doc.tables.forEach { table -> table.rows.forEach { row -> row.tableCells.forEach { appendLine(it.text) } } }
            }
        }

    @Test
    fun `exports a finalized SMS as the replica structure`() {
        val dcm = dcmMemberId()
        val client =
            clients.create(
                CreateClientCommand(
                    matricule = "038044-${UUID.randomUUID()}",
                    raisonSociale = "GUINEENNE DES TRAVAUX ET FOURNITURES - SARLU",
                    createdBy = dcm,
                    agence = "PRINCIPALE",
                ),
            )
        val created =
            cautions.create(
                CreateCautionCommand(
                    clientId = client.id,
                    documentType = CautionDocumentType.SMS,
                    content =
                        signatoryFields() +
                            mapOf(
                                "beneficiaire" to "ELECTRICITE DE GUINEE EDG-SA",
                                "referenceAppelOffres" to "AAONO N°: 001/EDG-SA/DAAL/PRMP/2026",
                                "objetMarche" to "Travaux de Réfection des Bâtiments du site de Garafiri (EDG-SA)",
                                "numeroCompte" to "021 001 0103804401 34",
                                "devise" to "GNF",
                                // Typed with thousands spaces: the export must still resolve the amount, not fall back to "RAS".
                                "montant" to "238 756 476",
                                "dateEmission" to "2026-02-11",
                                "dateOffre" to "2026-02-13",
                                "dateExpiration" to "2026-05-13",
                            ),
                    createdBy = dcm,
                    sequence = cautions.suggestNextSequence(CautionDocumentType.SMS),
                ),
            )
        cautions.finalize(created.id)

        val result = export.export(created.id)
        val text = allText(result.content)

        assertTrue(result.filename.startsWith("caution-"))
        assertContains(text, "CAUTION DE SOUMISSION")
        assertContains(text, created.referenceNumber)
        assertContains(text, "GUINEENNE DES TRAVAUX ET FOURNITURES - SARLU")
        assertContains(text, "ELECTRICITE DE GUINEE EDG-SA")
        assertContains(text, "238 756 476")
        assertContains(text, "Deux Cent Trente Huit Millions Sept Cent Cinquante Six Mille Quatre Cent Soixante Seize Francs Guinéens")
        assertContains(text, "National Restreint")
        assertContains(text, "QUENTIN DETCHENOU")
        assertContains(text, "Directeur Crédit Marketing")
        assertContains(text, "FANNY SOUMAH")
        assertTrue(!text.contains("Monsieur"))
        assertTrue(!text.contains("Madame"))

        val doc = XWPFDocument(ByteArrayInputStream(result.content))
        val fonts =
            doc.paragraphs
                .flatMap { it.runs }
                .mapNotNull { it.fontFamily }
                .toSet()
        assertEquals(setOf("Tahoma"), fonts)
        doc.close()
    }

    @Test
    fun `prints the caution's signature block with upper-case titles and abbreviated civilities`() {
        val dcm = dcmMemberId()
        val client =
            clients.create(
                CreateClientCommand(
                    matricule = "038044-${UUID.randomUUID()}",
                    raisonSociale = "GUINEENNE DES TRAVAUX ET FOURNITURES - SARLU",
                    createdBy = dcm,
                    // Entered in mixed case; the model prints the agency line upper-cased.
                    agence = "Agence Principale",
                ),
            )
        val created =
            cautions.create(
                CreateCautionCommand(
                    clientId = client.id,
                    documentType = CautionDocumentType.SMS,
                    content =
                        signatoryFields() +
                            mapOf(
                                "signataire1Civilite" to "Monsieur",
                                "signataire2Civilite" to "Madame",
                                "beneficiaire" to "ELECTRICITE DE GUINEE EDG-SA",
                                "referenceAppelOffres" to "AAONO N°: 001/EDG-SA/DAAL/PRMP/2026",
                                "objetMarche" to "Travaux de Réfection des Bâtiments du site de Garafiri (EDG-SA)",
                                "numeroCompte" to "021 001 0103804401 34",
                                "devise" to "GNF",
                                "montant" to "238 756 476",
                                "dateEmission" to "2026-02-11",
                                "dateOffre" to "2026-02-13",
                                "dateExpiration" to "2026-05-13",
                            ),
                    createdBy = dcm,
                    sequence = cautions.suggestNextSequence(CautionDocumentType.SMS),
                ),
            )
        cautions.finalize(created.id)

        val text = allText(export.export(created.id).content)

        // "Agence Principale" must not render as "AGENCE AGENCE PRINCIPALE".
        assertContains(text, "AFRILAND FIRST BANK ; AGENCE PRINCIPALE")
        // Body prose keeps the full civility, the signature block abbreviates it.
        assertContains(text, "Monsieur QUENTIN DETCHENOU, Directeur Crédit Marketing")
        assertContains(text, "Madame FANNY SOUMAH, Directrice Générale Adjointe")
        // The models print the titles upper-cased AND unaccented ("CREDIT", not "CRÉDIT").
        assertContains(text, "DIRECTEUR CREDIT MARKETING")
        assertContains(text, "DIRECTRICE GENERALE ADJOINTE")
        assertContains(text, "M. QUENTIN DETCHENOU")
        assertContains(text, "Mme. FANNY SOUMAH")
    }

    @Test
    fun `exports a finalized ACF as the replica structure`() {
        val dcm = dcmMemberId()
        val client =
            clients.create(
                CreateClientCommand(
                    matricule = "038044-${UUID.randomUUID()}",
                    raisonSociale = "GUINEENNE DES TRAVAUX ET FOURNITURES - SARLU",
                    createdBy = dcm,
                    sigle = "G-TRAF +",
                    rccm = "GN.2025.B.07118",
                    agence = "Kaloum",
                ),
            )
        val created =
            cautions.create(
                CreateCautionCommand(
                    clientId = client.id,
                    documentType = CautionDocumentType.ACF,
                    content =
                        signatoryFields() +
                            mapOf(
                                "beneficiaire" to "L'ELECTRICITE DE GUINEE EDG SA",
                                "referenceAppelOffres" to "007/EDG-SA/DAAL/DPSM/2025",
                                "objetMarche" to "Travaux de réfection des bâtiments de GARAFIRI (EDG-SA).LOT1",
                                "numeroCompte" to "021 001 0103804401 34",
                                "devise" to "GNF",
                                "montant" to "2828096140",
                                "dateEmission" to "2026-02-19",
                            ),
                    createdBy = dcm,
                    sequence = cautions.suggestNextSequence(CautionDocumentType.ACF),
                ),
            )
        cautions.finalize(created.id)

        val result = export.export(created.id)
        val text = allText(result.content)

        assertContains(text, "ATTESTATION DE CAPACITE FINANCIERE")
        // No article entered: « à », and the typographic apostrophe of the model.
        assertContains(text, "Adressée à L’ELECTRICITE DE GUINEE EDG SA")
        assertContains(text, "GC–KAL/040.445A/2012 du 17 Mai 2012")
        assertContains(text, "G-TRAF +")
        assertContains(text, "GN.2025.B.07118")
        assertContains(text, "021 001 0103804401 34")
        assertContains(text, "Kaloum")
        assertContains(text, "2 828 096 140")
        assertContains(text, "Deux Milliards Huit Cent Vingt Huit Millions Quatre Vingt Seize Mille Cent Quarante")
        assertContains(text, "19 Février 2026")
        assertTrue(!text.contains("Monsieur"))
        assertTrue(!text.contains("Madame"))

        // Header box matches the reference model: 7896 dxa wide, double-bordered, 25% pattern shading.
        XWPFDocument(ByteArrayInputStream(result.content)).use { doc ->
            val header = doc.tables[0]
            assertEquals(7896, header.width)
            assertEquals(XWPFTable.XWPFBorderType.DOUBLE, header.topBorderType)
            val headerCell = header.rows[0].tableCells[0]
            assertEquals(STShd.PCT_25, headerCell.ctTc.tcPr.shd.`val`)
        }
    }

    @Test
    fun `exports a finalized prorogation avenant referencing the original caution`() {
        val dcm = dcmMemberId()
        val client =
            clients.create(CreateClientCommand("M-${UUID.randomUUID()}", "SOCIETE X", dcm, agence = "Kaloum")).id
        val originContent =
            signatoryFields() +
                mapOf(
                    "beneficiaire" to "EDG SA",
                    "referenceAppelOffres" to "007/EDG-SA/2025",
                    "objetMarche" to "Travaux",
                    "numeroCompte" to "021 001 0103804401 34",
                    "devise" to "GNF",
                    "montant" to "238756476",
                    "dateEmission" to "2026-02-11",
                    "dateOffre" to "2026-02-13",
                    "dateExpiration" to "2026-05-13",
                )
        // A PRO is the same SMS with revised dates: it references a real, already
        // finalized SMS (never a free-typed reference) and copies its number verbatim.
        val origin =
            cautions.create(
                CreateCautionCommand(
                    clientId = client,
                    documentType = CautionDocumentType.SMS,
                    content = originContent,
                    createdBy = dcm,
                    sequence = cautions.suggestNextSequence(CautionDocumentType.SMS),
                ),
            )
        cautions.finalize(origin.id)

        val created =
            cautions.create(
                CreateCautionCommand(
                    clientId = client,
                    documentType = CautionDocumentType.PRO,
                    content =
                        signatoryFields() +
                            mapOf(
                                "beneficiaire" to "EDG SA",
                                "referenceAppelOffres" to "007/EDG-SA/2025",
                                "objetMarche" to "Travaux",
                                "numeroCompte" to "021 001 0103804401 34",
                                "devise" to "GNF",
                                "montant" to "238756476",
                                "dateEmission" to "2026-07-21",
                                "cautionOrigineDate" to "2026-02-11",
                                "nouvelleDateExpiration" to "2026-12-31",
                            ),
                    createdBy = dcm,
                    originDocumentId = origin.id,
                ),
            )
        assertEquals(origin.referenceNumber, created.referenceNumber)
        cautions.finalize(created.id)

        val result = export.export(created.id)
        val text = allText(result.content)

        assertContains(text, "AVENANT DE PROROGATION")
        assertContains(text, origin.referenceNumber)
        assertContains(text, "Prorogeons par la présente")
        assertContains(text, "31 Décembre 2026")
    }

    @Test
    fun `exports a draft as a preview rendered from the live client`() {
        val dcm = dcmMemberId()
        val client =
            clients.create(
                CreateClientCommand(
                    matricule = "M-${UUID.randomUUID()}",
                    raisonSociale = "SOCIETE EN PREVISUALISATION",
                    createdBy = dcm,
                    agence = "Kaloum",
                ),
            )
        val created =
            cautions.create(
                CreateCautionCommand(
                    clientId = client.id,
                    documentType = CautionDocumentType.ACF,
                    content =
                        signatoryFields() +
                            mapOf(
                                "beneficiaire" to "EDG SA",
                                "referenceAppelOffres" to "007/EDG-SA/2025",
                                "objetMarche" to "Objet du marché",
                                "numeroCompte" to "021 001 0103804401 34",
                                "devise" to "GNF",
                                "montant" to "1000",
                                "dateEmission" to "2026-01-01",
                            ),
                    createdBy = dcm,
                    sequence = cautions.suggestNextSequence(CautionDocumentType.ACF),
                ),
            )

        // Still a draft (never finalized): the export is a preview drawn from the live client record.
        val result = export.export(created.id)
        val text = allText(result.content)

        assertTrue(result.filename.endsWith("-brouillon.docx"))
        assertContains(text, "ATTESTATION DE CAPACITE FINANCIERE")
        assertContains(text, "SOCIETE EN PREVISUALISATION")
    }

    @Test
    fun `exports a finalized AFC with civility and an amount without currency code`() {
        val dcm = dcmMemberId()
        val client =
            clients.create(
                CreateClientCommand(
                    matricule = "M-${UUID.randomUUID()}",
                    raisonSociale = "SOCIETE GUINEE BATI BUSINESS SARL",
                    createdBy = dcm,
                    adressePhysique = "Coronthie, Commune de Kaloum, Conakry",
                    rccm = "044.733A/2013",
                    agence = "Kaloum",
                ),
            )
        val created =
            cautions.create(
                CreateCautionCommand(
                    clientId = client.id,
                    documentType = CautionDocumentType.AFC,
                    content =
                        signatoryFields() +
                            mapOf(
                                "signataire1Civilite" to "Monsieur",
                                "beneficiaire" to "MINISTERE DE L'ELEVAGE",
                                "beneficiaireArticle" to "au",
                                "referenceAppelOffres" to "N°01/MAGEL/DNAPA/PRMP/2026",
                                "objetMarche" to "Travaux de construction d'un marché à bétail à N'zérékoré Lot8",
                                "numeroCompte" to "021 001 0103804401 34",
                                "devise" to "GNF",
                                "montant" to "4000000000",
                                "dateEmission" to "2026-07-21",
                            ),
                    createdBy = dcm,
                    sequence = cautions.suggestNextSequence(CautionDocumentType.AFC),
                ),
            )
        cautions.finalize(created.id)

        val result = export.export(created.id)
        val text = allText(result.content)

        assertContains(text, "ATTESTATION DE FACILITE DE CREDIT")
        // The article entered for the beneficiary, then the colon, as on the AFC model.
        assertContains(text, "Adressée au : MINISTERE DE L’ELEVAGE")
        assertContains(text, "consentir nos concours à hauteur de")
        assertContains(text, "SOCIETE GUINEE BATI BUSINESS SARL")
        assertContains(text, "Coronthie, Commune de Kaloum, Conakry")
        assertContains(text, "N°RCCM/044.733A/2013")
        // Civility set for signatory 1, omitted for signatory 2.
        assertContains(text, "Monsieur QUENTIN DETCHENOU")
        assertTrue(!text.contains("Madame"))
        // The amount prints without the leading "GNF" code, the words carry the currency.
        assertContains(text, "4 000 000 000 (Quatre Milliards Francs Guinéens)")
        assertTrue(!text.contains("GNF 4 000 000 000"))

        // Header box matches the AFC model: 6521 dxa wide, double-bordered, 25% pattern shading.
        XWPFDocument(ByteArrayInputStream(result.content)).use { doc ->
            val header = doc.tables[0]
            assertEquals(6521, header.width)
            assertEquals(XWPFTable.XWPFBorderType.DOUBLE, header.topBorderType)
            val headerCell = header.rows[0].tableCells[0]
            assertEquals(STShd.PCT_25, headerCell.ctTc.tcPr.shd.`val`)
        }
    }
}
