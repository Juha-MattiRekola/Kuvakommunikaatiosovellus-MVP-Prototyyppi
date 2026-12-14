package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AacTileLabelTest {
    @get:Rule val compose = createComposeRule()
    private val labels = listOf("Todella pitkä kuvakortin nimi", "Todella pitkä kansion nimi", "Todella pitkä tilannekuvan nimi")

    @Test fun shorteningUsesOneEllipsizedLineAndKeepsFullAccessibleNamesAndImages() {
        show(true)
        labels.forEachIndexed { index, label ->
            val text = textLayout(label)
            assertEquals(1, text.lineCount)
            assertTrue(text.isLineEllipsized(0))
            compose.onNodeWithContentDescription("${description(index)}: $label").assertExists()
            compose.onNode(hasTestTag("tile-image") and
                hasAnyAncestor(hasContentDescription("${description(index)}: $label")), useUnmergedTree = true)
                .assertHeightIsAtLeast(32.dp)
        }
    }

    @Test fun unshortenedTilesWrapButRetainAnImageArea() {
        show(false)
        labels.forEachIndexed { index, label ->
            assertTrue(textLayout(label).lineCount in 2..3)
            compose.onNode(hasTestTag("tile-image") and
                hasAnyAncestor(hasContentDescription("${description(index)}: $label")), useUnmergedTree = true)
                .assertHeightIsAtLeast(32.dp)
        }
    }

    private fun textLayout(label: String): TextLayoutResult {
        val result = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
        return result.single()
    }

    private fun description(index: Int) = listOf("Kuvakortti", "Kansio", "Tilannekuvasivu")[index]

    private fun show(shorten: Boolean) {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.width(320.dp)) {
                    val activation = AacActivation({ false }, {}, {}, {})
                    PictureCardTile(CardWithImages(StarterVocabulary.cards.first().copy(label = labels[0]), emptyList()),
                        activation, 0, Modifier.width(104.dp).height(180.dp), shortenLabel = shorten)
                    FolderTile(FolderWithImages(StarterVocabulary.folders.first().copy(title = labels[1]), emptyList()),
                        activation, 0, Modifier.width(104.dp).height(180.dp), shortenLabel = shorten)
                    FolderTile(FolderWithImages(StarterVocabulary.folders.first().copy(title = labels[2], pageType = "VSD"), emptyList()),
                        activation, 0, Modifier.width(104.dp).height(180.dp), shortenLabel = shorten)
                }
            }
        }
    }
}
